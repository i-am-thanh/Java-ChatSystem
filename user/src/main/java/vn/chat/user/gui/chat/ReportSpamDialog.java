package vn.chat.user.gui.chat;

import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;
import vn.chat.user.bus.SpamReportBUS;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * U12: Form và xác nhận báo cáo spam phía người dùng (USR-05.01).
 * Phân công: [TV2] thiết kế giao diện Figma, [TV3] nối nghiệp vụ SPAM_REPORT_CREATE với server.
 */
public class ReportSpamDialog extends JDialog {
    /** Cấu hình frame UI (dùng cho chế độ xem trước V1 và điều hướng giữa form/xác nhận). */
    public enum Presentation { FORM, FORM_FILLED, REASON_ERROR, CONFIRMATION }

    private final SpamReportBUS spamReportBUS = new SpamReportBUS();
    private final JFrame parentFrame;
    private final Long reporterId;
    private final Long reportedUserId;
    private final Long evidenceMessageId;
    private final String targetName;
    private final String targetUsername;
    private final String evidenceText;
    private final String evidenceTime;
    private final boolean interactive;
    private final Consumer<SpamReport> onSuccess;

    private final JTextArea reason;
    private final JCheckBox evidence = new JCheckBox();

    private JPanel reasonBoxSlot;
    private JPanel formErrorSlot;
    private JPanel confirmErrorSlot;
    private JButton submitButton;
    private boolean reasonError;
    private boolean submitting;
    private SwingWorker<SpamReport, Void> activeWorker;

    public ReportSpamDialog(JFrame parent, User targetUser, User reporter) {
        this(parent,
                reporter == null ? null : reporter.getId(),
                targetUser == null ? null : targetUser.getId(),
                displayName(targetUser),
                targetUser == null ? "" : targetUser.getUsername(),
                null, null, "",
                targetUser != null && targetUser.getId() != null && reporter != null && reporter.getId() != null,
                Presentation.FORM, null);
    }

    public ReportSpamDialog(JFrame parent, User targetUser, User reporter, Presentation presentation) {
        this(parent, null, null,
                displayName(targetUser),
                targetUser == null ? "tranthibich" : targetUser.getUsername(),
                null, "Nhấn vào đường dẫn này để nhận quà.", "09:42",
                false, presentation, null);
    }

    /** Chế độ tương tác không có ID (fallback trình bày). */
    public ReportSpamDialog(JFrame parent, String name, String username, String message, String time) {
        this(parent, null, null, name, username, null, message, time, false, Presentation.FORM, null);
    }

    /** Chế độ tương tác V2: nhận đầy đủ reporterId, reportedUserId, messageId (tùy chọn) và gửi lên server. */
    public ReportSpamDialog(JFrame parent, long reporterId, long reportedUserId, String name, String username,
                            Long messageId, String message, String time, Consumer<SpamReport> onSuccess) {
        this(parent, reporterId, reportedUserId, name, username, messageId, message, time,
                true, Presentation.FORM, onSuccess);
    }

