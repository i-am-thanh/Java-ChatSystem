package vn.chat.user.gui.friend;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Tìm kiếm người dùng (U07).
 * Phân công: [TV1] Phụ trách chính
 */
public class UserSearchPanel extends JPanel {

    private final User currentUser;

    public UserSearchPanel(User user) {
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.add(new JLabel("Tìm người dùng:"));
        JTextField txtSearch = new JTextField(20);
        JButton btnSearch = new JButton("Tìm kiếm");
        top.add(txtSearch);
        top.add(btnSearch);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV1] Hoàn thiện tìm kiếm người dùng theo tên hoặc email</b><br>Nút Gửi lời mời kết bạn (U07)</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(top, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
