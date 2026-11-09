package vn.chat.user.gui.friend;

import vn.chat.common.model.User;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Hủy kết bạn / Chặn người dùng (U08).
 * Phân công: [TV1] Phụ trách chính
 */
public class ConfirmUnfriendBlockDialog extends JDialog {

    public ConfirmUnfriendBlockDialog(JFrame parent, User targetUser, User currentUser) {
        super(parent, "Xác nhận Hủy kết bạn / Chặn (U08) - [TV1]", true);
        setSize(360, 180);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout(12, 12));

        JLabel lbl = new JLabel("<html><center><b>// TODO: [TV1] Xác nhận hủy kết bạn hoặc chặn</b><br>Khi chặn: không thể gửi tin nhắn và không hiển thị trong tìm kiếm</center></html>", SwingConstants.CENTER);
        add(lbl, BorderLayout.CENTER);

        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dispose());
        pnl.add(btnClose);
        add(pnl, BorderLayout.SOUTH);
    }
}
