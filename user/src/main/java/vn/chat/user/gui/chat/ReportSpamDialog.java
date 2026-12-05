package vn.chat.user.gui.chat;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;

import javax.swing.*;
import java.awt.*;

/** U12: gửi báo cáo qua BUS trong nền; giữ các frame preview dùng khi rà giao diện. */
public class ReportSpamDialog extends JDialog {
    /** Cấu hình frame UI, không phải trạng thái của báo cáo trong dữ liệu. */
    public enum Presentation { FORM, FORM_FILLED, REASON_ERROR, CONFIRMATION }

    private final JFrame parentFrame;
    private final String targetName;
    private final String targetUsername;
    private final String evidenceText;
    private final String evidenceTime;
    private final JTextArea reason;
    private final JCheckBox evidence = new JCheckBox();
    private boolean live,busy,submitted;
    private long reporterId,targetId;
    private Long messageId;
    private String failure;
    private vn.chat.user.bus.SpamReportBUS bus;
    private SwingWorker<vn.chat.common.model.SpamReport,Void> worker;

    public ReportSpamDialog(JFrame parent,String name,String username,String message,String time,long reporter,long target,Long messageId){
        this(parent,name,username,message,time,Presentation.FORM);
        live=true;reporterId=reporter;targetId=target;this.messageId=messageId;bus=new vn.chat.user.bus.SpamReportBUS();
    }

    public ReportSpamDialog(JFrame parent, User targetUser, User reporter) {
        this(parent, targetUser, reporter, Presentation.FORM);
    }

    public ReportSpamDialog(JFrame parent, User targetUser, User reporter, Presentation presentation) {
        this(parent, displayName(targetUser), targetUser == null ? "tranthibich" : targetUser.getUsername(),
                "Nhấn vào đường dẫn này để nhận quà.", "09:42", presentation);
    }

    /** Chỉ nhận nội dung đang hiển thị ở chat, không truy vấn hoặc ghi dữ liệu người dùng. */
    public ReportSpamDialog(JFrame parent, String name, String username, String message, String time) {
        this(parent, name, username, message, time, Presentation.FORM);
    }

    private ReportSpamDialog(JFrame parent, String name, String username, String message, String time, Presentation presentation) {
        super(parent, "Báo cáo spam", true);
        parentFrame = parent;
        targetName = name == null ? "" : name;
        targetUsername = username == null ? "" : username;
        evidenceText = message;
        evidenceTime = time == null ? "" : time;
        // Chỉ có câu chữ trình bày theo frame; không tạo dữ liệu mock hoặc báo cáo.
        String text = presentation == Presentation.FORM_FILLED || presentation == Presentation.CONFIRMATION
                ? "Người này liên tục gửi đường dẫn quảng cáo không mong muốn." : "";
        reason = U12View.area(text, "Nhập lý do bạn muốn báo cáo người này...");
        reason.getAccessibleContext().setAccessibleName("Lý do báo cáo");
        reason.setName("spamReason");evidence.setName("spamAttach");
        evidence.setOpaque(false); evidence.setBorder(BorderFactory.createEmptyBorder());
        evidence.setIcon(checkIcon(false)); evidence.setSelectedIcon(checkIcon(true));
        evidence.setSelected(message != null);
        evidence.setEnabled(message != null);
        evidence.getAccessibleContext().setAccessibleName("Đính kèm tin nhắn");
        render(presentation);
        boolean confirmation = presentation == Presentation.CONFIRMATION;
        U12View.configure(this, parent, 660, confirmation ? 414 : 544, 96, confirmation ? -1 : 6);
    }

    private void render(Presentation presentation) {
        boolean confirmation = presentation == Presentation.CONFIRMATION;
        JPanel surface = U12View.surface();
        surface.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        if (confirmation) buildConfirmation(surface);
        else buildForm(surface, presentation);
        setContentPane(surface);
        U12View.position(this, parentFrame, 660, confirmation ? 414 : 544, 96, confirmation ? -1 : 6);
        revalidate(); repaint();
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
        JPanel message = U12View.column(); message.setOpaque(false);
        JPanel caption = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS); caption.setOpaque(false);
        caption.add(ChatStyles.label("Tin nhắn đính kèm", 12, true, ChatStyles.TEXT), BorderLayout.CENTER);
        caption.add(evidence, BorderLayout.EAST);
        message.add(U12View.fixed(caption, 16)); message.add(Box.createVerticalStrut(6));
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
        form.add(U12View.fixed(U12View.textBox(reason, ChatStyles.WHITE, presentation == Presentation.REASON_ERROR), 104));
        form.add(Box.createVerticalStrut(8));
        JPanel errorSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        if (presentation == Presentation.REASON_ERROR) {
            errorSlot.add(ChatStyles.label(failure==null?"Vui lòng nhập lý do báo cáo, không chỉ khoảng trắng.":failure, 11, false, ChatStyles.ERROR));
        }
        form.add(U12View.fixed(errorSlot, 16));
        surface.add(form, BorderLayout.NORTH);

