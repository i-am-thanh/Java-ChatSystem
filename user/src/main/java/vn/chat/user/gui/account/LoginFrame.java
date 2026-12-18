package vn.chat.user.gui.account;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.navigation.Navigator;

import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

/** U01 ChatMe — giao diện Swing V1, TV1; xác thực mock qua AccountBUS. */
public class LoginFrame extends JFrame {
    private static final Color INK = new Color(0x332821);
    private static final Color MUTED = new Color(0x826F65);
    private static final Color LINK = new Color(0xA64418);
    private static final Color LINE = new Color(0xE9DCD4);
    private static final Color ERROR = new Color(0xD91D12);
    private static final int FORM_WIDTH = 360;

    private final AccountBUS accountBUS = new AccountBUS();
    private final JTextField txtUsername = new JTextField();
    private final JPasswordField txtPassword = new JPasswordField();
    private final JButton btnEye = new JButton();
    private final PeachButton btnLogin = new PeachButton();
    private final JButton btnForgot = linkButton("Quên mật khẩu?");
    private final JButton btnRegister = linkButton("Đăng ký");
    private final JPanel usernameShell = inputShell(txtUsername, LoginIcon.Kind.USER, null);
    private final JPanel passwordShell = inputShell(txtPassword, LoginIcon.Kind.LOCK, btnEye);
    private final JLabel usernameError = errorLabel();
    private final JLabel passwordError = errorLabel();
    private final AlertPanel alert = new AlertPanel();
    private final Component alertGap = Box.createVerticalStrut(18);
    private final FormViewport formViewport = new FormViewport();
    private final Timer spinnerTimer = new Timer(40, e -> btnLogin.repaint());
    private final Timer mockDelay = new Timer(650, e -> startAuthentication());
    private final char passwordEcho = '\u2022';
    private SwingWorker<AccountBUS.LoginResult, Void> loginWorker;
    private LoginState state = LoginState.DEFAULT;
    private boolean missingUsername;
    private boolean missingPassword;
    private boolean closed;

    public LoginFrame() {
        this(LoginState.DEFAULT);
    }

    /** Mở trực tiếp một trạng thái để duyệt/chụp ảnh V1. */
    public LoginFrame(LoginState initialState) {
        super("ChatMe");
        setIconImages(vn.chat.common.ui.ChatMeWindowIcon.images());
        setName("U01");
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1024, 720);
        setMinimumSize(new Dimension(860, 480));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        getContentPane().setBackground(Color.WHITE);
        add(createTitleBar(), BorderLayout.NORTH);

        JPanel columns = new JPanel(new GridBagLayout());
        JPanel brand = createBrandPanel();
        JScrollPane formScroll = createFormScroll();
        // Cột theo tỷ lệ bản thiết kế, phần tử bên trong dùng LayoutManager.
        brand.setPreferredSize(new Dimension(0, 0));
        formScroll.setPreferredSize(new Dimension(0, 0));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.weightx = 0.40625;
        columns.add(brand, c);
        c.gridx = 1;
        c.weightx = 0.59375;
        columns.add(formScroll, c);
        add(columns, BorderLayout.CENTER);
        setGlassPane(new LoginResizeOverlay(this));
        getGlassPane().setVisible(true);

