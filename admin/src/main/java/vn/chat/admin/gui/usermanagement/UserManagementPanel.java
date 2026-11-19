package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A01 - Quản lý người dùng (ADM-01.01 đến ADM-01.11), dựng chuẩn theo Figma ChatMe Quản trị.
 * Gồm bộ lọc đa năng, tab phân loại trạng thái, bảng danh sách người dùng chuyên nghiệp và các hộp thoại tác vụ.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class UserManagementPanel extends JPanel {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final AdminUserBUS adminUserBUS = new AdminUserBUS();

    // Bộ lọc
    private JTextField txtSearch;
    private JComboBox<StatusFilterItem> cboStatus;
    private JComboBox<AdminUserBUS.SortOption> cboSort;
    private AdminUi.TabBar tabs;

    // Bảng dữ liệu
    private final UserTableModel tableModel = new UserTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;
    private CardLayout tableCardLayout;
    private JPanel tableCardContainer;

    /** Danh sách kết quả lọc hiện tại */
    private List<User> currentResults = new ArrayList<>();

    private static class StatusFilterItem {
        final AccountStatus status;
        final String label;

        StatusFilterItem(AccountStatus status, String label) {
            this.status = status;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public UserManagementPanel() {
        setLayout(new BorderLayout());
        setBackground(AdminUi.BG);
        initUI();
        applyFilters();
    }

    private void initUI() {
        JPanel page = AdminUi.page();

        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));

        // Header: Tiêu đề + Nút "+ Thêm người dùng" + Nút "Làm mới"
        JPanel header = buildHeader();
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(20));

        // Filter Card
        JPanel filterCard = buildFilterCard();
        filterCard.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filterCard);
        north.add(Box.createVerticalStrut(16));

        // Tabs phân loại
        String[] tabTitles = {"Tất cả (0)", "Đang hoạt động (0)", "Bị khóa (0)"};
        tabs = new AdminUi.TabBar(tabTitles, idx -> onTabChanged(idx));
        tabs.setAlignmentX(LEFT_ALIGNMENT);
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        north.add(tabs);

        page.add(north, BorderLayout.NORTH);
        page.add(buildTableCard(), BorderLayout.CENTER);
        add(page, BorderLayout.CENTER);
    }

    private JPanel buildHeader() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);

        JLabel lbl = new JLabel("Quản lý người dùng");
        lbl.setFont(AdminUi.bold(26));
        lbl.setForeground(AdminUi.TEXT);
        bar.add(lbl, BorderLayout.WEST);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        rightActions.setOpaque(false);

        JButton btnAdd = AdminUi.primaryButton("+ Thêm người dùng");
        btnAdd.setPreferredSize(new Dimension(170, 42));
        btnAdd.addActionListener(e -> openCreateDialog());

        JButton btnLock = AdminUi.secondaryButton("Khóa / Mở khóa");
        btnLock.setPreferredSize(new Dimension(150, 42));
        btnLock.addActionListener(e -> handleLockSelectedUser());

        JButton btnRefresh = AdminUi.secondaryButton("Làm mới");
        btnRefresh.setIcon(new LineIcon(LineIcon.Kind.REFRESH, AdminUi.ACCENT, 16));
        btnRefresh.setIconTextGap(10);
        btnRefresh.setPreferredSize(new Dimension(130, 42));
        btnRefresh.addActionListener(e -> applyFilters());

        rightActions.add(btnAdd);
        rightActions.add(btnLock);
        rightActions.add(btnRefresh);
        bar.add(rightActions, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        txtSearch = AdminUi.textField("Tìm theo họ tên, username, email...");
        txtSearch.addActionListener(e -> applyFilters());

        cboStatus = AdminUi.combo(new StatusFilterItem[]{
                new StatusFilterItem(null, "Tất cả trạng thái"),
                new StatusFilterItem(AccountStatus.ACTIVE, "Đang hoạt động"),
                new StatusFilterItem(AccountStatus.LOCKED, "Bị khóa")
        });
        cboStatus.setPreferredSize(new Dimension(160, AdminUi.FIELD_HEIGHT));

        cboSort = AdminUi.combo(AdminUserBUS.SortOption.values());
        cboSort.setPreferredSize(new Dimension(220, AdminUi.FIELD_HEIGHT));

        // Hàng 0: Nhãn
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 12);
        c.gridx = 0;
        c.weightx = 1.0;
        card.add(AdminUi.fieldLabel("Tìm kiếm người dùng"), c);

        c.gridx = 1;
        c.weightx = 0;
        card.add(AdminUi.fieldLabel("Trạng thái"), c);

        c.gridx = 2;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(AdminUi.fieldLabel("Sắp xếp"), c);

        // Hàng 1: Ô nhập
        c.gridy = 1;
        c.insets = new Insets(0, 0, 0, 12);
        c.gridx = 0;
        c.weightx = 1.0;
        card.add(txtSearch, c);

        c.gridx = 1;
        c.weightx = 0;
        card.add(cboStatus, c);

        c.gridx = 2;
        c.insets = new Insets(0, 0, 0, 0);
        card.add(cboSort, c);

        // Hàng 2: Nút thao tác
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        btnRow.setOpaque(false);

        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.setPreferredSize(new Dimension(108, AdminUi.FIELD_HEIGHT + 2));
        btnReset.addActionListener(e -> resetFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.setPreferredSize(new Dimension(136, AdminUi.FIELD_HEIGHT + 2));
        btnApply.addActionListener(e -> applyFilters());

        btnRow.add(btnReset);
        btnRow.add(btnApply);

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 3;
        c.weightx = 1.0;
        c.insets = new Insets(14, 0, 0, 0);
        card.add(btnRow, c);

        return card;
    }

    private JPanel buildTableCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        table = new JTable(tableModel);
        AdminUi.styleTable(table, 48);

        table.getColumnModel().getColumn(0).setCellRenderer(new UserInfoCellRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(4).setCellRenderer(new AdminUi.DateTimeRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(new UserStatusRenderer());
        table.getColumnModel().getColumn(6).setCellRenderer(new AdminUi.ButtonRenderer("Thao tác"));

        AdminUi.setColumnWidth(table, 0, 210, false);
        AdminUi.setColumnWidth(table, 1, 180, false);
        AdminUi.setColumnWidth(table, 2, 140, false);
        AdminUi.setColumnWidth(table, 3, 140, false);
        AdminUi.setColumnWidth(table, 4, 130, false);
        AdminUi.setColumnWidth(table, 5, 120, true);
        AdminUi.setColumnWidth(table, 6, 96, true);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                int col = table.columnAtPoint(e.getPoint());
                if (row < 0 || row >= tableModel.getRowCount()) {
                    return;
                }
                User selected = tableModel.getUser(row);
                if (col == 6) {
                    showActionMenu(e.getComponent(), e.getX(), e.getY(), selected);
                } else if (e.getClickCount() == 2) {
                    openDetailDialog(selected, 0);
                }
            }
        });

        table.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int col = table.columnAtPoint(e.getPoint());
                table.setCursor(Cursor.getPredefinedCursor(col == 6 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.USERS, "Không tìm thấy người dùng phù hợp");

        tableCardLayout = new CardLayout();
        tableCardContainer = new JPanel(tableCardLayout);
        tableCardContainer.setOpaque(false);
        tableCardContainer.add(scroll, "TABLE");
        tableCardContainer.add(emptyState, "EMPTY");

        card.add(tableCardContainer, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(14, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private void handleLockSelectedUser() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0 || selectedRow >= tableModel.getRowCount()) {
            AdminUi.showError(this, "Vui lòng chọn một người dùng trên bảng để khóa hoặc mở khóa.");
            return;
        }
        User user = tableModel.getUser(selectedRow);
        if (user.getId() == 1L) {
            AdminUi.showError(this, "Không thể khóa tài khoản Quản trị viên tối cao!");
            return;
        }
        boolean isLocked = user.getStatus() == AccountStatus.LOCKED;
        String action = isLocked ? "mở khóa" : "khóa";
        if (AdminUi.showConfirm(this, "Bạn có chắc chắn muốn " + action + " tài khoản @" + user.getUsername() + "?")) {
            boolean ok = adminUserBUS.lockOrUnlockUser(user.getId(), !isLocked);
            if (ok) {
                applyFilters();
                AdminUi.showSuccess(this, "Đã " + action + " tài khoản @" + user.getUsername() + " thành công!");
            } else {
                AdminUi.showError(this, "Không thể " + action + " tài khoản.");
            }
        }
    }

    private void resetFilters() {
        txtSearch.setText("");
        cboStatus.setSelectedIndex(0);
        cboSort.setSelectedIndex(0);
        applyFilters();
    }

    private void applyFilters() {
        String query = txtSearch.getText().trim();
        StatusFilterItem statusItem = (StatusFilterItem) cboStatus.getSelectedItem();
        AccountStatus statusFilter = statusItem != null ? statusItem.status : null;
        AdminUserBUS.SortOption sort = (AdminUserBUS.SortOption) cboSort.getSelectedItem();

        // Cập nhật tab số lượng
        List<User> allUsers = adminUserBUS.getAllUsers();
        long activeCount = allUsers.stream().filter(u -> u.getStatus() == AccountStatus.ACTIVE).count();
        long lockedCount = allUsers.stream().filter(u -> u.getStatus() == AccountStatus.LOCKED).count();
        tabs.setLabel(0, "Tất cả (" + allUsers.size() + ")");
        tabs.setLabel(1, "Đang hoạt động (" + activeCount + ")");
        tabs.setLabel(2, "Bị khóa (" + lockedCount + ")");

        currentResults = adminUserBUS.searchUsers(query, statusFilter, sort);
        tableModel.setUsers(currentResults);

        if (currentResults.isEmpty()) {
            tableCardLayout.show(tableCardContainer, "EMPTY");
        } else {
            tableCardLayout.show(tableCardContainer, "TABLE");
        }
    }

    private void onTabChanged(int tabIndex) {
        if (tabIndex == 0) {
            cboStatus.setSelectedIndex(0);
        } else if (tabIndex == 1) {
            cboStatus.setSelectedIndex(1);
        } else if (tabIndex == 2) {
            cboStatus.setSelectedIndex(2);
        }
        applyFilters();
    }

    private void showActionMenu(Component invoker, int x, int y, User user) {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(AdminUi.CARD);
        menu.setBorder(BorderFactory.createLineBorder(AdminUi.BORDER, 1));

        JMenuItem miDetail = new JMenuItem("Xem chi tiết & bạn bè");
        miDetail.setFont(AdminUi.font(13));
        miDetail.addActionListener(e -> openDetailDialog(user, 0));

        JMenuItem miHistory = new JMenuItem("Xem lịch sử đăng nhập");
        miHistory.setFont(AdminUi.font(13));
        miHistory.addActionListener(e -> openDetailDialog(user, 2));

        JMenuItem miEdit = new JMenuItem("Cập nhật thông tin");
        miEdit.setFont(AdminUi.font(13));
        miEdit.addActionListener(e -> openEditDialog(user));

        JMenuItem miResetPass = new JMenuItem("Đặt lại mật khẩu");
        miResetPass.setFont(AdminUi.font(13));
        miResetPass.addActionListener(e -> openResetPassDialog(user));

        boolean isLocked = user.getStatus() == AccountStatus.LOCKED;
        JMenuItem miLock = new JMenuItem(isLocked ? "Mở khóa tài khoản" : "Khóa tài khoản");
        miLock.setFont(AdminUi.font(13));
        miLock.setEnabled(user.getId() != 1L);
        miLock.addActionListener(e -> {
            String act = isLocked ? "mở khóa" : "khóa";
            if (AdminUi.showConfirm(this, "Bạn có chắc muốn " + act + " tài khoản @" + user.getUsername() + "?")) {
                adminUserBUS.lockOrUnlockUser(user.getId(), !isLocked);
                applyFilters();
            }
        });

        JMenuItem miDelete = new JMenuItem("Xóa tài khoản");
        miDelete.setFont(AdminUi.font(13));
        miDelete.setForeground(AdminUi.DANGER_TEXT);
        miDelete.setEnabled(user.getId() != 1L);
        miDelete.addActionListener(e -> {
            if (AdminUi.showConfirm(this, "Xóa vĩnh viễn tài khoản @" + user.getUsername() + "? Thao tác này không thể hoàn tác!")) {
                adminUserBUS.deleteUser(user.getId());
                applyFilters();
            }
        });

        menu.add(miDetail);
        menu.add(miHistory);
        menu.addSeparator();
        menu.add(miEdit);
        menu.add(miResetPass);
        menu.add(miLock);
        menu.addSeparator();
        menu.add(miDelete);

        menu.show(invoker, x, y);
    }

    private void openCreateDialog() {
        Window win = SwingUtilities.getWindowAncestor(this);
        CreateUserDialog dialog = new CreateUserDialog(win, adminUserBUS, this::applyFilters);
        dialog.showDialog();
    }

    private void openEditDialog(User user) {
        Window win = SwingUtilities.getWindowAncestor(this);
        EditUserDialog dialog = new EditUserDialog(win, adminUserBUS, user, this::applyFilters);
        dialog.showDialog();
    }

    private void openResetPassDialog(User user) {
        Window win = SwingUtilities.getWindowAncestor(this);
        ResetPasswordDialog dialog = new ResetPasswordDialog(win, adminUserBUS, user, this::applyFilters);
        dialog.showDialog();
    }

    private void openDetailDialog(User user, int tabIndex) {
        Window win = SwingUtilities.getWindowAncestor(this);
        UserDetailDialog dialog = new UserDetailDialog(win, adminUserBUS, user, tabIndex, this::applyFilters);
        dialog.showDialog();
    }

    // ===================== Table Model & Custom Renderers =====================

    private static class UserTableModel extends AbstractTableModel {
        private final String[] columns = {"Người dùng", "Email", "Địa chỉ", "Ngày sinh / Giới tính", "Ngày tạo", "Trạng thái", "Thao tác"};
        private List<User> users = new ArrayList<>();

        public void setUsers(List<User> list) {
            this.users = new ArrayList<>(list);
            fireTableDataChanged();
        }

        public User getUser(int row) {
            return users.get(row);
        }

        @Override
        public int getRowCount() {
            return users.size();
        }

        @Override
        public int getColumnCount() {
            return columns.length;
        }

        @Override
        public String getColumnName(int column) {
            return columns[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            User u = users.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> u;
                case 1 -> u.getEmail() != null ? u.getEmail() : "-";
                case 2 -> u.getAddress() != null && !u.getAddress().isBlank() ? u.getAddress() : "-";
                case 3 -> formatDobAndGender(u);
                case 4 -> u.getCreatedAt();
                case 5 -> u.getStatus();
                case 6 -> "Thao tác";
                default -> "";
            };
        }

        private String formatDobAndGender(User u) {
            String dob = u.getDateOfBirth() != null ? u.getDateOfBirth().format(DATE_FORMATTER) : "-";
            String gen = u.getGender() == Gender.MALE ? "Nam" : (u.getGender() == Gender.FEMALE ? "Nữ" : "Khác");
            return dob + " • " + gen;
        }
    }

    /** Ô người dùng hiển thị Avatar tròn + Họ tên đậm + @username nhạt bên dưới */
    private static class UserInfoCellRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new BorderLayout(10, 0));
        private final AdminUi.Avatar avatar = new AdminUi.Avatar("", 34);
        private final JLabel lblName = new JLabel();
        private final JLabel lblUsername = new JLabel();

        UserInfoCellRenderer() {
            panel.setBorder(new EmptyBorder(4, 8, 4, 8));
            panel.setOpaque(true);

            JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 2));
            textPanel.setOpaque(false);
            lblName.setFont(AdminUi.bold(13));
            lblName.setForeground(AdminUi.TEXT);
            lblUsername.setFont(AdminUi.font(11.5f));
            lblUsername.setForeground(AdminUi.MUTED);
            textPanel.add(lblName);
            textPanel.add(lblUsername);

            panel.add(avatar, BorderLayout.WEST);
            panel.add(textPanel, BorderLayout.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            if (value instanceof User u) {
                String fullName = u.getFullName() != null ? u.getFullName() : "";
                avatar.setText(AdminUi.initials(fullName));
                lblName.setText(fullName);
                lblUsername.setText("@" + u.getUsername());
            }
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    /** Ô trạng thái hiển thị huy hiệu Đang hoạt động / Bị khóa */
    private static class UserStatusRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        private final JLabel badgeActive = AdminUi.badge("Đang hoạt động", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
        private final JLabel badgeLocked = AdminUi.badge("Bị khóa", AdminUi.DANGER_BG, AdminUi.DANGER_TEXT);

        UserStatusRenderer() {
            panel.setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            panel.removeAll();
            boolean active = value == AccountStatus.ACTIVE;
            panel.add(active ? badgeActive : badgeLocked);
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }
}
