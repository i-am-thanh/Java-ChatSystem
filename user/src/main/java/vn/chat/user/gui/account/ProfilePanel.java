package vn.chat.user.gui.account;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Thông tin cá nhân (U04).
 * Phân công: [TV1] Phụ trách chính
 */
public class ProfilePanel extends JPanel {

    private final User currentUser;

    public ProfilePanel(User user) {
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(16, 16));
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JPanel header = new JPanel(new GridLayout(2, 1, 0, 4));
        JLabel lblTitle = new JLabel("👤 Hồ sơ cá nhân (U04) - [TV1]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JLabel lblSub = new JLabel("Xem và cập nhật thông tin họ tên, ngày sinh, địa chỉ, đổi mật khẩu");
        lblSub.setFont(AppFont.small());
        lblSub.setForeground(AppTheme.TEXT_SECONDARY);
        header.add(lblTitle);
        header.add(lblSub);

        JPanel content = AppTheme.createCardPanel();
        content.setLayout(new GridLayout(6, 2, 8, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        content.add(new JLabel("Tên đăng nhập:"));
        content.add(new JLabel(currentUser != null ? currentUser.getUsername() : ""));

        content.add(new JLabel("Họ và tên:"));
        content.add(new JTextField(currentUser != null ? currentUser.getFullName() : ""));

        content.add(new JLabel("Email:"));
        content.add(new JTextField(currentUser != null ? currentUser.getEmail() : ""));

        content.add(new JLabel("Địa chỉ:"));
        content.add(new JTextField(currentUser != null ? currentUser.getAddress() : ""));

        JButton btnSave = new JButton("Lưu thay đổi");
        btnSave.setBackground(AppTheme.PRIMARY);
        btnSave.setForeground(Color.WHITE);
        btnSave.addActionListener(e -> {
            // TODO: [TV1] Hoàn thiện cập nhật hồ sơ cá nhân và đổi mật khẩu U04
            JOptionPane.showMessageDialog(this, "Thông tin đã được lưu!");
        });

        add(header, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
        add(btnSave, BorderLayout.SOUTH);
    }
}
