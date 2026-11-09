package vn.chat.user.gui.chat;

import vn.chat.common.model.User;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Tìm kiếm và xóa tin nhắn (U10).
 * Phân công: [TV2] Phụ trách chính
 */
public class MessageSearchDeletePanel {

    private final User currentUser;

    public MessageSearchDeletePanel(User user) {
        this.currentUser = user;
    }

    public void showDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Tìm kiếm & Xóa tin nhắn (U10) - [TV2]", true);
        dialog.setSize(480, 320);
        dialog.setLocationRelativeTo(parent);
        dialog.setLayout(new BorderLayout(12, 12));

        JLabel lbl = new JLabel("<html><center><b>// TODO: [TV2] Tìm kiếm tin nhắn theo từ khóa / thời gian</b><br>Chức năng xóa tin nhắn (Xóa phía tôi hoặc Xóa phía mọi người)</center></html>", SwingConstants.CENTER);
        dialog.add(lbl, BorderLayout.CENTER);

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dialog.dispose());
        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        pnl.add(btnClose);
        dialog.add(pnl, BorderLayout.SOUTH);

        dialog.setVisible(true);
    }
}
