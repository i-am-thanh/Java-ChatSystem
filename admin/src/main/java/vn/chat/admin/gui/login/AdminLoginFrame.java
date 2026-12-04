package vn.chat.admin.gui.login;

import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.navigation.AdminFrame;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.model.User;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.function.Consumer;

/**
 * Màn hình đăng nhập của ứng dụng Quản trị (Q5, Mốc 1 V2).
 * Đăng nhập qua TLS tới server; chỉ tài khoản có role ADMIN và đang hoạt động mới vào được (NFR-12).
 * Phân công: [TV3]
 */
public class AdminLoginFrame extends JFrame {

    private final JTextField txtUsername = AdminUi.textField("Nhập tên đăng nhập");
    private final JPasswordField txtPassword = AdminUi.passwordField("Nhập mật khẩu");
    private final JLabel lblError = new JLabel(" ");
    private final JButton btnLogin = AdminUi.primaryButton("Đăng nhập");
    private final Consumer<User> onSuccess;

    public AdminLoginFrame(Consumer<User> onSuccess) {
        super("ChatMe · Đăng nhập quản trị");
        this.onSuccess = onSuccess;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setIconImages(AdminFrame.windowIconImages());
        setLayout(new BorderLayout());
        add(buildBrand(), BorderLayout.WEST);
        add(buildForm(), BorderLayout.CENTER);
        ((JComponent) getContentPane()).setPreferredSize(new Dimension(820, 500));
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
        getRootPane().setDefaultButton(btnLogin);
        SwingUtilities.invokeLater(txtUsername::requestFocusInWindow);
    }

    private JComponent buildBrand() {
        JPanel brand = new JPanel(new GridBagLayout());
        brand.setBackground(AdminFrame.SIDEBAR_BG);
        brand.setPreferredSize(new Dimension(320, 0));
        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        JLabel logo = new JLabel(logoIcon(132, 140));
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel name = new JLabel("ChatMe");
        name.setFont(AdminUi.bold(30));
        name.setForeground(AdminFrame.TEXT_DARK);
        name.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel role = new JLabel("QUẢN TRỊ");
        role.setFont(AdminUi.bold(12));
        role.setForeground(AdminFrame.ACCENT_BROWN);
        role.setAlignmentX(Component.CENTER_ALIGNMENT);

        stack.add(logo);
        stack.add(Box.createVerticalStrut(18));
        stack.add(name);
        stack.add(Box.createVerticalStrut(4));
        stack.add(role);
        brand.add(stack);
        return brand;
    }

    private JComponent buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(AdminUi.BG);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(new EmptyBorder(0, 0, 0, 0));

        JLabel title = new JLabel("Đăng nhập quản trị");
        title.setFont(AdminUi.bold(24));
        title.setForeground(AdminUi.TEXT);
        JLabel subtitle = AdminUi.mutedLabel("Dùng tài khoản có quyền quản trị viên của hệ thống.");
        subtitle.setFont(AdminUi.font(12.5f));

        Dimension field = new Dimension(360, AdminUi.FIELD_HEIGHT + 4);
        for (JComponent c : new JComponent[]{txtUsername, txtPassword, btnLogin}) {
            c.setPreferredSize(field);
            c.setMaximumSize(field);
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        lblError.setFont(AdminUi.font(12.5f));
        lblError.setForeground(AdminUi.DANGER_TEXT);

        for (JComponent c : new JComponent[]{title, subtitle, lblError}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        box.add(title);
        box.add(Box.createVerticalStrut(6));
        box.add(subtitle);
        box.add(Box.createVerticalStrut(28));
        box.add(label("Tên đăng nhập"));
        box.add(Box.createVerticalStrut(8));
        box.add(txtUsername);
        box.add(Box.createVerticalStrut(16));
        box.add(label("Mật khẩu"));
        box.add(Box.createVerticalStrut(8));
        box.add(txtPassword);
        box.add(Box.createVerticalStrut(10));
        box.add(lblError);
        box.add(Box.createVerticalStrut(14));
        box.add(btnLogin);

        btnLogin.addActionListener(e -> attemptLogin());
        form.add(box);
        return form;
    }

    private static JLabel label(String text) {
        JLabel l = AdminUi.fieldLabel(text);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** Hiện thông báo phía trên nút Đăng nhập (ví dụ sau khi mất kết nối). */
    public void showMessage(String message) {
        lblError.setText(message == null || message.isBlank() ? " " : message);
    }

    private void attemptLogin() {
        String username = txtUsername.getText().trim();
        char[] password = txtPassword.getPassword();
        if (username.isEmpty() || password.length == 0) {
            showMessage("Vui lòng nhập tên đăng nhập và mật khẩu.");
            return;
        }
        setBusy(true);
        showMessage(" ");
        String secret = new String(password);
        java.util.Arrays.fill(password, '\0');
        new SwingWorker<User, Void>() {
            @Override
            protected User doInBackground() {
                return AdminRuntime.login(username, secret);
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    User admin = get();
                    txtPassword.setText("");
                    dispose();
                    onSuccess.accept(admin);
                } catch (java.util.concurrent.ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    showMessage(cause != null && cause.getMessage() != null ? cause.getMessage()
                            : "Đăng nhập không thành công. Vui lòng thử lại.");
                    txtPassword.selectAll();
                    txtPassword.requestFocusInWindow();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        txtUsername.setEnabled(!busy);
        txtPassword.setEnabled(!busy);
        btnLogin.setEnabled(!busy);
        btnLogin.setText(busy ? "Đang đăng nhập..." : "Đăng nhập");
        setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private static Icon logoIcon(int w, int h) {
        try (InputStream in = AdminLoginFrame.class.getResourceAsStream("/vn/chat/admin/chatme-admin-logo.png")) {
            if (in == null) {
                return null;
            }
            BufferedImage img = ImageIO.read(in);
            return new Icon() {
                @Override
                public void paintIcon(Component c, Graphics g, int x, int y) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    g2.drawImage(img, x, y, w, h, null);
                    g2.dispose();
                }

                @Override
                public int getIconWidth() {
                    return w;
                }

                @Override
                public int getIconHeight() {
                    return h;
                }
            };
        } catch (Exception e) {
            return null;
        }
    }
}
