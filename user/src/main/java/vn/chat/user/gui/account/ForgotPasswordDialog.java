package vn.chat.user.gui.account;

import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.AccountBUS;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Quên mật khẩu (U03).
 * Phân công: [TV1] Phụ trách chính
 */
public class ForgotPasswordDialog extends JDialog {

    private final AccountBUS accountBUS = new AccountBUS();
    private final JTextField txtEmail = new JTextField(20);

    public ForgotPasswordDialog(JFrame parent) {
        super(parent, "Quên mật khẩu (U03) - [TV1]", true);
        initUI();
    }

    private void initUI() {
        setSize(380, 220);
        setLocationRelativeTo(getParent());
        setLayout(new BorderLayout(16, 16));

        JPanel form = new JPanel(new GridLayout(3, 1, 0, 8));
        form.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));

        form.add(new JLabel("Nhập email đã đăng ký:"));
        form.add(txtEmail);

        JButton btnSubmit = new JButton("Gửi mật khẩu mới");
        btnSubmit.setBackground(AppTheme.PRIMARY);
        btnSubmit.setForeground(Color.WHITE);
        btnSubmit.addActionListener(e -> {
            // TODO: [TV1] Hoàn thiện gửi email cấp lại mật khẩu U03
            boolean ok = accountBUS.forgotPassword(txtEmail.getText().trim());
            if (ok) {
                JOptionPane.showMessageDialog(this, "Mật khẩu tạm thời đã được đặt lại thành: Reset@123");
                dispose();
            } else {
                JOptionPane.showMessageDialog(this, "Không tìm thấy tài khoản với email này!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        form.add(btnSubmit);

        add(form, BorderLayout.CENTER);
    }
}
