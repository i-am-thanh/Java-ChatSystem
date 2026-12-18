package vn.chat.user.gui.chat;

import javax.swing.*;
import java.awt.*;

/** Thông báo hoàn tất dùng chung kiểu hộp thoại với form báo cáo spam. */
final class SpamReportSuccessDialog extends JDialog {
    SpamReportSuccessDialog(JFrame parent, String targetName) {
        super(parent, "Đã gửi báo cáo", true);
        JPanel surface = U12View.surface();
        surface.add(U12View.heading(this, "Đã gửi báo cáo", "u12-spam"), BorderLayout.NORTH);

        JPanel content = U12View.column();
        content.setBorder(BorderFactory.createEmptyBorder(24, 0, 24, 0));
        String target = targetName == null || targetName.isBlank() ? "tài khoản này" : targetName;
        JTextArea message = U12View.area("Báo cáo của bạn về " + target
                + " đã được gửi.\n\nQuản trị viên sẽ xem xét báo cáo của bạn.", "");
        message.setName("spamSuccessMessage");
        message.setEditable(false);
        JScrollPane scroll = new JScrollPane(message);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(ChatStyles.WHITE);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        content.add(scroll);
        surface.add(content, BorderLayout.CENTER);

        JButton close = U12View.button("Đã hiểu", true, 128);
        close.setName("spamSuccessClose");
        close.addActionListener(e -> dispose());
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
        actions.add(close);
        surface.add(actions, BorderLayout.SOUTH);
        setContentPane(surface);
        getRootPane().setDefaultButton(close);
        U12View.configure(this, parent, 540, 280, 0, 0);
    }

    @Override public void setVisible(boolean visible) {
        if (!visible) {
            U12View.restoreOverlay(this);
            super.setVisible(false);
            return;
        }
        U12View.showOverlay(this);
        try { super.setVisible(true); }
        finally { U12View.restoreOverlay(this); }
    }

    @Override public void dispose() {
        U12View.restoreOverlay(this);
        super.dispose();
    }
}
