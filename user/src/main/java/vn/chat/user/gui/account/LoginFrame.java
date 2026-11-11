package vn.chat.user.gui.account;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.navigation.MainFrame;

import javax.swing.*;
import java.awt.*;
import java.util.Optional;

/**
 * Màn hình Đăng nhập (U01).
 * Phân công: [TV1] Phụ trách chính
 */
public class LoginFrame extends JFrame {

    private final AccountBUS accountBUS = new AccountBUS();
    private final JTextField txtUsername = new JTextField("nguyenvana", 20);
    private final JPasswordField txtPassword = new JPasswordField("Pass@123", 20);
    private final JLabel lblMessage = new JLabel(" ");

    public LoginFrame() {
        super("ChatSystem - Đăng nhập (U01)");
        initUI();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(420, 480);
        setLocationRelativeTo(null);
        getContentPane().setBackground(AppTheme.BACKGROUND);
        setLayout(new GridBagLayout());

        JPanel card = AppTheme.createCardPanel();
        card.setPreferredSize(new Dimension(360, 400));
        card.setLayout(new BorderLayout(0, 16));

        // Header
        JPanel header = new JPanel(new GridLayout(2, 1, 0, 4));
        header.setOpaque(false);
        JLabel lblTitle = new JLabel("💬 ChatSystem", SwingConstants.CENTER);
        lblTitle.setFont(AppFont.h1());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JLabel lblSub = new JLabel("Đồ án môn học Lập trình ứng dụng Java", SwingConstants.CENTER);
        lblSub.setFont(AppFont.small());
        lblSub.setForeground(AppTheme.TEXT_SECONDARY);
        header.add(lblTitle);
        header.add(lblSub);

        // Form
        JPanel form = new JPanel(new GridLayout(6, 1, 0, 8));
        form.setOpaque(false);

        form.add(new JLabel("Tên đăng nhập:"));
        form.add(txtUsername);
        form.add(new JLabel("Mật khẩu:"));
        form.add(txtPassword);

        lblMessage.setForeground(AppTheme.DANGER);
        lblMessage.setHorizontalAlignment(SwingConstants.CENTER);
        form.add(lblMessage);

        JButton btnLogin = new JButton("Đăng nhập");
        btnLogin.setBackground(AppTheme.PRIMARY);
        btnLogin.setForeground(Color.WHITE);
        btnLogin.setFont(AppFont.bodyBold());
        btnLogin.addActionListener(e -> handleLogin());
        form.add(btnLogin);

        // Footer Actions
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        footer.setOpaque(false);

        JButton btnRegister = new JButton("Đăng ký");
        btnRegister.addActionListener(e -> new RegisterDialog(this).setVisible(true));

        JButton btnForgot = new JButton("Quên mật khẩu?");
        btnForgot.addActionListener(e -> new ForgotPasswordDialog(this).setVisible(true));

        footer.add(btnRegister);
        footer.add(btnForgot);

        card.add(header, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(footer, BorderLayout.SOUTH);

        add(card);
    }

    private void handleLogin() {
        String username = txtUsername.getText().trim();
        String password = new String(txtPassword.getPassword());

        // TODO: [TV1] Kiểm tra validation form đăng nhập U01
        Optional<User> userOpt = accountBUS.login(username, password);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            JOptionPane.showMessageDialog(this, "Đăng nhập thành công! Chào mừng " + user.getFullName(),
                    "Thông báo", JOptionPane.INFORMATION_MESSAGE);
            dispose();
            new MainFrame(user).setVisible(true);
        } else {
            lblMessage.setText("Sai tên đăng nhập hoặc mật khẩu!");
        }
    }
}