        txtUsername.setName("username");
        txtPassword.setName("password");
        txtUsername.getAccessibleContext().setAccessibleName("Tên đăng nhập");
        txtPassword.getAccessibleContext().setAccessibleName("Mật khẩu");
        txtPassword.setEchoChar(passwordEcho);
        btnEye.setName("togglePassword");
        btnEye.addActionListener(e -> togglePassword());
        updateEye(false);
        btnLogin.setName("login");
        btnLogin.addActionListener(e -> submit());
        btnForgot.addActionListener(e -> new ForgotPasswordDialog(this).setVisible(true));
        btnRegister.addActionListener(e -> new RegisterDialog(this).setVisible(true));
        getRootPane().setDefaultButton(btnLogin);
        getRootPane().registerKeyboardAction(e -> closeWindow(),
                KeyStroke.getKeyStroke(KeyEvent.VK_F4, InputEvent.ALT_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        mockDelay.setRepeats(false);
        addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent e) {
                txtUsername.requestFocusInWindow();
            }
        });

        if (initialState == LoginState.MISSING_INFORMATION) {
            missingUsername = true;
            missingPassword = true;
        } else if (initialState != LoginState.DEFAULT) {
            txtUsername.setText("nguyenvana");
            txtPassword.setText("Pass@123");
        }
        showState(initialState);
    }

    public LoginState getLoginState() {
        return state;
    }

    private JPanel createBrandPanel() { return AuthUi.brandPanel(); }

    private JScrollPane createFormScroll() {
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        addRow(form, label("Chào mừng trở lại", 26, true, INK), 36);
        gap(form, 2);
        addRow(form, label("Đăng nhập để tiếp tục trò chuyện cùng bạn bè.", 12, false, MUTED), 18);
        gap(form, 12);
        JPanel illustrationRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        illustrationRow.setOpaque(false);
        illustrationRow.add(new ChibiPanel());
        addRow(form, illustrationRow, 124);
        form.add(alertGap);
        form.add(alert);
        gap(form, 4);
        JLabel usernameLabel = label("Tên đăng nhập", 12, true, INK);
        usernameLabel.setLabelFor(txtUsername);
        addRow(form, usernameLabel, 18);
        gap(form, 6);
        addRow(form, usernameShell, 44);
        form.add(usernameError);
        gap(form, 10);
        JLabel passwordLabel = label("Mật khẩu", 12, true, INK);
        passwordLabel.setLabelFor(txtPassword);
        addRow(form, passwordLabel, 18);
        gap(form, 6);
        addRow(form, passwordShell, 44);
        form.add(passwordError);
        gap(form, 24);
        addRow(form, btnLogin, 44);
        gap(form, 8);
        addRow(form, centered(btnForgot), 28);
        gap(form, 10);
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        footer.setOpaque(false);
        footer.add(label("Chưa có tài khoản?", 12, false, MUTED));
        footer.add(btnRegister);
        addRow(form, footer, 28);
        GridBagConstraints c = new GridBagConstraints();
        c.weightx = 1;
        c.weighty = 1;
        formViewport.add(form, c);
        JScrollPane scroll = new JScrollPane(formViewport,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setBackground(Color.WHITE);
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    private JPanel inputShell(JTextField field, LoginIcon.Kind icon, JButton trailing) {
        JPanel shell = new JPanel(new BorderLayout(10, 0));
        shell.setBackground(Color.WHITE);
        shell.setBorder(new FieldBorder(LINE));
        shell.add(new JLabel(new LoginIcon(icon, 18, MUTED)), BorderLayout.WEST);
        field.setFont(AppFont.regular(13));
        field.setForeground(INK);
        field.setDisabledTextColor(INK);
        field.setCaretColor(INK);
        field.setSelectionColor(new Color(0xF6D7C1));
        field.setBorder(BorderFactory.createEmptyBorder());
        field.setOpaque(false);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                trailing == null ? "Nhập tên đăng nhập" : "Nhập mật khẩu");
        field.putClientProperty(FlatClientProperties.STYLE, "placeholderForeground: #A18F84");
        shell.add(field, BorderLayout.CENTER);
        if (trailing != null) {
            trailing.setPreferredSize(new Dimension(24, 32));
            trailing.setBorder(BorderFactory.createEmptyBorder());
            trailing.setContentAreaFilled(false);
            trailing.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            shell.add(trailing, BorderLayout.EAST);
        }
        return shell;
    }

    private void showState(LoginState next) {
        state = next;
        boolean missing = next == LoginState.MISSING_INFORMATION;
        usernameError.setVisible(missing && missingUsername);
        passwordError.setVisible(missing && missingPassword);
        usernameShell.setBorder(new FieldBorder(missing && missingUsername ? ERROR : LINE));
        passwordShell.setBorder(new FieldBorder(missing && missingPassword ? ERROR : LINE));
        String[] lines = switch (next) {
            case MISSING_INFORMATION -> new String[]{"Vui lòng nhập tên đăng nhập và mật khẩu."};
            case INVALID_CREDENTIALS -> new String[]{"Tên đăng nhập hoặc mật khẩu chưa đúng."};
            case LOCKED_ACCOUNT -> new String[]{"Tài khoản của bạn đang bị khóa.",
                    "Vui lòng liên hệ quản trị viên để được hỗ trợ."};
            case CONNECTION_ERROR -> new String[]{"Chưa thể kết nối với máy chủ.",
                    "Vui lòng kiểm tra kết nối và thử lại."};
            default -> new String[0];
        };
        alert.setLines(lines);
        alert.setVisible(lines.length > 0);
        alertGap.setVisible(lines.length > 0);
        int extraHeight = Math.max(0, lines.length - 1) * 18
                + (usernameError.isVisible() ? 14 : 0) + (passwordError.isVisible() ? 14 : 0);
        formViewport.setBorder(BorderFactory.createEmptyBorder(24, 32,
                Math.max(28, 100 - extraHeight), 32));
        boolean busy = next == LoginState.SIGNING_IN;
        txtUsername.setEnabled(!busy);
        txtPassword.setEnabled(!busy);
        btnEye.setEnabled(!busy);
        btnLogin.setEnabled(!busy);
        btnForgot.setEnabled(!busy);
        btnRegister.setEnabled(!busy);
        btnLogin.setText(busy ? "Đang đăng nhập..." : "Đăng nhập");
        btnLogin.setIcon(busy ? new LoginIcon(LoginIcon.Kind.LOADING, 20, INK) : null);
        if (busy) spinnerTimer.start(); else spinnerTimer.stop();
        formViewport.revalidate();
        formViewport.repaint();
    }

    private void submit() {
        if (state == LoginState.SIGNING_IN || closed) return;
        missingUsername = txtUsername.getText().isBlank();
        char[] password = txtPassword.getPassword();
        missingPassword = password.length == 0;
        java.util.Arrays.fill(password, '\0');
        if (missingUsername || missingPassword) {
            showState(LoginState.MISSING_INFORMATION);
            (missingUsername ? txtUsername : txtPassword).requestFocusInWindow();
            return;
        }
        showState(LoginState.SIGNING_IN);
        // Độ trễ minh họa V1 để nhìn thấy U01-05; Swing Timer không chặn giao diện.
        mockDelay.restart();
    }

    private void startAuthentication() {
        if (closed) return;
        String username = txtUsername.getText();
        char[] password = txtPassword.getPassword();
        loginWorker = new SwingWorker<>() {
            @Override protected AccountBUS.LoginResult doInBackground() {
                try {
                    return accountBUS.authenticate(username, new String(password));
                } finally {
                    java.util.Arrays.fill(password, '\0');
                }
            }

            @Override protected void done() {
                if (closed || isCancelled()) return;
                try {
                    AccountBUS.LoginResult result = get();
                    switch (result.status()) {
                        case SUCCESS -> Navigator.navigateToMain(LoginFrame.this, result.user());
                        case INVALID_CREDENTIALS -> showState(LoginState.INVALID_CREDENTIALS);
                        case LOCKED_ACCOUNT -> showState(LoginState.LOCKED_ACCOUNT);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    showState(LoginState.CONNECTION_ERROR);
                } catch (ExecutionException e) {
                    showState(LoginState.CONNECTION_ERROR);
                } catch (CancellationException ignored) {
                    // Cửa sổ đã đóng trong lúc chờ kết quả.
                }
            }
        };
        loginWorker.execute();
    }

    private void togglePassword() {
        int caret = txtPassword.getCaretPosition();
        boolean visible = txtPassword.getEchoChar() != 0;
        txtPassword.setEchoChar(visible ? (char) 0 : passwordEcho);
        updateEye(visible);
        txtPassword.requestFocusInWindow();
        txtPassword.setCaretPosition(caret);
    }

    private void updateEye(boolean visible) {
        btnEye.setIcon(new LoginIcon(visible ? LoginIcon.Kind.EYE_OFF : LoginIcon.Kind.EYE, 18, MUTED));
        String text = visible ? "Ẩn mật khẩu" : "Hiện mật khẩu";
        btnEye.setToolTipText(text);
        btnEye.getAccessibleContext().setAccessibleName(text);
    }

    private JPanel createTitleBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Color.WHITE);
        bar.setPreferredSize(new Dimension(0, 44));
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
        JLabel title = label("ChatMe", 13, true, INK);
        title.setIcon(new LoginIcon(LoginIcon.Kind.CHAT, 18, INK));
        title.setIconTextGap(9);
        title.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
        bar.add(title, BorderLayout.CENTER);
        JPanel actions = new JPanel(new GridLayout(1, 3));
        actions.setOpaque(false);
        actions.add(windowButton("Thu nhỏ", LoginIcon.Kind.MINIMIZE,
                () -> setExtendedState(getExtendedState() | ICONIFIED)));
        actions.add(windowButton("Phóng to / Khôi phục", LoginIcon.Kind.MAXIMIZE, this::toggleMaximized));
        actions.add(windowButton("Đóng", LoginIcon.Kind.CLOSE, this::closeWindow));
        bar.add(actions, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point offset;
            @Override public void mousePressed(MouseEvent e) { offset = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                if (offset != null && (getExtendedState() & MAXIMIZED_BOTH) == 0) {
                    setLocation(e.getXOnScreen() - offset.x, e.getYOnScreen() - offset.y);
                }
            }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) toggleMaximized();
            }
        };
        bar.addMouseListener(drag);
        bar.addMouseMotionListener(drag);
        title.addMouseListener(drag);
        title.addMouseMotionListener(drag);
        return bar;
    }

    private JButton windowButton(String text, LoginIcon.Kind icon, Runnable action) {
        JButton button = new JButton(new LoginIcon(icon, 18, MUTED));
        button.setPreferredSize(new Dimension(44, 43));
        button.setToolTipText(text);
        button.getAccessibleContext().setAccessibleName(text);
        button.setFocusable(false);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setContentAreaFilled(false);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void toggleMaximized() {
        setExtendedState((getExtendedState() & MAXIMIZED_BOTH) == 0 ? MAXIMIZED_BOTH : NORMAL);
    }

    private void closeWindow() {
        dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
    }

    @Override public void dispose() {
        closed = true;
        spinnerTimer.stop();
        mockDelay.stop();
        if (loginWorker != null) loginWorker.cancel(true);
        super.dispose();
    }

    private static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size));
        label.setForeground(color);
        return label;
    }

    private static JButton linkButton(String text) {
        JButton button = new JButton(text);
        button.setFont(AppFont.bold(12));
        button.setForeground(LINK);
        button.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 2));
        button.setContentAreaFilled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private static JLabel errorLabel() {
        JLabel label = label("Không được để trống.", 11, false, ERROR);
        sizeRow(label, 14);
        return label;
    }

    private static JPanel centered(JComponent component) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        panel.setOpaque(false);
        panel.add(component);
        return panel;
    }

    private static void sizeRow(JComponent component, int height) {
        Dimension size = new Dimension(FORM_WIDTH, height);
        component.setMinimumSize(size);
        component.setPreferredSize(size);
        component.setMaximumSize(size);
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    private static void addRow(JPanel panel, JComponent component, int height) {
        sizeRow(component, height);
        panel.add(component);
    }

    private static void gap(JPanel panel, int height) {
        panel.add(Box.createVerticalStrut(height));
    }

    private static final class AlertPanel extends RoundedPanel {
        AlertPanel() {
            super(new Color(0xFEF4F3), 16);
            setLayout(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        }
        void setLines(String[] lines) {
            removeAll();
            add(new JLabel(new LoginIcon(LoginIcon.Kind.WARNING, 18, LoginFrame.ERROR)), BorderLayout.WEST);
            JPanel text = new JPanel(new GridLayout(Math.max(1, lines.length), 1));
            text.setOpaque(false);
            for (String line : lines) text.add(label(line, 11, false, LoginFrame.ERROR));
            add(text, BorderLayout.CENTER);
            sizeRow(this, lines.length > 1 ? 62 : 44);
            getAccessibleContext().setAccessibleName(String.join(" ", lines));
        }
    }

    /** Giữ form theo kích thước thiết kế; khi cửa sổ thấp có cuộn dọc. */
    private static final class FormViewport extends JPanel implements Scrollable {
        FormViewport() { super(new GridBagLayout()); setBackground(Color.WHITE); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
            return Math.max(20, r.height - 40);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }
}
