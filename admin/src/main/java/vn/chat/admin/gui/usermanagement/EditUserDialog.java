package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.time.LocalDate;

/**
 * Hộp thoại cập nhật thông tin người dùng (A01 - ADM-01.05).
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class EditUserDialog extends JDialog {

    private final AdminUserBUS adminUserBUS;
    private final User targetUser;
    private final Runnable onSuccess;

    private JTextField txtUsername;
    private JTextField txtFullName;
    private JTextField txtEmail;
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

    public EditUserDialog(Window owner, AdminUserBUS bus, User user, Runnable onSuccess) {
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
        JLabel title = new JLabel("Cập nhật thông tin người dùng",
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

        txtUsername = AdminUi.textField("");
        txtUsername.setText(targetUser.getUsername());
        txtUsername.setEditable(false);
        txtUsername.setBackground(AdminUi.DISABLED_BG);
        txtUsername.setForeground(AdminUi.MUTED);

        txtFullName = AdminUi.textField("Họ và tên");
        txtFullName.setText(targetUser.getFullName() != null ? targetUser.getFullName() : "");

        txtEmail = AdminUi.textField("Địa chỉ email");
        txtEmail.setText(targetUser.getEmail() != null ? targetUser.getEmail() : "");

        txtAddress = AdminUi.textField("Địa chỉ");
        txtAddress.setText(targetUser.getAddress() != null ? targetUser.getAddress() : "");

        dateDob = new AdminUi.DateField();
        dateDob.setDate(targetUser.getDateOfBirth());

        GenderItem male = new GenderItem(Gender.MALE, "Nam");
        GenderItem female = new GenderItem(Gender.FEMALE, "Nữ");
        GenderItem other = new GenderItem(Gender.OTHER, "Khác");
        cboGender = AdminUi.combo(new GenderItem[]{male, female, other});
        if (targetUser.getGender() == Gender.FEMALE) {
            cboGender.setSelectedItem(female);
        } else if (targetUser.getGender() == Gender.OTHER) {
            cboGender.setSelectedItem(other);
        } else {
            cboGender.setSelectedItem(male);
        }

        int row = 0;
        // Username (Readonly)
        c.gridy = row++;
        c.gridx = 0;
        c.gridwidth = 2;
        form.add(AdminUi.fieldLabel("Tên đăng nhập (không thể thay đổi)"), c);
        c.gridy = row++;
        form.add(txtUsername, c);

        // Họ tên & Email
        c.gridy = row++;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 6, 8);
        form.add(AdminUi.fieldLabel("Họ và tên *"), c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 6, 0);
        form.add(AdminUi.fieldLabel("Email *"), c);

        c.gridy = row++;
        c.gridx = 0;
        c.insets = new Insets(0, 0, 6, 8);
        form.add(txtFullName, c);
        c.gridx = 1;
        c.insets = new Insets(0, 8, 6, 0);
        form.add(txtEmail, c);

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

        JButton btnSubmit = AdminUi.primaryButton("Lưu thay đổi");
        btnSubmit.setPreferredSize(new Dimension(160, 42));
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
        String fullName = txtFullName.getText().trim();
        String email = txtEmail.getText().trim();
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

        targetUser.setFullName(fullName);
        targetUser.setEmail(email);
        targetUser.setAddress(address.isEmpty() ? null : address);
        targetUser.setDateOfBirth(dob);
        targetUser.setGender(gender);

        try {
            boolean updated = adminUserBUS.updateUser(targetUser);
            if (updated) {
                AdminUi.showSuccess(this, "Đã cập nhật thông tin @" + targetUser.getUsername() + " thành công!");
                dispose();
                if (onSuccess != null) {
                    onSuccess.run();
                }
            } else {
                AdminUi.showError(this, "Không thể cập nhật thông tin người dùng.");
            }
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
        }
    }

    public void showDialog() {
        Window owner = getOwner();
        setSize(520, 450);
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