    private ReportSpamDialog(JFrame parent, Long reporterId, Long reportedUserId, String name, String username,
                             Long messageId, String message, String time, boolean interactive,
                             Presentation presentation, Consumer<SpamReport> onSuccess) {
        super(parent, "Báo cáo spam", true);
        this.parentFrame = parent;
        this.reporterId = reporterId;
        this.reportedUserId = reportedUserId;
        this.evidenceMessageId = messageId;
        this.targetName = name == null ? "" : name;
        this.targetUsername = username == null ? "" : username;
        this.evidenceText = message;
        this.evidenceTime = time == null ? "" : time;
        this.interactive = interactive;
        this.onSuccess = onSuccess;

        String text = !interactive && (presentation == Presentation.FORM_FILLED || presentation == Presentation.CONFIRMATION)
                ? "Người này liên tục gửi đường dẫn quảng cáo không mong muốn." : "";
        reason = U12View.area(text, "Nhập lý do bạn muốn báo cáo người này...");
        reason.setName("spamReason");
        reason.getAccessibleContext().setAccessibleName("Lý do báo cáo");
        if (interactive) {
            reason.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { clearFormError(); }
                @Override public void removeUpdate(DocumentEvent e) { clearFormError(); }
                @Override public void changedUpdate(DocumentEvent e) { clearFormError(); }
            });
        }
        evidence.setName("spamEvidenceCheck");
        evidence.setOpaque(false);
        evidence.setBorder(BorderFactory.createEmptyBorder());
        evidence.setIcon(checkIcon(false));
        evidence.setSelectedIcon(checkIcon(true));
        evidence.setSelected(message != null);
        evidence.setEnabled(message != null);
        evidence.getAccessibleContext().setAccessibleName("Đính kèm tin nhắn");

        render(presentation);
        boolean confirmation = presentation == Presentation.CONFIRMATION;
        U12View.configure(this, parent, 660, confirmation ? confirmHeight() : 544, 96, confirmation ? -1 : 6);
    }

    private int confirmHeight() {
        return interactive ? 458 : 414;
    }

    private void render(Presentation presentation) {
        boolean confirmation = presentation == Presentation.CONFIRMATION;
        JPanel surface = U12View.surface();
        surface.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        if (confirmation) {
            buildConfirmation(surface);
        } else {
            buildForm(surface, presentation);
        }
        setContentPane(surface);
        U12View.position(this, parentFrame, 660, confirmation ? confirmHeight() : 544, 96, confirmation ? -1 : 6);
        revalidate();
        repaint();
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

    private static String displayName(User user) {
        return user == null ? "Trần Thị Bích" : user.getFullName() == null ? user.getUsername() : user.getFullName();
    }

    private JPanel profile() {
        JPanel profile = ChatStyles.panel(new BorderLayout(14, 0), ChatStyles.WHITE);
        profile.add(new ChatStyles.Avatar(targetName, 40, false), BorderLayout.WEST);
        JPanel labels = ChatStyles.panel(new GridLayout(2, 1, 0, 5), ChatStyles.WHITE);
        labels.add(ChatStyles.label(targetName, 17, true, ChatStyles.TEXT));
        labels.add(ChatStyles.label(targetUsername.isEmpty() ? "" : "@" + targetUsername, 11, false, ChatStyles.MUTED));
        profile.add(labels, BorderLayout.CENTER);
        return profile;
    }

    private void buildForm(JPanel surface, Presentation presentation) {
        JPanel form = U12View.column();
        form.add(U12View.fixed(U12View.heading(this, "Báo cáo spam", "u12-spam"), 28));
        form.add(Box.createVerticalStrut(10));
        form.add(U12View.fixed(profile(), 40));
        form.add(Box.createVerticalStrut(22));

        ChatStyles.RoundedPanel attachment = new ChatStyles.RoundedPanel(new BorderLayout(), ChatStyles.CANVAS, true);
        attachment.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JPanel message = U12View.column();
        message.setOpaque(false);
        JPanel caption = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        caption.setOpaque(false);
        caption.add(ChatStyles.label("Tin nhắn đính kèm", 12, true, ChatStyles.TEXT), BorderLayout.CENTER);
        caption.add(evidence, BorderLayout.EAST);
        message.add(U12View.fixed(caption, 16));
        message.add(Box.createVerticalStrut(6));
        JTextArea excerpt = U12View.area(evidenceText == null ? "Không đính kèm tin nhắn." : evidenceText, "");
        excerpt.setEditable(false);
        message.add(U12View.fixed(excerpt, 18));
        message.add(Box.createVerticalStrut(6));
        message.add(ChatStyles.label(evidenceText == null ? "" : (evidenceTime.isEmpty() ? "" : evidenceTime + " · ") + targetName,
                10, false, ChatStyles.MUTED));
        attachment.add(message, BorderLayout.CENTER);
        form.add(U12View.fixed(attachment, 78));
        form.add(Box.createVerticalStrut(16));
        form.add(U12View.fixed(ChatStyles.label("Lý do báo cáo *", 13, true, ChatStyles.TEXT), 18));
        form.add(Box.createVerticalStrut(5));

        reasonError = !interactive && presentation == Presentation.REASON_ERROR;
        reasonBoxSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        refreshReasonBox();
        form.add(U12View.fixed(reasonBoxSlot, 104));
        form.add(Box.createVerticalStrut(8));

        formErrorSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        if (reasonError) {
            setFormError("Vui lòng nhập lý do báo cáo, không chỉ khoảng trắng.");
        }
        form.add(U12View.fixed(formErrorSlot, 16));
        surface.add(form, BorderLayout.NORTH);

        JPanel footer = ChatStyles.panel(new BorderLayout(0, 60), ChatStyles.WHITE);
        footer.add(ChatStyles.label("Báo cáo sẽ được quản trị viên xem xét.", 12, false, ChatStyles.MUTED), BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        JButton cancel = U12View.button("Hủy", false, 112);
        cancel.setName("spamCancel");
        cancel.addActionListener(event -> dispose());
        JButton next = U12View.button("Tiếp tục", true, 178);
        next.setName("spamNext");
        next.setEnabled(interactive || presentation != Presentation.REASON_ERROR);
        next.addActionListener(event -> proceedToConfirmation());
        actions.add(cancel);
        actions.add(Box.createHorizontalStrut(12));
        actions.add(next);
        footer.add(actions, BorderLayout.SOUTH);
        surface.add(footer, BorderLayout.SOUTH);
    }

    private void proceedToConfirmation() {
        if (!interactive) {
            render(Presentation.CONFIRMATION);
            return;
        }
        String text = reason.getText();
        if (text == null || text.isBlank()) {
            reasonError = true;
            refreshReasonBox();
            setFormError("Vui lòng nhập lý do báo cáo, không chỉ khoảng trắng.");
            reason.requestFocusInWindow();
            return;
        }
        if (text.trim().length() > SpamReportBUS.MAX_REASON_LENGTH) {
            reasonError = true;
            refreshReasonBox();
            setFormError("Lý do báo cáo tối đa " + SpamReportBUS.MAX_REASON_LENGTH + " ký tự.");
            return;
        }
        render(Presentation.CONFIRMATION);
    }

    private void buildConfirmation(JPanel surface) {
        JPanel content = U12View.column();
        content.add(U12View.fixed(U12View.heading(this, "Gửi báo cáo spam?", "u12-spam"), 28));
        content.add(Box.createVerticalStrut(20));
        content.add(U12View.fixed(profile(), 40));
        content.add(Box.createVerticalStrut(26));
        content.add(U12View.fixed(ChatStyles.label("Lý do", 13, true, ChatStyles.TEXT), 18));
        content.add(Box.createVerticalStrut(12));
        JTextArea detail = U12View.area(reason.getText().trim(), "");
        detail.setEditable(false);
        detail.setForeground(ChatStyles.MUTED);
        content.add(U12View.fixed(detail, 32));
        content.add(Box.createVerticalStrut(24));
        content.add(U12View.fixed(ChatStyles.label(evidence.isSelected()
                ? "Minh chứng: " + targetName + (evidenceTime.isEmpty() ? "." : " lúc " + evidenceTime + ".") : "Không đính kèm tin nhắn.",
                12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(12));
        content.add(U12View.fixed(ChatStyles.label("Thời gian báo cáo sẽ do hệ thống ghi nhận.", 12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(20));
        content.add(U12View.fixed(ChatStyles.label("Báo cáo không tự động khóa tài khoản.", 12, false, ChatStyles.MUTED), 16));
        if (interactive) {
            content.add(Box.createVerticalStrut(14));
            confirmErrorSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
            content.add(U12View.fixed(confirmErrorSlot, 38));
        }
        surface.add(content, BorderLayout.NORTH);

        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        JButton cancel = U12View.button("Hủy", false, 112);
        cancel.setName("spamConfirmCancel");
        cancel.addActionListener(event -> dispose());
        submitButton = U12View.button("Gửi báo cáo", true, 200);
        submitButton.setName("spamSubmit");
        if (interactive) {
            submitButton.addActionListener(event -> submitReport());
        }
        actions.add(cancel);
        actions.add(Box.createHorizontalStrut(14));
        actions.add(submitButton);
        surface.add(actions, BorderLayout.SOUTH);
    }

    private void submitReport() {
        if (!interactive || submitting || reporterId == null || reportedUserId == null) {
            return;
        }
        String trimmedReason = reason.getText() == null ? "" : reason.getText().trim();
        Long attachedMessageId = evidence.isSelected() ? evidenceMessageId : null;
        clearConfirmError();
        setSubmitting(true);

        SwingWorker<SpamReport, Void> worker = new SwingWorker<>() {
            @Override
            protected SpamReport doInBackground() {
                return spamReportBUS.report(reporterId, reportedUserId, attachedMessageId, trimmedReason);
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                }
                if (isCancelled() || !isDisplayable()) {
                    return;
                }
                setSubmitting(false);
                try {
                    SpamReport created = get();
                    dispose();
                    if (onSuccess != null) {
                        onSuccess.accept(created);
                    }
                } catch (CancellationException ignored) {
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    if (cause instanceof CancellationException) {
                        dispose();
                        return;
                    }
                    String msg = cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()
                            ? cause.getMessage()
                            : "Không thể gửi báo cáo lúc này. Vui lòng thử lại.";
                    showConfirmError(msg);
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    private void setSubmitting(boolean busy) {
        submitting = busy;
        if (submitButton != null) {
            submitButton.setEnabled(!busy);
            submitButton.setText(busy ? "Đang gửi..." : "Gửi báo cáo");
        }
        setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private void refreshReasonBox() {
        if (reasonBoxSlot == null) {
            return;
        }
        reasonBoxSlot.removeAll();
        reasonBoxSlot.add(U12View.textBox(reason, ChatStyles.WHITE, reasonError), BorderLayout.CENTER);
        reasonBoxSlot.revalidate();
        reasonBoxSlot.repaint();
    }

    private void setFormError(String message) {
        if (formErrorSlot == null) {
            return;
        }
        formErrorSlot.removeAll();
        JLabel label = ChatStyles.label(message, 11, false, ChatStyles.ERROR);
        label.setName("spamFormError");
        formErrorSlot.add(label, BorderLayout.CENTER);
        formErrorSlot.revalidate();
        formErrorSlot.repaint();
    }

    private void clearFormError() {
        if (reasonError) {
            reasonError = false;
            refreshReasonBox();
        }
        if (formErrorSlot != null && formErrorSlot.getComponentCount() > 0) {
            formErrorSlot.removeAll();
            formErrorSlot.revalidate();
            formErrorSlot.repaint();
        }
    }

    private void showConfirmError(String message) {
        if (confirmErrorSlot == null) {
            return;
        }
        confirmErrorSlot.removeAll();
        JPanel banner = U12View.banner(message, true);
        banner.setName("spamConfirmError");
        banner.getAccessibleContext().setAccessibleName(message);
        confirmErrorSlot.add(banner, BorderLayout.CENTER);
        confirmErrorSlot.revalidate();
        confirmErrorSlot.repaint();
    }

    private void clearConfirmError() {
        if (confirmErrorSlot != null && confirmErrorSlot.getComponentCount() > 0) {
            confirmErrorSlot.removeAll();
            confirmErrorSlot.revalidate();
            confirmErrorSlot.repaint();
        }
    }

    private Icon checkIcon(boolean selected) {
        return new Icon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 16; }
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? ChatStyles.PEACH : ChatStyles.WHITE);
                g.fillRoundRect(x, y, 16, 16, 5, 5);
                if (!selected) {
                    g.setColor(ChatStyles.LINE);
                    g.drawRoundRect(x, y, 15, 15, 5, 5);
                } else {
                    g.setColor(ChatStyles.TEXT);
                    g.drawLine(x + 4, y + 8, x + 7, y + 11);
                    g.drawLine(x + 7, y + 11, x + 12, y + 5);
                }
                g.dispose();
            }
        };
    }
}
