package vn.chat.admin.gui.usermanagement;

import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.BackgroundLoad;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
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
 * Bộ lọc (tên / username, trạng thái, sắp xếp), bảng ID - Họ tên / Email - Username - Trạng thái - Ngày tạo
 * và menu "⋮" ở mỗi dòng mở các thao tác: xem chi tiết, lịch sử đăng nhập, sửa, đặt lại mật khẩu, khóa, xóa.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class UserManagementPanel extends JPanel {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int COL_ID = 0;
    private static final int COL_NAME = 1;
    private static final int COL_USERNAME = 2;
    private static final int COL_STATUS = 3;
    private static final int COL_CREATED = 4;
    private static final int COL_MENU = 5;

    private final AdminUserBUS adminUserBUS = new AdminUserBUS();

    // Bộ lọc
    private JComboBox<AdminUserBUS.SearchField> cboField;
    private JTextField txtSearch;
    private JComboBox<StatusFilterItem> cboStatus;
    private JComboBox<AdminUserBUS.SortOption> cboSort;
    private final JLabel lblCount = new JLabel();
    private final JLabel lblBreakdown = new JLabel();

    // Bảng dữ liệu
    private final UserTableModel tableModel = new UserTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;
    private CardLayout tableCardLayout;
    private JPanel tableCardContainer;

    /** Danh sách kết quả lọc hiện tại */
    private List<User> currentResults = new ArrayList<>();
    private int requestSeq;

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

        // Header: Tiêu đề + nút "Thêm người dùng"
        JPanel header = buildHeader();
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(36));

        // Thẻ bộ lọc
        JPanel filterCard = buildFilterCard();
        filterCard.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filterCard);
        north.add(Box.createVerticalStrut(12));

        // Dòng tổng hợp: "12 người dùng   10 đang hoạt động · 2 bị khóa"
        JPanel summary = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        summary.setOpaque(false);
        lblCount.setFont(AdminUi.bold(13));
        lblCount.setForeground(AdminUi.TEXT);
        lblCount.setBorder(new EmptyBorder(0, 0, 0, 48));
        lblBreakdown.setFont(AdminUi.font(12));
        lblBreakdown.setForeground(AdminUi.MUTED);
        summary.add(lblCount);
        summary.add(lblBreakdown);
        summary.setAlignmentX(LEFT_ALIGNMENT);
        summary.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));
        north.add(summary);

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

        JButton btnAdd = AdminUi.primaryButton("Thêm người dùng");
        btnAdd.setIcon(new LineIcon(LineIcon.Kind.USER_PLUS, AdminUi.ACCENT, 16));
        btnAdd.setIconTextGap(12);
        btnAdd.setBorder(new EmptyBorder(8, 12, 8, 12));
        btnAdd.setPreferredSize(new Dimension(186, 42));
        btnAdd.addActionListener(e -> openCreateDialog());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(btnAdd);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    /**
     * Bộ lọc theo Figma A01: chọn trường tìm (Tên / username), ô tìm kiếm, trạng thái;
     * dòng dưới là Sắp xếp, Đặt lại, Làm mới. Kết quả cập nhật ngay khi gõ hoặc đổi lựa chọn.
     */
    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 12, 16));

        cboField = AdminUi.combo(AdminUserBUS.SearchField.values());
        txtSearch = AdminUi.searchField("Nhập họ tên hoặc username");
        cboStatus = AdminUi.combo(new StatusFilterItem[]{
                new StatusFilterItem(null, "Mọi trạng thái"),
                new StatusFilterItem(AccountStatus.ACTIVE, "Đang hoạt động"),
                new StatusFilterItem(AccountStatus.LOCKED, "Bị khóa")
        });
        cboSort = AdminUi.combo(new AdminUserBUS.SortOption[]{
                AdminUserBUS.SortOption.CREATED_DESC, AdminUserBUS.SortOption.CREATED_ASC,
                AdminUserBUS.SortOption.NAME_ASC, AdminUserBUS.SortOption.NAME_DESC});

        cboField.addActionListener(e -> {
            AdminUserBUS.SearchField f = (AdminUserBUS.SearchField) cboField.getSelectedItem();
            txtSearch.putClientProperty("JTextField.placeholderText",
                    f == AdminUserBUS.SearchField.FULL_NAME ? "Nhập họ tên"
                            : f == AdminUserBUS.SearchField.USERNAME ? "Nhập username" : "Nhập họ tên hoặc username");
            txtSearch.repaint();
            applyFilters();
        });
        txtSearch.addActionListener(e -> applyFilters());
        txtSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyFilters();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyFilters();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyFilters();
            }
        });
        cboStatus.addActionListener(e -> applyFilters());
        cboSort.addActionListener(e -> applyFilters());

        // Độ rộng các ô đo từ Figma A01 (px trên khung 1024)
        JPanel row1 = AdminUi.filterRow(new Component[]{cboField, txtSearch, cboStatus},
                new int[]{145, 395, 153}, new int[]{12, 15}, null);

        JPanel row2 = new JPanel(new BorderLayout());
        row2.setOpaque(false);
        JPanel sortLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortLeft.setOpaque(false);
        JLabel lblSort = AdminUi.mutedLabel("Sắp xếp:");
        lblSort.setBorder(new EmptyBorder(0, 0, 0, 18));
        sortLeft.add(lblSort);
        cboSort.setPreferredSize(new Dimension(248, AdminUi.FIELD_HEIGHT));
        sortLeft.add(cboSort);

        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.setBorder(new EmptyBorder(8, 8, 8, 8));
        btnReset.setFont(AdminUi.bold(12.5f));
        btnReset.setPreferredSize(new Dimension(84, AdminUi.FIELD_HEIGHT));
        btnReset.addActionListener(e -> resetFilters());
        JButton btnRefresh = AdminUi.secondaryButton("Làm mới");
        btnRefresh.setIcon(new LineIcon(LineIcon.Kind.REFRESH, AdminUi.ACCENT, 14));
        btnRefresh.setIconTextGap(6);
        btnRefresh.setBorder(new EmptyBorder(8, 8, 8, 8));
        btnRefresh.setFont(AdminUi.bold(12.5f));
        btnRefresh.setPreferredSize(new Dimension(104, AdminUi.FIELD_HEIGHT));
        btnRefresh.addActionListener(e -> applyFilters());
        JPanel btnRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        btnRight.setOpaque(false);
        btnRight.add(btnReset);
        btnRight.add(Box.createHorizontalStrut(10));
        btnRight.add(btnRefresh);

        row2.add(sortLeft, BorderLayout.WEST);
        row2.add(btnRight, BorderLayout.EAST);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 8, 0);
        card.add(row1, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(row2, c);
        return card;
    }

    private JPanel buildTableCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        table = new JTable(tableModel);
        AdminUi.styleTable(table, 52);

        table.getColumnModel().getColumn(COL_ID).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.MUTED));
        table.getColumnModel().getColumn(COL_NAME).setCellRenderer(new NameEmailRenderer());
        table.getColumnModel().getColumn(COL_USERNAME).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(COL_STATUS).setCellRenderer(new UserStatusRenderer());
        table.getColumnModel().getColumn(COL_CREATED).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(COL_MENU).setCellRenderer(new MenuDotsRenderer());
        table.getColumnModel().getColumn(COL_CREATED).setHeaderRenderer(new CreatedHeaderRenderer());

        AdminUi.setColumnWidth(table, COL_ID, 46, true);
        AdminUi.setColumnWidth(table, COL_NAME, 182, false);
        AdminUi.setColumnWidth(table, COL_USERNAME, 150, false);
        AdminUi.setColumnWidth(table, COL_STATUS, 148, true);
        AdminUi.setColumnWidth(table, COL_CREATED, 140, true);
        AdminUi.setColumnWidth(table, COL_MENU, 56, true);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                int col = table.columnAtPoint(e.getPoint());
                if (row < 0 || row >= tableModel.getRowCount()) {
                    return;
                }
                table.setRowSelectionInterval(row, row);
                User selected = tableModel.getUser(row);
                if (col == COL_MENU || SwingUtilities.isRightMouseButton(e)) {
                    Rectangle cell = table.getCellRect(row, COL_MENU, true);
                    showActionMenu(table, cell.x + cell.width - 8, cell.y + cell.height / 2 + 10, selected);
                } else if (e.getClickCount() == 2) {
                    openDetailDialog(selected, 0);
                }
            }
        });
        table.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int col = table.columnAtPoint(e.getPoint());
                table.setCursor(Cursor.getPredefinedCursor(col == COL_MENU ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
        // Bấm tiêu đề "Ngày tạo" để đổi chiều sắp xếp theo thời gian tạo
        table.getTableHeader().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (table.getTableHeader().columnAtPoint(e.getPoint()) == COL_CREATED) {
                    cboSort.setSelectedItem(cboSort.getSelectedItem() == AdminUserBUS.SortOption.CREATED_DESC
                            ? AdminUserBUS.SortOption.CREATED_ASC : AdminUserBUS.SortOption.CREATED_DESC);
                }
            }
        });

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.USERS, "Không tìm thấy người dùng phù hợp");

        tableCardLayout = new CardLayout();
        tableCardContainer = new JPanel(tableCardLayout);
        tableCardContainer.setOpaque(false);
        tableCardContainer.add(scroll, "TABLE");
        tableCardContainer.add(emptyState, "EMPTY");
        tableCardContainer.add(AdminUi.loadingState(), "LOADING");

        card.add(tableCardContainer, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(12, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private void resetFilters() {
        cboField.setSelectedIndex(0);
        txtSearch.setText("");
        cboStatus.setSelectedIndex(0);
        cboSort.setSelectedIndex(0);
        applyFilters();
    }

    private void applyFilters() {
        if (cboSort == null || cboStatus == null || cboField == null) {
            return; // đang dựng giao diện
        }
        String query = txtSearch.getText().trim();
        StatusFilterItem statusItem = (StatusFilterItem) cboStatus.getSelectedItem();
        AccountStatus statusFilter = statusItem != null ? statusItem.status : null;
        AdminUserBUS.SortOption sort = (AdminUserBUS.SortOption) cboSort.getSelectedItem();
        AdminUserBUS.SearchField field = (AdminUserBUS.SearchField) cboField.getSelectedItem();

        int request = ++requestSeq;
        lblCount.setText("Đang tải…");
        tableCardLayout.show(tableCardContainer, "LOADING");
        BackgroundLoad.run(() -> adminUserBUS.searchUsers(query, field, statusFilter, sort), users -> {
            if (request != requestSeq) return;
            currentResults = users;
            showResults();
        }, error -> {
            if (request != requestSeq) return;
            lblCount.setText("Không tải được danh sách người dùng");
            tableCardContainer.add(AdminUi.loadErrorState(error, this::applyFilters), "ERROR");
            tableCardLayout.show(tableCardContainer, "ERROR");
        });
    }

    @Override public void removeNotify() { requestSeq++; super.removeNotify(); }

    private void showResults() {
        tableModel.setUsers(currentResults);
        long activeCount = currentResults.stream().filter(u -> u.getStatus() == AccountStatus.ACTIVE).count();
        long lockedCount = currentResults.stream().filter(u -> u.getStatus() == AccountStatus.LOCKED).count();
        lblCount.setText(currentResults.size() + " người dùng");
        lblBreakdown.setText(activeCount + " đang hoạt động · " + lockedCount + " bị khóa");
        table.getTableHeader().repaint();

        if (currentResults.isEmpty()) {
            tableCardLayout.show(tableCardContainer, "EMPTY");
        } else {
            tableCardLayout.show(tableCardContainer, "TABLE");
        }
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
        private final String[] columns = {"ID", "Họ tên / Email", "Username", "Trạng thái", "Ngày tạo", ""};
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
                case COL_ID -> u.getId() == null ? "" : String.format("%02d", u.getId());
                case COL_NAME -> u;
                case COL_USERNAME -> u.getUsername() != null ? u.getUsername() : "";
                case COL_STATUS -> u.getStatus();
                case COL_CREATED -> u.getCreatedAt() != null ? u.getCreatedAt().format(DATE_FORMATTER) : "-";
                default -> "";
            };
        }
    }

    /** Ô "Họ tên / Email": họ tên in đậm, email nhỏ màu nhạt bên dưới. */
    private static class NameEmailRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel lblName = new JLabel();
        private final JLabel lblEmail = new JLabel();

        NameEmailRenderer() {
            JPanel stack = new JPanel(new GridLayout(2, 1, 0, 2));
            stack.setOpaque(false);
            lblName.setFont(AdminUi.bold(13));
            lblName.setForeground(AdminUi.TEXT);
            lblEmail.setFont(AdminUi.font(11.5f));
            lblEmail.setForeground(AdminUi.MUTED);
            stack.add(lblName);
            stack.add(lblEmail);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            c.insets = new Insets(0, 16, 0, 8);
            panel.add(stack, c);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            if (value instanceof User u) {
                lblName.setText(u.getFullName() != null ? u.getFullName() : "");
                lblEmail.setText(u.getEmail() != null ? u.getEmail() : "");
            }
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    /** Ô trạng thái: huy hiệu Đang hoạt động / Bị khóa, căn trái như Figma. */
    private static class UserStatusRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel badgeActive = AdminUi.badge("Đang hoạt động", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
        private final JLabel badgeLocked = AdminUi.badge("Bị khóa", AdminUi.DANGER_BG, AdminUi.DANGER_TEXT);
        private final GridBagConstraints gc = new GridBagConstraints();

        UserStatusRenderer() {
            panel.setOpaque(true);
            badgeActive.setBorder(new EmptyBorder(5, 12, 5, 12));
            badgeLocked.setBorder(new EmptyBorder(5, 12, 5, 12));
            gc.anchor = GridBagConstraints.WEST;
            gc.weightx = 1;
            gc.insets = new Insets(0, 10, 0, 4);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            panel.removeAll();
            panel.add(value == AccountStatus.ACTIVE ? badgeActive : badgeLocked, gc);
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    /** Ô "⋮" mở menu thao tác của từng người dùng. */
    private static class MenuDotsRenderer implements TableCellRenderer {
        private final JLabel label = new JLabel(new LineIcon(LineIcon.Kind.MORE, AdminUi.MUTED, 16), SwingConstants.CENTER);

        MenuDotsRenderer() {
            label.setOpaque(true);
            label.setToolTipText("Thao tác");
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            label.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return label;
        }
    }

    /** Tiêu đề "Ngày tạo" kèm mũi tên chiều sắp xếp ở bên phải (chỉ hiện khi đang sắp theo thời gian tạo). */
    private class CreatedHeaderRenderer extends AdminUi.HeaderRenderer {
        private final Icon down = new LineIcon(LineIcon.Kind.ARROW_DOWN, AdminUi.ACCENT, 13);
        private final Icon up = new LineIcon(LineIcon.Kind.ARROW_UP, AdminUi.ACCENT, 13);

        CreatedHeaderRenderer() {
            super(SwingConstants.LEFT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
            Object sort = cboSort == null ? null : cboSort.getSelectedItem();
            l.setIcon(sort == AdminUserBUS.SortOption.CREATED_DESC ? down
                    : sort == AdminUserBUS.SortOption.CREATED_ASC ? up : null);
            l.setHorizontalTextPosition(SwingConstants.LEADING);
            l.setIconTextGap(Math.max(8, t.getColumnModel().getColumn(column).getWidth() - 110));
            return l;
        }
    }
}
