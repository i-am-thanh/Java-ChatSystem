package vn.chat.user.gui.chat;

import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;
import vn.chat.user.bus.LlmAssistBUS;
import vn.chat.user.net.ClientRuntime;

/** U12: tạo gợi ý trong nền, chỉ trả bản nháp về chat khi người dùng chọn áp dụng. */
public class LlmAssistDialog extends JDialog {
    /** Các frame trình bày độc lập; không suy trạng thái lỗi từ nội dung nhập. */
    public enum Presentation { DRAFT, EMPTY_ERROR, SUGGESTION }
    private final boolean live;
    private final Object session;
    private final LlmAssistBUS bus;
    private final Consumer<String> onApply;
    private final JPanel status=new JPanel(new BorderLayout());
    private final JPanel errorSlot=new JPanel(new BorderLayout());
    private final JTextArea suggestion=U12View.area("","");
    private JTextArea draft;
    private JButton generate,apply;
    private LlmAssistBUS.Tone selectedTone=LlmAssistBUS.Tone.POLITE;
    private SwingWorker<LlmAssistBUS.Suggestion,Void> worker;

    public LlmAssistDialog(JFrame parent) {
        this(parent, Presentation.DRAFT);
    }

    public LlmAssistDialog(JFrame parent, Presentation presentation) {
        this(parent,presentation,null,null,null);
    }

    public LlmAssistDialog(JFrame parent,String recipient,String draft,Consumer<String> onApply){
        this(parent,Presentation.DRAFT,recipient,draft,java.util.Objects.requireNonNull(onApply));
    }

    private LlmAssistDialog(JFrame parent,Presentation presentation,String recipient,String initialDraft,Consumer<String> onApply){
        super(parent, "Gợi ý tin nhắn với AI", true);
        this.onApply=onApply;live=onApply!=null;session=ClientRuntime.sessionToken();bus=live?new LlmAssistBUS():null;
        JPanel surface = U12View.surface();
        JPanel content = U12View.column();
        content.add(U12View.fixed(U12View.heading(this, "Gợi ý tin nhắn với AI", "u12-ai"), 28));
        content.add(Box.createVerticalStrut(4));
        content.add(U12View.fixed(ChatStyles.label("Đến "+(live?recipient:"Trần Thị Bích"), 12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(12));
        status.setOpaque(false);status.setName("llmMode");
        status.add(U12View.banner(live?"Bấm Tạo gợi ý để gửi nội dung yêu cầu.":"Giả lập V1: nội dung chưa được gửi tới dịch vụ AI.", false));
        content.add(U12View.fixed(status,38));
        content.add(Box.createVerticalStrut(16));

        JPanel tones = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
        JLabel toneLabel = ChatStyles.label("Văn phong", 12, true, ChatStyles.TEXT);
        toneLabel.setPreferredSize(new Dimension(86, 34)); tones.add(toneLabel);
        ButtonGroup toneGroup = new ButtonGroup();
        for (LlmAssistBUS.Tone tone : LlmAssistBUS.Tone.values()) {
            JToggleButton choice = U12View.tone(tone.toString());
            toneGroup.add(choice); choice.setSelected(tone==LlmAssistBUS.Tone.POLITE);
            choice.addActionListener(e->{selectedTone=tone;if(live)invalidateSuggestion();});
            tones.add(choice); tones.add(Box.createHorizontalStrut(10));
        }
        content.add(U12View.fixed(tones, 34));
        content.add(Box.createVerticalStrut(10));

        JPanel labels = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
        addColumn(labels, ChatStyles.label("Nội dung của bạn", 13, true, ChatStyles.TEXT), 0);
        addColumn(labels, ChatStyles.label("Gợi ý từ AI", 13, true, ChatStyles.TEXT), 1);
        content.add(U12View.fixed(labels, 18));
        content.add(Box.createVerticalStrut(5));
        JPanel editors = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);

        // Câu chữ cố định từ frame để so sánh UI; không lấy hoặc sửa bản nháp ở ChatPanel.
        draft = U12View.area(live?initialDraft:presentation == Presentation.EMPTY_ERROR ? "" : "Bạn gửi lại bản phân công giúp mình nhé.",
                "Nhập nội dung muốn AI chỉnh sửa hoặc gợi ý...");
        draft.setName("llmDraft");suggestion.setName("llmSuggestion");suggestion.setEditable(false);
        draft.getAccessibleContext().setAccessibleName("Nội dung của bạn");
        addColumn(editors, U12View.textBox(draft, ChatStyles.WHITE, presentation == Presentation.EMPTY_ERROR), 0);
        if (live||presentation == Presentation.SUGGESTION) {
            if(!live)suggestion.setText("Bạn có thể gửi lại bản phân công giúp mình được không? Cảm ơn bạn.");
            suggestion.getAccessibleContext().setAccessibleName("Gợi ý tin nhắn");
            addColumn(editors, U12View.textBox(suggestion, ChatStyles.CANVAS, false), 1);
        } else addColumn(editors, emptySuggestion(), 1);
        content.add(U12View.fixed(editors, 180));
        content.add(Box.createVerticalStrut(18));
        errorSlot.setOpaque(false);errorSlot.setName("llmFeedback");
        if (presentation == Presentation.EMPTY_ERROR)
            errorSlot.add(U12View.banner("Vui lòng nhập nội dung trước khi tạo gợi ý.", true));
        content.add(U12View.fixed(errorSlot, 38));
        surface.add(content, BorderLayout.NORTH);

        JPanel footer = ChatStyles.panel(new BorderLayout(0, 24), ChatStyles.WHITE);
        footer.add(ChatStyles.label("Bạn xem lại nội dung trước khi sử dụng hoặc gửi tin.", 12, false, ChatStyles.MUTED), BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        generate = U12View.button(presentation == Presentation.SUGGESTION ? "Tạo lại gợi ý" : "Tạo gợi ý", true, 172);
        generate.setName("llmGenerate");
        generate.setEnabled(presentation != Presentation.EMPTY_ERROR);
        // Chỉ trình bày nút; không gắn xử lý tạo/tạo lại hoặc áp dụng gợi ý.
        actions.add(generate, BorderLayout.WEST);
        JPanel right = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        JButton cancel = U12View.button("Hủy", false, 112);
        cancel.addActionListener(event -> dispose());
        apply = U12View.button("Dùng gợi ý", true, 162);apply.setName("llmApply");
        apply.setEnabled(presentation == Presentation.SUGGESTION);
        if(live){
            generate.addActionListener(e->generateSuggestion());
            apply.addActionListener(e->{
                if(!ClientRuntime.isCurrentSession(session)){feedback("Phiên đăng nhập đã thay đổi.",true);apply.setEnabled(false);return;}
                onApply.accept(suggestion.getText());dispose();
            });
            draft.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
                public void insertUpdate(javax.swing.event.DocumentEvent e){invalidateSuggestion();}
                public void removeUpdate(javax.swing.event.DocumentEvent e){invalidateSuggestion();}
                public void changedUpdate(javax.swing.event.DocumentEvent e){invalidateSuggestion();}
            });
        }
        right.add(cancel); right.add(Box.createHorizontalStrut(14)); right.add(apply);
        actions.add(right, BorderLayout.EAST);
        footer.add(actions, BorderLayout.SOUTH);
        surface.add(footer, BorderLayout.SOUTH);
        setContentPane(surface);
        U12View.configure(this, parent, 740, 580, 88, 0);
    }

