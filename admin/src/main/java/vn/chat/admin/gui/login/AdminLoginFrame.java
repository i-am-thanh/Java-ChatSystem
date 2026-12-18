package vn.chat.admin.gui.login;

import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.AdminWindowChrome;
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
        AdminWindowChrome.install(this);

        JPanel columns = new JPanel(new GridBagLayout());
        columns.setName("adminLoginColumns");
        JComponent brand = buildBrand();
        JComponent form = buildForm();
        brand.setPreferredSize(new Dimension(0, 0));
        form.setPreferredSize(new Dimension(0, 0));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.weightx = 0.40625;
        columns.add(brand, c);
        c.gridx = 1;
        c.weightx = 0.59375;
        columns.add(form, c);
        add(columns, BorderLayout.CENTER);
        setSize(1024, 720);
        setMinimumSize(new Dimension(860, 480));
        setLocationRelativeTo(null);
        getRootPane().setDefaultButton(btnLogin);
        SwingUtilities.invokeLater(txtUsername::requestFocusInWindow);
    }

    private JComponent buildBrand() {
        JPanel brand = new JPanel();
        brand.setName("adminLoginBrand");
        brand.setBackground(AdminFrame.SIDEBAR_BG);
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setBorder(new EmptyBorder(46, 44, 24, 24));
        JPanel logo = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        logo.setOpaque(false);
        JPanel mark = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D copy = (Graphics2D) g.create();
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(Color.WHITE);
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), 32, 32);
                copy.dispose();
                super.paintComponent(g);
            }
        };
        mark.setOpaque(false);
        mark.setPreferredSize(new Dimension(48, 48));
        mark.add(new JLabel(AdminWindowChrome.chatIcon(25, AdminUi.ACCENT)));
        logo.add(mark);
        logo.add(Box.createHorizontalStrut(14));
        logo.add(label("ChatMe", 28, true));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);
        logo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        brand.add(logo);
        brand.add(Box.createVerticalStrut(56));
        brand.add(brandLine("Gần nhau hơn,", 32, true, 47));
        brand.add(brandLine("qua từng tin nhắn.", 32, true, 47));
        brand.add(Box.createVerticalStrut(20));
        brand.add(brandLine("Một lời chào nhỏ,", 15, false, 25));
        brand.add(brandLine("mở ra những kết nối lớn.", 15, false, 25));
        brand.add(Box.createVerticalGlue());
        return brand;
    }

    private static JLabel label(String text, int size, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(bold ? AdminUi.bold(size) : AdminUi.font(size));
        label.setForeground(AdminUi.TEXT);
        return label;
    }

    private static JLabel brandLine(String text, int size, boolean bold, int height) {
        JLabel line = label(text, size, bold);
        line.setAlignmentX(Component.LEFT_ALIGNMENT);
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        line.setPreferredSize(new Dimension(300, height));
        return line;
    }

    private static void row(JPanel form, JComponent component, int height) {
        Dimension size = new Dimension(360, height);
        component.setMinimumSize(size);
        component.setPreferredSize(size);
        component.setMaximumSize(size);
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(component);
    }

    private JComponent buildForm() {
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        row(form, label("Đăng nhập quản trị", 26, true), 36);
        form.add(Box.createVerticalStrut(2));
        JLabel subtitle = AdminUi.mutedLabel("Đăng nhập bằng tài khoản quản trị viên.");
        subtitle.setFont(AdminUi.font(12));
        row(form, subtitle, 18);
        form.add(Box.createVerticalStrut(12));
        JPanel illustration = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        illustration.setOpaque(false);
        illustration.add(new LoginIllustration());
        row(form, illustration, 124);
        form.add(Box.createVerticalStrut(4));
        JLabel usernameLabel = label("Tên đăng nhập", 12, true);
        usernameLabel.setLabelFor(txtUsername);
        row(form, usernameLabel, 18);
        form.add(Box.createVerticalStrut(6));
        txtUsername.putClientProperty("JTextField.leadingIcon", new AdminUi.LineIcon(AdminUi.LineIcon.Kind.USER, AdminUi.MUTED, 18));
        txtPassword.putClientProperty("JTextField.leadingIcon", new AdminUi.LineIcon(AdminUi.LineIcon.Kind.LOCK, AdminUi.MUTED, 18));
        row(form, txtUsername, 44);
        form.add(Box.createVerticalStrut(10));
        JLabel passwordLabel = label("Mật khẩu", 12, true);
        passwordLabel.setLabelFor(txtPassword);
        row(form, passwordLabel, 18);
        form.add(Box.createVerticalStrut(6));
        row(form, txtPassword, 44);
        lblError.setFont(AdminUi.font(11));
        lblError.setForeground(AdminUi.DANGER_TEXT);
        row(form, lblError, 18);
        form.add(Box.createVerticalStrut(6));
        btnLogin.setFont(AdminUi.bold(13));
        row(form, btnLogin, 44);
        btnLogin.addActionListener(e -> attemptLogin());

        FormViewport viewport = new FormViewport();
        // Cùng vị trí form User; phần dưới dành cho liên kết của User không có ở Admin.
        viewport.setBorder(new EmptyBorder(24, 32, 174, 32));
        GridBagConstraints c = new GridBagConstraints();
        c.weightx = 1;
        c.weighty = 1;
        viewport.add(form, c);
        JScrollPane scroll = new JScrollPane(viewport,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setName("adminLoginFormScroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setBackground(Color.WHITE);
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    private static final class FormViewport extends JPanel implements Scrollable {
        FormViewport() { super(new GridBagLayout()); setBackground(Color.WHITE); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(20, r.height - 40); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }

    private static final class LoginIllustration extends JPanel {
        private final BufferedImage image;
        LoginIllustration() {
            setOpaque(false);
            setPreferredSize(new Dimension(248, 124));
            try (InputStream in = AdminLoginFrame.class.getResourceAsStream("/vn/chat/admin/chatme-login-chibi.png")) {
                if (in == null) throw new IllegalStateException("Thiếu ảnh đăng nhập ChatMe.");
                image = ImageIO.read(in);
            } catch (java.io.IOException error) {
                throw new IllegalStateException("Không đọc được ảnh đăng nhập ChatMe.", error);
            }
            getAccessibleContext().setAccessibleName("Hai người đang trò chuyện");
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int height = getWidth() * image.getHeight() / image.getWidth();
            g.drawImage(image, 0, 0, getWidth(), height, null);
            g.dispose();
        }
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

}
