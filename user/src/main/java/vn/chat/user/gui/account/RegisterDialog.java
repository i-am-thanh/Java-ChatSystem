package vn.chat.user.gui.account;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.AccountBUS;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;

/**
 * Dialog Đăng ký tài khoản mới (U02).
 * Phân công: [TV1] Phụ trách chính
 */
public class RegisterDialog extends JDialog {

    private final AccountBUS accountBUS = new AccountBUS();
    private final JTextField txtUsername = new JTextField(20);
    private final JPasswordField txtPassword = new JPasswordField(20);
    private final JTextField txtFullName = new JTextField(20);
    private final JTextField txtEmail = new JTextField(20);

    public RegisterDialog(JFrame parent) {
        super(parent, "Đăng ký tài khoản mới (U02) - [TV1]", true);
        initUI();
    }

    private void initUI() {
        setSize(400, 420);
        setLocationRelativeTo(getParent());
        setLayout(new BorderLayout(16, 16));

        JPanel form = new JPanel(new GridLayout(8, 1, 0, 6));
        form.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));

        form.add(new JLabel("Tên đăng nhập:"));
        form.add(txtUsername);
        form.add(new JLabel("Họ và tên:"));
        form.add(txtFullName);
        form.add(new JLabel("Email:"));
        form.add(txtEmail);
        form.add(new JLabel("Mật khẩu (ít nhất 8 ký tự, hoa, thường, số, ký tự đặc biệt):"));
        form.add(txtPassword);

        JPanel pnlButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnCancel = new JButton("Hủy");
        btnCancel.addActionListener(e -> dispose());

        JButton btnSubmit = new JButton("Đăng ký");
        btnSubmit.setBackground(AppTheme.PRIMARY);
        btnSubmit.setForeground(Color.WHITE);
        btnSubmit.addActionListener(e -> handleRegister());

        pnlButtons.add(btnCancel);
        pnlButtons.add(btnSubmit);

        add(form, BorderLayout.CENTER);
        add(pnlButtons, BorderLayout.SOUTH);
    }

    private void handleRegister() {
        // TODO: [TV1] Hoàn thiện validation regex mật khẩu mạnh và kiểm tra trùng username U02
        User newUser = new User(0L, txtUsername.getText().trim(), new String(txtPassword.getPassword()),
                txtFullName.getText().trim(), "TP.HCM", LocalDate.of(2000, 1, 1), Gender.MALE,
                txtEmail.getText().trim(), AccountStatus.ACTIVE);

        boolean ok = accountBUS.register(newUser);
        if (ok) {
            JOptionPane.showMessageDialog(this, "Đăng ký thành công! Vui lòng đăng nhập.");
            dispose();
        } else {
            JOptionPane.showMessageDialog(this, "Đăng ký thất bại hoặc trùng thông tin!", "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }
}