    @Override public void setVisible(boolean visible) {
        if (!visible) { U12View.restoreOverlay(this); super.setVisible(false); return; }
        U12View.showOverlay(this);
        try { super.setVisible(true); }
        finally { U12View.restoreOverlay(this); }
    }

    @Override public void dispose() {
        if(worker!=null)worker.cancel(true);
        U12View.restoreOverlay(this);
        super.dispose();
    }

    private void invalidateSuggestion(){if(apply!=null)apply.setEnabled(false);suggestion.setText("");}
    private void feedback(String text,boolean error){errorSlot.removeAll();if(text!=null)errorSlot.add(U12View.banner(text,error));errorSlot.revalidate();errorSlot.repaint();}
    private void generateSuggestion(){
        if(worker!=null&&!worker.isDone())return;
        String text=draft.getText();var tone=selectedTone;
        if(text.isBlank()){feedback("Vui lòng nhập nội dung trước khi tạo gợi ý.",true);return;}
        if(text.trim().length()>1500){feedback("Bản nháp tối đa 1500 ký tự.",true);return;}
        feedback(null,false);invalidateSuggestion();draft.setEditable(false);generate.setEnabled(false);
        worker=new SwingWorker<>(){
            @Override protected LlmAssistBUS.Suggestion doInBackground(){return bus.suggest(text,tone);}
            @Override protected void done(){
                if(!isDisplayable())return;
                try{
                    var result=get();
                    if(!ClientRuntime.isCurrentSession(session))throw new IllegalStateException("Phiên đăng nhập đã thay đổi.");
                    status.removeAll();status.add(U12View.banner(result.mode().equals("LIVE_API")?"Gợi ý từ dịch vụ AI.":"Chưa cấu hình API AI — đây là gợi ý mô phỏng.",false));
                    status.revalidate();status.repaint();suggestion.setText(result.text());suggestion.setCaretPosition(0);
                    apply.setEnabled(selectedTone==tone);generate.setText("Tạo lại gợi ý");
                    if(result.truncated())feedback("Gợi ý đã được rút gọn do giới hạn độ dài.",false);
                }catch(java.util.concurrent.CancellationException ignored){}
                catch(Exception e){feedback(ChatTasks.message(e instanceof java.util.concurrent.ExecutionException?e.getCause():e),true);}
                finally{draft.setEditable(true);generate.setEnabled(true);}
            }
        };worker.execute();
    }


    private void addColumn(JPanel row, JComponent component, int index) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = index; constraints.gridy = 0;
        constraints.weightx = index == 0 ? 326 : 334; constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.insets = new Insets(0, 0, 0, index == 0 ? 24 : 0);
        component.setPreferredSize(new Dimension(0, component.getPreferredSize().height));
        component.setMinimumSize(new Dimension(0, 0));
        row.add(component, constraints);
    }

    private JPanel emptySuggestion() {
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new GridBagLayout(), U12View.PLACEHOLDER, true);
        JPanel block = new JPanel();
        block.setOpaque(false); block.setLayout(new BoxLayout(block, BoxLayout.Y_AXIS));
        JLabel symbol = new JLabel(UserDesignAssets.icon("u12-ai-empty")); symbol.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = ChatStyles.label("Gợi ý sẽ hiển thị ở đây", 12, false, ChatStyles.MUTED); hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        block.add(symbol); block.add(Box.createVerticalStrut(24)); block.add(hint);
        GridBagConstraints constraints = new GridBagConstraints(); constraints.insets = new Insets(0, 0, 20, 0);
        panel.add(block, constraints);
        return panel;
    }
}
