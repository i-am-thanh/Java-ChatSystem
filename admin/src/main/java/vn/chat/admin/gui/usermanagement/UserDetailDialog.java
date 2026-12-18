package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Hộp thoại chi tiết người dùng (A01 - ADM-01.10, ADM-01.11).
 * Tích hợp xem thông tin cá nhân, danh sách bạn bè và lịch sử đăng nhập theo dạng tab.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class UserDetailDialog extends JDialog {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final AdminUserBUS adminUserBUS;
    private User targetUser;
    private final Runnable onDataChanged;

    private JLabel lblName;
    private JLabel lblUsername;
    private JLabel lblEmail;
    private JPanel badgeWrap;
    private JLabel badgeActive;
    private JLabel badgeLocked;

    private AdminUi.TabBar tabBar;
    private JPanel tabContainer;
    private CardLayout cardLayout;

    private JButton btnLockToggle;

    public UserDetailDialog(Window owner, AdminUserBUS bus, User user, int initialTabIndex, Runnable onDataChanged) {
        super(owner, ModalityType.APPLICATION_MODAL);
        this.adminUserBUS = bus;
        this.targetUser = user;
        this.onDataChanged = onDataChanged;

        setUndecorated(true);
        setResizable(false);
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (UnsupportedOperationException ignored) {
        }
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        initUI(initialTabIndex);
    }

    private void initUI(int initialTabIndex) {
        AdminUi.RoundedPanel root = new AdminUi.RoundedPanel(16, AdminUi.CARD, AdminUi.BORDER);
        root.setLayout(new BorderLayout(0, 16));
        root.setBorder(new EmptyBorder(22, 26, 22, 26));

        // 1. Header Profile Card
        JPanel headerCard = buildHeaderCard();

        // 2. Tab Bar & Content Cards
        List<User> friends = adminUserBUS.getUserFriends(targetUser.getId());
        List<LoginHistory> histories = adminUserBUS.getUserLoginHistories(targetUser.getId());

        String[] tabTitles = {
                "Thông tin cá nhân",
                "Danh sách bạn bè (" + friends.size() + ")",
                "Lịch sử đăng nhập (" + histories.size() + ")"
        };

        cardLayout = new CardLayout();
        tabContainer = new JPanel(cardLayout);
        tabContainer.setOpaque(false);

        tabContainer.add(buildInfoTab(), "INFO");
        tabContainer.add(buildFriendsTab(friends), "FRIENDS");
        tabContainer.add(buildHistoryTab(histories), "HISTORY");

        tabBar = new AdminUi.TabBar(tabTitles, idx -> {
            if (idx == 0) cardLayout.show(tabContainer, "INFO");
            else if (idx == 1) cardLayout.show(tabContainer, "FRIENDS");
            else if (idx == 2) cardLayout.show(tabContainer, "HISTORY");
        });
        tabBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        JPanel centerPanel = new JPanel(new BorderLayout(0, 12));
        centerPanel.setOpaque(false);
        centerPanel.add(tabBar, BorderLayout.NORTH);
        centerPanel.add(tabContainer, BorderLayout.CENTER);

        // 3. Footer Action Buttons
        JPanel footer = buildFooter();

        root.add(headerCard, BorderLayout.NORTH);
        root.add(centerPanel, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);

        if (initialTabIndex > 0 && initialTabIndex < tabTitles.length) {
            tabBar.setSelectedIndex(initialTabIndex);
            cardLayout.show(tabContainer, initialTabIndex == 1 ? "FRIENDS" : "HISTORY");
        }
    }

    private JPanel buildHeaderCard() {
        AdminUi.RoundedPanel card = new AdminUi.RoundedPanel(12, AdminUi.BG, AdminUi.BORDER);
        card.setLayout(new BorderLayout(16, 0));
        card.setBorder(new EmptyBorder(14, 18, 14, 18));

        // Avatar
        JPanel avatarWrap = new JPanel(new GridBagLayout());
        avatarWrap.setOpaque(false);
        avatarWrap.add(new AdminUi.Avatar(AdminUi.initials(targetUser.getFullName()), 48));

        // Info text
        JPanel text = new JPanel(new GridLayout(2, 1, 0, 4));
        text.setOpaque(false);

        lblName = new JLabel(targetUser.getFullName() != null ? targetUser.getFullName() : "");
        lblName.setFont(AdminUi.bold(17));
        lblName.setForeground(AdminUi.TEXT);

        JPanel subRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        subRow.setOpaque(false);

        lblUsername = new JLabel("@" + targetUser.getUsername());
        lblUsername.setFont(AdminUi.font(13));
        lblUsername.setForeground(AdminUi.MUTED);

        lblEmail = new JLabel("•  " + (targetUser.getEmail() != null ? targetUser.getEmail() : ""));
        lblEmail.setFont(AdminUi.font(13));
        lblEmail.setForeground(AdminUi.MUTED);

        subRow.add(lblUsername);
        subRow.add(lblEmail);
        text.add(lblName);
        text.add(subRow);

        // Status Badge on right
        badgeWrap = new JPanel(new GridBagLayout());
        badgeWrap.setOpaque(false);
        badgeActive = AdminUi.badge("Đang hoạt động", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
        badgeLocked = AdminUi.badge("Bị khóa", AdminUi.DANGER_BG, AdminUi.DANGER_TEXT);
        badgeWrap.add(badgeActive);
        badgeWrap.add(badgeLocked);
        updateBadge();

        card.add(avatarWrap, BorderLayout.WEST);
        card.add(text, BorderLayout.CENTER);
        card.add(badgeWrap, BorderLayout.EAST);
        return card;
    }

    private void updateBadge() {
        boolean active = targetUser.getStatus() == AccountStatus.ACTIVE;
        badgeActive.setVisible(active);
        badgeLocked.setVisible(!active);
        if (btnLockToggle != null) {
            btnLockToggle.setText(active ? "Khóa tài khoản" : "Mở khóa");
            btnLockToggle.setEnabled(targetUser.getId() != 1L);
        }
    }

    private JPanel buildInfoTab() {
        AdminUi.RoundedPanel panel = new AdminUi.RoundedPanel(10, AdminUi.CARD, AdminUi.BORDER);
        panel.setLayout(new GridBagLayout());
        panel.setBorder(new EmptyBorder(16, 20, 16, 20));

        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.weightx = 1.0;
        c.insets = new Insets(0, 0, 10, 16);

        addInfoRow(panel, c, 0, "Mã người dùng:", String.valueOf(targetUser.getId()),
                "Tên đăng nhập:", "@" + targetUser.getUsername());
        addInfoRow(panel, c, 1, "Họ và tên:", targetUser.getFullName(),
                "Địa chỉ email:", targetUser.getEmail());
        addInfoRow(panel, c, 2, "Địa chỉ:", targetUser.getAddress() != null && !targetUser.getAddress().isBlank() ? targetUser.getAddress() : "Chưa cập nhật",
                "Giới tính:", formatGender(targetUser.getGender()));
        addInfoRow(panel, c, 3, "Ngày sinh:", targetUser.getDateOfBirth() != null ? targetUser.getDateOfBirth().format(AdminUi.DATE) : "Chưa cập nhật",
                "Trạng thái:", targetUser.getStatus() == AccountStatus.ACTIVE ? "Đang hoạt động" : "Đã bị khóa");
        addInfoRow(panel, c, 4, "Ngày tạo tài khoản:", targetUser.getCreatedAt() != null ? targetUser.getCreatedAt().format(AdminUi.DATE_TIME) : "Không rõ",
                "Cập nhật gần nhất:", targetUser.getUpdatedAt() != null ? targetUser.getUpdatedAt().format(AdminUi.DATE_TIME) : "Không rõ");

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(panel, BorderLayout.NORTH);
        return wrap;
    }

    private void addInfoRow(JPanel p, GridBagConstraints c, int row, String lbl1, String val1, String lbl2, String val2) {
        c.gridy = row * 2;
        c.gridx = 0;
        p.add(AdminUi.fieldLabel(lbl1), c);
        c.gridx = 1;
        p.add(AdminUi.fieldLabel(lbl2), c);

        c.gridy = row * 2 + 1;
        c.gridx = 0;
        JLabel v1 = new JLabel(val1 != null ? val1 : "-");
        v1.setFont(AdminUi.font(13.5f));
        v1.setForeground(AdminUi.TEXT);
        p.add(v1, c);

        c.gridx = 1;
        JLabel v2 = new JLabel(val2 != null ? val2 : "-");
        v2.setFont(AdminUi.font(13.5f));
        v2.setForeground(AdminUi.TEXT);
        p.add(v2, c);
    }

    private String formatGender(Gender gender) {
        if (gender == null) return "Chưa cập nhật";
        return switch (gender) {
            case MALE -> "Nam";
            case FEMALE -> "Nữ";
            case OTHER -> "Khác";
        };
    }

    private JPanel buildFriendsTab(List<User> friends) {
        AdminUi.RoundedPanel panel = new AdminUi.RoundedPanel(10, AdminUi.CARD, AdminUi.BORDER);
        panel.setLayout(new BorderLayout());

        if (friends.isEmpty()) {
            panel.add(AdminUi.emptyState(LineIcon.Kind.USERS, "Người dùng này chưa có bạn bè"), BorderLayout.CENTER);
            return panel;
        }

        String[] cols = {"Họ tên", "Tên đăng nhập", "Email", "Trạng thái"};
        AbstractTableModel model = new AbstractTableModel() {
            @Override
            public int getRowCount() {
                return friends.size();
            }

            @Override
            public int getColumnCount() {
                return cols.length;
            }

            @Override
            public String getColumnName(int column) {
                return cols[column];
            }

            @Override
            public Object getValueAt(int rowIndex, int columnIndex) {
                User f = friends.get(rowIndex);
                return switch (columnIndex) {
                    case 0 -> f.getFullName();
                    case 1 -> "@" + f.getUsername();
                    case 2 -> f.getEmail();
                    case 3 -> f.isOnline() ? "Online" : "Offline";
                    default -> "";
                };
            }
        };

        JTable table = new JTable(model);
        AdminUi.styleTable(table, 42);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.AvatarNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.MUTED));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setCellRenderer(new TableCellRenderer() {
            private final JPanel pnl = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
            private final JLabel badgeOn = AdminUi.badge("Online", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
            private final JLabel badgeOff = AdminUi.badge("Offline", AdminUi.DISABLED_BG, AdminUi.MUTED);

            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
                pnl.removeAll();
                pnl.add("Online".equals(value) ? badgeOn : badgeOff);
                pnl.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
                return pnl;
            }
        });

        JScrollPane scroll = AdminUi.tableScroll(table);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildHistoryTab(List<LoginHistory> histories) {
        AdminUi.RoundedPanel panel = new AdminUi.RoundedPanel(10, AdminUi.CARD, AdminUi.BORDER);
        panel.setLayout(new BorderLayout());

        if (histories.isEmpty()) {
            panel.add(AdminUi.emptyState(LineIcon.Kind.CALENDAR, "Chưa ghi nhận lịch sử đăng nhập"), BorderLayout.CENTER);
            return panel;
        }

        String[] cols = {"Thời gian", "Địa chỉ IP", "Thiết bị / Nền tảng"};
        AbstractTableModel model = new AbstractTableModel() {
            @Override
            public int getRowCount() {
                return histories.size();
            }

            @Override
            public int getColumnCount() {
                return cols.length;
            }

            @Override
            public String getColumnName(int column) {
                return cols[column];
            }

            @Override
            public Object getValueAt(int rowIndex, int columnIndex) {
                LoginHistory h = histories.get(rowIndex);
                return switch (columnIndex) {
                    case 0 -> h.getLoginTime() != null ? h.getLoginTime().format(DATE_TIME_FORMATTER) : "-";
                    case 1 -> h.getIpAddress() != null ? h.getIpAddress() : "127.0.0.1";
                    case 2 -> h.getDeviceInfo() != null ? h.getDeviceInfo() : "Desktop Application";
                    default -> "";
                };
            }
        };

        JTable table = new JTable(model);
        AdminUi.styleTable(table, 42);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.MUTED));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));

        JScrollPane scroll = AdminUi.tableScroll(table);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);

        JPanel leftActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftActions.setOpaque(false);

        JButton btnEdit = AdminUi.secondaryButton("Sửa thông tin");
        btnEdit.setPreferredSize(new Dimension(130, 40));
        btnEdit.addActionListener(e -> {
            EditUserDialog editDialog = new EditUserDialog(this, adminUserBUS, targetUser, () -> {
                adminUserBUS.getUserById(targetUser.getId()).ifPresent(u -> {
                    targetUser = u;
                    lblName.setText(targetUser.getFullName());
                    lblEmail.setText("•  " + targetUser.getEmail());
                });
                if (onDataChanged != null) onDataChanged.run();
            });
            editDialog.showDialog();
        });

        boolean isLocked = targetUser.getStatus() == AccountStatus.LOCKED;
        btnLockToggle = AdminUi.secondaryButton(isLocked ? "Mở khóa" : "Khóa tài khoản");
        btnLockToggle.setPreferredSize(new Dimension(140, 40));
        btnLockToggle.setEnabled(targetUser.getId() != 1L);
        btnLockToggle.addActionListener(e -> {
            boolean currentLocked = targetUser.getStatus() == AccountStatus.LOCKED;
            String action = currentLocked ? "mở khóa" : "khóa";
            if (AdminUi.showConfirm(this, "Bạn có chắc chắn muốn " + action + " tài khoản @" + targetUser.getUsername() + "?")) {
                boolean ok = adminUserBUS.lockOrUnlockUser(targetUser.getId(), !currentLocked);
                if (ok) {
                    targetUser.setStatus(!currentLocked ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                    updateBadge();
                    AdminUi.showSuccess(this, "Đã " + action + " tài khoản thành công!");
                    if (onDataChanged != null) onDataChanged.run();
                } else {
                    AdminUi.showError(this, "Không thể " + action + " tài khoản này.");
                }
            }
        });

        JButton btnResetPass = AdminUi.secondaryButton("Đổi mật khẩu");
        btnResetPass.setPreferredSize(new Dimension(130, 40));
        btnResetPass.addActionListener(e -> {
            ResetPasswordDialog resetDialog = new ResetPasswordDialog(this, adminUserBUS, targetUser, () -> {
                if (onDataChanged != null) onDataChanged.run();
            });
            resetDialog.showDialog();
        });

        leftActions.add(btnEdit);
        leftActions.add(btnLockToggle);
        leftActions.add(btnResetPass);

        JButton btnClose = AdminUi.primaryButton("Đóng");
        btnClose.setPreferredSize(new Dimension(110, 40));
        btnClose.addActionListener(e -> dispose());

        footer.add(leftActions, BorderLayout.WEST);
        footer.add(btnClose, BorderLayout.EAST);
        return footer;
    }

    public void showDialog() {
        Window owner = getOwner();
        setSize(780, 560);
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