        JPanel footer = ChatStyles.panel(new BorderLayout(0, 60), ChatStyles.WHITE);
        footer.add(ChatStyles.label("Báo cáo sẽ được quản trị viên xem xét.", 12, false, ChatStyles.MUTED), BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        JButton cancel = U12View.button("Hủy", false, 112); cancel.addActionListener(event -> dispose());
        JButton next = U12View.button("Tiếp tục", true, 178);
        // Preview chỉ chuyển frame; luồng thật kiểm tra lý do trước bước xác nhận.
        next.setName("spamNext");next.setEnabled(live?!busy:presentation!=Presentation.REASON_ERROR);
        next.addActionListener(event -> {
            if(live)try{vn.chat.user.bus.SpamReportBUS.validateReason(reason.getText());failure=null;}
            catch(IllegalArgumentException invalid){failure=invalid.getMessage();render(Presentation.REASON_ERROR);return;}
            render(Presentation.CONFIRMATION);
        });
        actions.add(cancel); actions.add(Box.createHorizontalStrut(12)); actions.add(next);
        footer.add(actions, BorderLayout.SOUTH);
        surface.add(footer, BorderLayout.SOUTH);
    }

    private void buildConfirmation(JPanel surface) {
        JPanel content = U12View.column();
        content.add(U12View.fixed(U12View.heading(this, submitted?"Đã gửi báo cáo spam":"Gửi báo cáo spam?", "u12-spam"), 28));
        content.add(Box.createVerticalStrut(20));
        content.add(U12View.fixed(profile(), 40));
        content.add(Box.createVerticalStrut(26));
        content.add(U12View.fixed(ChatStyles.label("Lý do", 13, true, ChatStyles.TEXT), 18));
        content.add(Box.createVerticalStrut(12));
        JTextArea detail = U12View.area(reason.getText(), ""); detail.setEditable(false);
        detail.setForeground(ChatStyles.MUTED);
        content.add(U12View.fixed(detail, 32));
        content.add(Box.createVerticalStrut(24));
        content.add(U12View.fixed(ChatStyles.label(evidence.isSelected()
                ? "Minh chứng: " + targetName + (evidenceTime.isEmpty() ? "." : " lúc " + evidenceTime + ".") : "Không đính kèm tin nhắn.",
                12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(12));
        content.add(U12View.fixed(ChatStyles.label("Thời gian báo cáo sẽ do hệ thống ghi nhận.", 12, false, ChatStyles.MUTED), 16));
        content.add(Box.createVerticalStrut(28));
        content.add(U12View.fixed(ChatStyles.label(failure==null?"Báo cáo không tự động khóa tài khoản.":failure, 12, false, failure==null?ChatStyles.MUTED:ChatStyles.ERROR), 16));
        surface.add(content, BorderLayout.NORTH);

        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        JButton cancel = U12View.button(submitted?"Đóng":"Hủy", false, 112); cancel.setEnabled(!busy);cancel.addActionListener(event -> dispose());
        JButton submit = U12View.button("Gửi báo cáo", true, 200);
        submit.setName("spamSubmit");submit.setEnabled(!busy&&!submitted);submit.setVisible(!submitted);
        submit.addActionListener(event->{if(live)sendReport();});
        actions.add(cancel); actions.add(Box.createHorizontalStrut(14)); actions.add(submit);
        surface.add(actions, BorderLayout.SOUTH);
    }

    private void sendReport(){
        if(busy||submitted)return;busy=true;failure=null;
        String text=reason.getText();Long attachment=evidence.isSelected()?messageId:null;
        render(Presentation.CONFIRMATION);
        worker=new SwingWorker<>(){
            @Override protected vn.chat.common.model.SpamReport doInBackground(){return bus.report(reporterId,targetId,attachment,text);}
            @Override protected void done(){try{get();submitted=true;}catch(java.util.concurrent.CancellationException ignored){return;}
                catch(Exception e){failure=ChatTasks.message(e instanceof java.util.concurrent.ExecutionException?e.getCause():e);}
                finally{busy=false;}
                if(isDisplayable())render(Presentation.CONFIRMATION);
            }
        };worker.execute();
    }

    private Icon checkIcon(boolean selected) {
        return new Icon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 16; }
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? ChatStyles.PEACH : ChatStyles.WHITE); g.fillRoundRect(x, y, 16, 16, 5, 5);
                if (!selected) { g.setColor(ChatStyles.LINE); g.drawRoundRect(x, y, 15, 15, 5, 5); }
                else {
                    g.setColor(ChatStyles.TEXT); g.drawLine(x + 4, y + 8, x + 7, y + 11); g.drawLine(x + 7, y + 11, x + 12, y + 5);
                }
                g.dispose();
            }
        };
    }
}
