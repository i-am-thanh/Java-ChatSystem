package vn.chat.user.gui.group;

import vn.chat.common.model.User;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Quản lý nhóm trò chuyện (U11).
 * Phân công: [TV2] Phụ trách chính
 */
public class GroupDialog extends JDialog {

    public GroupDialog(JFrame parent, User currentUser) {
        super(parent, "Tạo và Quản lý nhóm (U11) - [TV2]", true);
        setSize(460, 320);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout(12, 12));

        JLabel lbl = new JLabel("<html><center><b>// TODO: [TV2] Tạo nhóm chat mới, thêm/xóa thành viên</b><br>Phân quyền Admin nhóm (BR-04.05: tối đa 3 admin)</center></html>", SwingConstants.CENTER);
        add(lbl, BorderLayout.CENTER);

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dispose());
        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        pnl.add(btnClose);
        add(pnl, BorderLayout.SOUTH);
    }
}
