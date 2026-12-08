package vn.chat.user.gui.chat;

import vn.chat.user.bus.LlmAssistBUS;
import vn.chat.user.bus.LlmAssistBUS.RewriteResult;
import vn.chat.user.bus.LlmAssistBUS.Tone;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * U12: Trợ lý gợi ý/viết lại tin nhắn bằng AI (USR-03.12).
 * Phân công: [TV2] thiết kế giao diện Figma, [TV3] nối nghiệp vụ LLM_REWRITE với server.
 */
public class LlmAssistDialog extends JDialog {
    /** Các frame trình bày độc lập (dùng cho chế độ xem trước UI V1). */
    public enum Presentation { DRAFT, EMPTY_ERROR, SUGGESTION }

    private final LlmAssistBUS llmBUS = new LlmAssistBUS();
    private final Consumer<String> onApply;
    private final boolean interactive;

    private final Map<Tone, JToggleButton> toneButtons = new EnumMap<>(Tone.class);
    private final JPanel bannerSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
    private final JPanel draftSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
    private final CardLayout suggestionCards = new CardLayout();
    private final JPanel suggestionPane = ChatStyles.panel(suggestionCards, ChatStyles.WHITE);
    private final JPanel errorSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);

    private final JTextArea draftArea;
    private final JTextArea suggestionArea;
    private final JButton generateButton;
    private final JButton cancelButton;
    private final JButton applyButton;

    private String latestSuggestion;
    private boolean busy;
    private boolean draftError;
    private SwingWorker<RewriteResult, Void> activeWorker;

    public LlmAssistDialog(JFrame parent) {
        this(parent, "", "", null, true, Presentation.DRAFT);
    }

    public LlmAssistDialog(JFrame parent, Presentation presentation) {
        this(parent, "Trần Thị Bích",
                presentation == Presentation.EMPTY_ERROR ? "" : "Bạn gửi lại bản phân công giúp mình nhé.",
                null, false, presentation);
    }

    /** Chế độ tương tác V2: nhận bản nháp hiện tại từ ChatPanel và gọi callback khi người dùng chọn "Dùng gợi ý". */
    public LlmAssistDialog(JFrame parent, String recipientName, String initialDraft, Consumer<String> onApply) {
        this(parent, recipientName, initialDraft, onApply, true, Presentation.DRAFT);
    }

    private LlmAssistDialog(JFrame parent, String recipientName, String initialDraft, Consumer<String> onApply,
                            boolean interactive, Presentation presentation) {
        super(parent, "Gợi ý tin nhắn với AI", true);
        this.onApply = onApply;
        this.interactive = interactive;

        JPanel surface = U12View.surface();
        JPanel content = U12View.column();
        content.add(U12View.fixed(U12View.heading(this, "Gợi ý tin nhắn với AI", "u12-ai"), 28));
        content.add(Box.createVerticalStrut(4));
        String subtitle = recipientName == null || recipientName.isBlank()
                ? "Soạn và chỉnh sửa tin nhắn với trợ lý AI"
                : "Đến " + recipientName.trim();
        content.add(U12View.fixed(ChatStyles.label(subtitle, 12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(12));

        String initialBanner = !interactive
                ? "Giả lập V1: nội dung chưa được gửi tới dịch vụ AI."
                : llmBUS.isRemote()
                ? "Trợ lý AI gửi bản nháp qua server theo văn phong đã chọn."
                : "Chế độ dữ liệu mẫu (V1): gợi ý được tạo cục bộ.";
        setBanner(initialBanner);
        content.add(U12View.fixed(bannerSlot, 38));
        content.add(Box.createVerticalStrut(16));

        JPanel tones = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
        JLabel toneLabel = ChatStyles.label("Văn phong", 12, true, ChatStyles.TEXT);
        toneLabel.setPreferredSize(new Dimension(86, 34));
        tones.add(toneLabel);
        ButtonGroup toneGroup = new ButtonGroup();
        for (Tone tone : Tone.values()) {
            JToggleButton choice = U12View.tone(tone.toString());
            choice.setName("llmTone_" + tone.name());
            toneGroup.add(choice);
            choice.setSelected(tone == Tone.POLITE);
            toneButtons.put(tone, choice);
            tones.add(choice);
            tones.add(Box.createHorizontalStrut(10));
        }
        content.add(U12View.fixed(tones, 34));
        content.add(Box.createVerticalStrut(10));

        JPanel labels = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
        addColumn(labels, ChatStyles.label("Nội dung của bạn", 13, true, ChatStyles.TEXT), 0);
        addColumn(labels, ChatStyles.label("Gợi ý từ AI", 13, true, ChatStyles.TEXT), 1);
        content.add(U12View.fixed(labels, 18));
        content.add(Box.createVerticalStrut(5));

        JPanel editors = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
        draftArea = U12View.area(initialDraft == null ? "" : initialDraft,
                "Nhập nội dung muốn AI chỉnh sửa hoặc gợi ý...");
        draftArea.setName("llmDraft");
        draftArea.getAccessibleContext().setAccessibleName("Nội dung của bạn");
        draftError = !interactive && presentation == Presentation.EMPTY_ERROR;
        refreshDraftBox();
        addColumn(editors, draftSlot, 0);

        suggestionArea = U12View.area(!interactive && presentation == Presentation.SUGGESTION
                ? "Bạn có thể gửi lại bản phân công giúp mình được không? Cảm ơn bạn." : "", "");
        suggestionArea.setName("llmSuggestion");
        suggestionArea.setEditable(false);
        suggestionArea.getAccessibleContext().setAccessibleName("Gợi ý từ AI");
        suggestionPane.add(emptySuggestion("Gợi ý sẽ hiển thị ở đây"), "EMPTY");
        suggestionPane.add(emptySuggestion("Đang tạo gợi ý từ AI..."), "LOADING");
        suggestionPane.add(U12View.textBox(suggestionArea, ChatStyles.CANVAS, false), "RESULT");
        suggestionCards.show(suggestionPane, !interactive && presentation == Presentation.SUGGESTION ? "RESULT" : "EMPTY");
        addColumn(editors, suggestionPane, 1);

        content.add(U12View.fixed(editors, 180));
        content.add(Box.createVerticalStrut(18));
        if (!interactive && presentation == Presentation.EMPTY_ERROR) {
            showError("Vui lòng nhập nội dung trước khi tạo gợi ý.");
        }
        content.add(U12View.fixed(errorSlot, 38));
        surface.add(content, BorderLayout.NORTH);

        JPanel footer = ChatStyles.panel(new BorderLayout(0, 24), ChatStyles.WHITE);
        footer.add(ChatStyles.label("Bạn xem lại nội dung trước khi sử dụng hoặc gửi tin.", 12, false, ChatStyles.MUTED), BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        generateButton = U12View.button(!interactive && presentation == Presentation.SUGGESTION ? "Tạo lại gợi ý" : "Tạo gợi ý", true, 172);
        generateButton.setName("llmGenerate");
        generateButton.setEnabled(interactive || presentation != Presentation.EMPTY_ERROR);
        actions.add(generateButton, BorderLayout.WEST);

        JPanel right = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        cancelButton = U12View.button("Hủy", false, 112);
        cancelButton.setName("llmCancel");
        cancelButton.addActionListener(event -> dispose());
        applyButton = U12View.button("Dùng gợi ý", true, 162);
        applyButton.setName("llmApply");
        applyButton.setEnabled(!interactive && presentation == Presentation.SUGGESTION);
        right.add(cancelButton);
        right.add(Box.createHorizontalStrut(14));
        right.add(applyButton);
        actions.add(right, BorderLayout.EAST);
        footer.add(actions, BorderLayout.SOUTH);
        surface.add(footer, BorderLayout.SOUTH);

        if (interactive) {
            wireInteractiveHandlers();
        }

        setContentPane(surface);
        U12View.configure(this, parent, 740, 580, 88, 0);
    }

    private void wireInteractiveHandlers() {
        draftArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onDraftEdited(); }
            @Override public void removeUpdate(DocumentEvent e) { onDraftEdited(); }
            @Override public void changedUpdate(DocumentEvent e) { onDraftEdited(); }
        });
        generateButton.addActionListener(event -> requestSuggestion());
        applyButton.addActionListener(event -> applySuggestion());
    }

    private void onDraftEdited() {
        if (draftError) {
            draftError = false;
            refreshDraftBox();
        }
        clearError();
    }

    private Tone selectedTone() {
        for (Map.Entry<Tone, JToggleButton> entry : toneButtons.entrySet()) {
            if (entry.getValue().isSelected()) {
                return entry.getKey();
            }
        }
        return Tone.POLITE;
    }

    private void requestSuggestion() {
        if (busy) {
            return;
        }
        String text = draftArea.getText();
        if (text == null || text.isBlank()) {
            draftError = true;
            refreshDraftBox();
            showError("Vui lòng nhập nội dung trước khi tạo gợi ý.");
            draftArea.requestFocusInWindow();
            return;
        }
        if (text.trim().length() > LlmAssistBUS.MAX_DRAFT_LENGTH) {
            draftError = true;
            refreshDraftBox();
            showError("Nội dung tối đa " + LlmAssistBUS.MAX_DRAFT_LENGTH + " ký tự.");
            return;
        }
        Tone tone = selectedTone();
        draftError = false;
        refreshDraftBox();
        clearError();
        setBusy(true);
        suggestionCards.show(suggestionPane, "LOADING");

        SwingWorker<RewriteResult, Void> worker = new SwingWorker<>() {
            @Override
            protected RewriteResult doInBackground() {
                return llmBUS.rewriteDetailed(text, tone);
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                }
                if (isCancelled() || !isDisplayable()) {
                    return;
                }
                setBusy(false);
                try {
                    RewriteResult result = get();
                    latestSuggestion = result.suggestion();
                    suggestionArea.setText(latestSuggestion);
                    suggestionArea.setCaretPosition(0);
                    suggestionCards.show(suggestionPane, "RESULT");
                    applyButton.setEnabled(!latestSuggestion.isBlank());
                    generateButton.setText("Tạo lại gợi ý");
                    if (result.isLiveApi()) {
                        String suffix = result.truncated() ? " (đã rút gọn theo giới hạn gói tin)" : "";
                        setBanner("Đã tạo gợi ý từ AI (" + result.provider() + ")" + suffix + ". Xem lại trước khi dùng.");
                    } else if (result.isFallback()) {
                        setBanner("Server chưa cấu hình API key AI — đang dùng gợi ý dự phòng.");
                    } else {
                        setBanner("Đã tạo gợi ý mẫu (V1). Xem lại trước khi dùng.");
                    }
                } catch (CancellationException ignored) {
                    restoreSuggestionCard();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    restoreSuggestionCard();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    restoreSuggestionCard();
                    if (cause instanceof CancellationException) {
                        dispose();
                        return;
                    }
                    String msg = cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()
                            ? cause.getMessage()
                            : "Không thể tạo gợi ý lúc này. Vui lòng thử lại.";
                    showError(msg);
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    private void applySuggestion() {
        if (busy || latestSuggestion == null || latestSuggestion.isBlank()) {
            return;
        }
        String chosen = latestSuggestion;
        dispose();
        if (onApply != null) {
            onApply.accept(chosen);
        }
    }

    private void restoreSuggestionCard() {
        boolean hasResult = latestSuggestion != null && !latestSuggestion.isBlank();
        suggestionCards.show(suggestionPane, hasResult ? "RESULT" : "EMPTY");
        applyButton.setEnabled(hasResult);
        generateButton.setText(hasResult ? "Tạo lại gợi ý" : "Tạo gợi ý");
    }

    private void setBusy(boolean loading) {
        this.busy = loading;
        draftArea.setEditable(!loading);
        for (JToggleButton btn : toneButtons.values()) {
            btn.setEnabled(!loading);
        }
        generateButton.setEnabled(!loading);
        generateButton.setText(loading ? "Đang tạo..." : (latestSuggestion == null ? "Tạo gợi ý" : "Tạo lại gợi ý"));
        applyButton.setEnabled(!loading && latestSuggestion != null && !latestSuggestion.isBlank());
        setCursor(Cursor.getPredefinedCursor(loading ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private void setBanner(String message) {
        bannerSlot.removeAll();
        bannerSlot.add(U12View.banner(message, false), BorderLayout.CENTER);
        bannerSlot.revalidate();
        bannerSlot.repaint();
    }

    private void showError(String message) {
        errorSlot.removeAll();
        JPanel banner = U12View.banner(message, true);
        banner.setName("llmErrorBanner");
        banner.getAccessibleContext().setAccessibleName(message);
        errorSlot.add(banner, BorderLayout.CENTER);
        errorSlot.revalidate();
        errorSlot.repaint();
    }

    private void clearError() {
        if (errorSlot.getComponentCount() == 0) {
            return;
        }
        errorSlot.removeAll();
        errorSlot.revalidate();
        errorSlot.repaint();
    }

    private void refreshDraftBox() {
        draftSlot.removeAll();
        draftSlot.add(U12View.textBox(draftArea, ChatStyles.WHITE, draftError), BorderLayout.CENTER);
        draftSlot.revalidate();
        draftSlot.repaint();
    }

    @Override
    public void setVisible(boolean visible) {
        if (!visible) {
            U12View.restoreOverlay(this);
            super.setVisible(false);
            return;
        }
        U12View.showOverlay(this);
        try {
            super.setVisible(true);
        } finally {
            U12View.restoreOverlay(this);
        }
    }

    @Override
    public void dispose() {
        if (activeWorker != null) {
            activeWorker.cancel(true);
            activeWorker = null;
        }
        U12View.restoreOverlay(this);
        super.dispose();
    }

    private void addColumn(JPanel row, JComponent component, int index) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = index;
        constraints.gridy = 0;
        constraints.weightx = index == 0 ? 326 : 334;
        constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.insets = new Insets(0, 0, 0, index == 0 ? 24 : 0);
        component.setPreferredSize(new Dimension(0, component.getPreferredSize().height));
        component.setMinimumSize(new Dimension(0, 0));
        row.add(component, constraints);
    }

    private JPanel emptySuggestion(String text) {
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new GridBagLayout(), U12View.PLACEHOLDER, true);
        JPanel block = new JPanel();
        block.setOpaque(false);
        block.setLayout(new BoxLayout(block, BoxLayout.Y_AXIS));
        JLabel symbol = new JLabel(UserDesignAssets.icon("u12-ai-empty"));
        symbol.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = ChatStyles.label(text, 12, false, ChatStyles.MUTED);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        block.add(symbol);
        block.add(Box.createVerticalStrut(24));
        block.add(hint);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(0, 0, 20, 0);
        panel.add(block, constraints);
        return panel;
    }
}
