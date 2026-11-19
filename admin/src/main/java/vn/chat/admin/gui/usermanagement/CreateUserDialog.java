package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.time.LocalDate;

/**
 * Hộp thoại thêm người dùng mới (A01 - ADM-01.04).
 * Thiết kế chuẩn theo Figma ChatMe Quản trị.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class CreateUserDialog extends JDialog {

    private final AdminUserBUS adminUserBUS;
    private final Runnable onSuccess;

    private JTextField txtUsername;
    private JTextField txtFullName;
    private JTextField txtEmail;
    private JPasswordField txtPassword;
    private JTextField txtAddress;
    private AdminUi.DateField dateDob;
    private JComboBox<GenderItem> cboGender;

    private static class GenderItem {
        final Gender gender;
        final String label;

        GenderItem(Gender gender, String label) {
            this.gender = gender;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public CreateUserDialog(Window owner, AdminUserBUS bus, Runnable onSuccess) {
        super(owner, ModalityType.APPLICATION_MODAL);
        this.adminUserBUS = bus;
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
        JLabel title = new JLabel("Thêm người dùng mới",
                new LineIcon(LineIcon.Kind.USERS, AdminUi.ACCENT, 22), SwingConstants.LEFT);
        title.setIconTextGap(14);
        title.setFont(AdminUi.bold(20));
        title.setForeground(AdminUi.TEXT);

        // Form Fields
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        c.insets = new Insets(0, 0, 6, 0);

        txtUsername = AdminUi.textField("VD: nguyenvana");
        txtFullName = AdminUi.textField("VD: Nguyễn Văn A");
        txtEmail = AdminUi.textField("VD: vana@example.com");
        txtPassword = new JPasswordField();
        txtPassword.setPreferredSize(new Dimension(0, AdminUi.FIELD_HEIGHT));
        txtPassword.setFont(AdminUi.font(13.5f));
        txtPassword.setForeground(AdminUi.TEXT);
        txtPassword.setCaretColor(AdminUi.TEXT);
        txtAddress = AdminUi.textField("VD: Hà Nội, TP.HCM...");
        dateDob = new AdminUi.DateField();
        cboGender = AdminUi.combo(new GenderItem[]{
                new GenderItem(Gender.MALE, "Nam"),
                new GenderItem(Gender.FEMALE, "Nữ"),
                new GenderItem(Gender.OTHER, "Khác")
        });

        int row = 0;
        // Username
        c.gridy = row++;
        c.gridx = 0;
        c.gridwidth = 2;
        form.add(AdminUi.fieldLabel("Tên đăng nhập * (3-30 ký tự)"), c);
        c.gridy = row++;
        form.add(txtUsername, c);

        // Họ tên
        c.gridy = row++;
        form.add(AdminUi.fieldLabel("Họ và tên *"), c);
        c.gridy = row++;
        form.add(txtFullName, c);

        // Email & Mật khẩu
        c.gridy = row++;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 6, 8);
        form.add(AdminUi.fieldLabel("Email *"), c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 6, 0);
        form.add(AdminUi.fieldLabel("Mật khẩu * (Tối thiểu 8 ký tự)"), c);

        c.gridy = row++;
        c.gridx = 0;
        c.insets = new Insets(0, 0, 6, 8);
        form.add(txtEmail, c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 6, 0);
        form.add(txtPassword, c);

        // Địa chỉ
        c.gridy = row++;
        c.gridx = 0;
        c.gridwidth = 2;
        c.insets = new Insets(0, 0, 6, 0);
        form.add(AdminUi.fieldLabel("Địa chỉ"), c);
        c.gridy = row++;
        form.add(txtAddress, c);

        // Ngày sinh & Giới tính
        c.gridy = row++;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 6, 8);
        form.add(AdminUi.fieldLabel("Ngày sinh (dd/mm/yyyy)"), c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 6, 0);
        form.add(AdminUi.fieldLabel("Giới tính"), c);

        c.gridy = row++;
        c.gridx = 0;
        c.insets = new Insets(0, 0, 0, 8);
        form.add(dateDob, c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 0, 0);
        form.add(cboGender, c);

        // Buttons
        JButton btnCancel = AdminUi.secondaryButton("Hủy");
        btnCancel.setPreferredSize(new Dimension(140, 42));
        btnCancel.addActionListener(e -> dispose());

        JButton btnSubmit = AdminUi.primaryButton("Thêm người dùng");
        btnSubmit.setPreferredSize(new Dimension(170, 42));
        btnSubmit.addActionListener(e -> handleSubmit());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        buttons.setOpaque(false);
        buttons.add(btnCancel);
        buttons.add(btnSubmit);

        root.add(title, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);
        getRootPane().setDefaultButton(btnSubmit);
    }

    private void handleSubmit() {
        String username = txtUsername.getText().trim();
        String fullName = txtFullName.getText().trim();
        String email = txtEmail.getText().trim();
        String password = new String(txtPassword.getPassword()).trim();
        String address = txtAddress.getText().trim();
        LocalDate dob;
        try {
            dob = dateDob.getDate();
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
            return;
        }
        GenderItem genderItem = (GenderItem) cboGender.getSelectedItem();
        Gender gender = genderItem != null ? genderItem.gender : Gender.MALE;

        User user = new User();
        user.setUsername(username);
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPassword(password.isEmpty() ? "Pass@123" : password);
        user.setAddress(address.isEmpty() ? null : address);
        user.setDateOfBirth(dob);
        user.setGender(gender);
        user.setStatus(AccountStatus.ACTIVE);

        try {
            boolean created = adminUserBUS.createUser(user);
            if (created) {
                AdminUi.showSuccess(this, "Đã thêm người dùng @" + username + " thành công!");
                dispose();
                if (onSuccess != null) {
                    onSuccess.run();
                }
            } else {
                AdminUi.showError(this, "Không thể thêm người dùng. Vui lòng kiểm tra lại thông tin.");
            }
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
        }
    }

    public void showDialog() {
        Window owner = getOwner();
        setSize(520, 500);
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
