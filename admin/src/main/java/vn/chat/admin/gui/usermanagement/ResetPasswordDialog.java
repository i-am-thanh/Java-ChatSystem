package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;

/**
 * Hộp thoại đặt lại / cập nhật mật khẩu người dùng (A01 - ADM-01.08).
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class ResetPasswordDialog extends JDialog {

    private final AdminUserBUS adminUserBUS;
    private final User targetUser;
    private final Runnable onSuccess;

    private JPasswordField txtNewPassword;
    private JPasswordField txtConfirmPassword;

    public ResetPasswordDialog(Window owner, AdminUserBUS bus, User user, Runnable onSuccess) {
        super(owner, ModalityType.APPLICATION_MODAL);
        this.adminUserBUS = bus;
        this.targetUser = user;
        this.onSuccess = onSuccess;

        setUndecorated(true);
        setResizable(false);
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (UnsupportedOperationException ignored) {
        }
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        initUI();
    }

    private void initUI() {
        AdminUi.RoundedPanel root = new AdminUi.RoundedPanel(16, AdminUi.CARD, AdminUi.BORDER);
        root.setLayout(new BorderLayout(0, 16));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));

        // Header
        JLabel title = new JLabel("Đặt lại mật khẩu",
                new LineIcon(LineIcon.Kind.LOCK, AdminUi.ACCENT, 22), SwingConstants.LEFT);
        title.setIconTextGap(14);
        title.setFont(AdminUi.bold(20));
        title.setForeground(AdminUi.TEXT);

        // User info summary card
        AdminUi.RoundedPanel userCard = new AdminUi.RoundedPanel(10, AdminUi.MESSAGE_BG, AdminUi.BORDER);
        userCard.setLayout(new BorderLayout(14, 0));
        userCard.setBorder(new EmptyBorder(12, 16, 12, 16));
        JPanel avatarWrap = new JPanel(new GridBagLayout());
        avatarWrap.setOpaque(false);
        avatarWrap.add(new AdminUi.Avatar(AdminUi.initials(targetUser.getFullName()), 32));
        JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 2));
        textPanel.setOpaque(false);
        JLabel lblName = new JLabel(targetUser.getFullName() != null ? targetUser.getFullName() : "");
        lblName.setFont(AdminUi.bold(14));
        lblName.setForeground(AdminUi.TEXT);
        JLabel lblUsername = new JLabel("@" + targetUser.getUsername());
        lblUsername.setFont(AdminUi.font(12));
        lblUsername.setForeground(AdminUi.MUTED);
        textPanel.add(lblName);
        textPanel.add(lblUsername);
        userCard.add(avatarWrap, BorderLayout.WEST);
        userCard.add(textPanel, BorderLayout.CENTER);

        // Form Fields
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;

        txtNewPassword = new JPasswordField();
        txtNewPassword.setPreferredSize(new Dimension(0, AdminUi.FIELD_HEIGHT));
        txtNewPassword.setFont(AdminUi.font(13.5f));
        txtConfirmPassword = new JPasswordField();
        txtConfirmPassword.setPreferredSize(new Dimension(0, AdminUi.FIELD_HEIGHT));
        txtConfirmPassword.setFont(AdminUi.font(13.5f));

        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 0);
        form.add(AdminUi.fieldLabel("Mật khẩu mới * (Tối thiểu 8 ký tự, gồm chữ hoa, thường, số, ký tự đặc biệt)"), c);
        c.gridy = 1;
        c.insets = new Insets(0, 0, 12, 0);
        form.add(txtNewPassword, c);

        c.gridy = 2;
        c.insets = new Insets(0, 0, 6, 0);
        form.add(AdminUi.fieldLabel("Xác nhận mật khẩu mới *"), c);
        c.gridy = 3;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(txtConfirmPassword, c);

        JPanel center = new JPanel(new BorderLayout(0, 14));
        center.setOpaque(false);
        center.add(userCard, BorderLayout.NORTH);
        center.add(form, BorderLayout.CENTER);

        // Buttons
        JButton btnCancel = AdminUi.secondaryButton("Hủy");
        btnCancel.setPreferredSize(new Dimension(140, 42));
        btnCancel.addActionListener(e -> dispose());

        JButton btnSubmit = AdminUi.primaryButton("Cập nhật mật khẩu");
        btnSubmit.setPreferredSize(new Dimension(170, 42));
        btnSubmit.addActionListener(e -> handleSubmit());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        buttons.setOpaque(false);
        buttons.add(btnCancel);
        buttons.add(btnSubmit);

        root.add(title, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);
        getRootPane().setDefaultButton(btnSubmit);
    }

    private void handleSubmit() {
        String newPass = new String(txtNewPassword.getPassword()).trim();
        String confirmPass = new String(txtConfirmPassword.getPassword()).trim();

        if (newPass.isEmpty()) {
            AdminUi.showError(this, "Vui lòng nhập mật khẩu mới");
            return;
        }
        if (!newPass.equals(confirmPass)) {
            AdminUi.showError(this, "Mật khẩu xác nhận không trùng khớp");
            return;
        }

        try {
            boolean reset = adminUserBUS.resetPassword(targetUser.getId(), newPass);
            if (reset) {
                AdminUi.showSuccess(this, "Đã cập nhật mật khẩu cho @" + targetUser.getUsername() + " thành công!");
                dispose();
                if (onSuccess != null) {
                    onSuccess.run();
                }
            } else {
                AdminUi.showError(this, "Không thể cập nhật mật khẩu.");
            }
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
        }
    }

    public void showDialog() {
        Window owner = getOwner();
        setSize(480, 370);
        setLocationRelativeTo(owner);
        JRootPane ownerRoot = owner instanceof RootPaneContainer ? ((RootPaneContainer) owner).getRootPane() : null;
        Component oldGlass = ownerRoot == null ? null : ownerRoot.getGlassPane();
        boolean oldVisible = oldGlass != null && oldGlass.isVisible();
        if (ownerRoot != null) {
            JComponent dim = new JComponent() {
                @Override
                protected void paintComponent(Graphics g) {
                    g.setColor(new Color(48, 37, 31, 70));
                    g.fillRect(0, 0, getWidth(), getHeight());
                }
            };
            dim.addMouseListener(new MouseAdapter() {});
            ownerRoot.setGlassPane(dim);
            dim.setVisible(true);
        }
        try {
            setVisible(true);
        } finally {
            if (ownerRoot != null && oldGlass != null) {
                ownerRoot.setGlassPane(oldGlass);
                oldGlass.setVisible(oldVisible);
                ownerRoot.repaint();
            }
        }
    }
}
