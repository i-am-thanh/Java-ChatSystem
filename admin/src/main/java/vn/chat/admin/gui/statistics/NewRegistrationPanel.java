package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;
import vn.chat.admin.bus.StatisticsBUS.UserSort;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A05 - Đăng ký mới (ADM-05.01 đến ADM-05.04), dựng theo Figma ChatMe Quản trị.
 * Phân công: [TV3]
 */
public class NewRegistrationPanel extends JPanel {

    private final StatisticsBUS statisticsBUS = new StatisticsBUS();

    private final AdminUi.RangeFilter range = new AdminUi.RangeFilter();
    private JTextField txtName;
    private JComboBox<UserSort> cboSort;
    private final JLabel lblCount = new JLabel();
    private final JLabel lblRange = new JLabel();

    private final UserTableModel tableModel = new UserTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;
    /** Số thứ tự lần lọc gần nhất; kết quả trả về muộn của lần cũ bị bỏ qua. */
    private int requestSeq;

    public NewRegistrationPanel() {
        setLayout(new BorderLayout());
        JPanel page = AdminUi.page();
        page.add(buildNorth(), BorderLayout.NORTH);
        page.add(buildTable(), BorderLayout.CENTER);
        add(page, BorderLayout.CENTER);
        applyFilters();
    }

    private JPanel buildNorth() {
        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        JPanel header = AdminUi.header("Đăng ký mới", this::applyFilters);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(53)); // khoảng cách tiêu đề - thẻ lọc như Figma
        JPanel filter = buildFilterCard();
        filter.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filter);
        north.add(Box.createVerticalStrut(22));

        JPanel summary = new JPanel(new BorderLayout());
        summary.setOpaque(false);
        lblCount.setFont(AdminUi.bold(13));
        lblCount.setForeground(AdminUi.TEXT);
        lblRange.setFont(AdminUi.font(12));
        lblRange.setForeground(AdminUi.MUTED);
        lblRange.setBorder(new EmptyBorder(0, 0, 0, 4));
        summary.add(lblCount, BorderLayout.WEST);
        summary.add(lblRange, BorderLayout.EAST);
        summary.setAlignmentX(LEFT_ALIGNMENT);
        summary.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        north.add(summary);
        return north;
    }

    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        txtName = AdminUi.searchField("Tìm theo tên hoặc email");
        txtName.addActionListener(e -> applyFilters());
        cboSort = AdminUi.combo(UserSort.values());
        cboSort.addActionListener(e -> applyFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.addActionListener(e -> applyFilters());
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.addActionListener(e -> resetFilters());

        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        // Hàng 1: nhãn
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 16);
        c.gridx = 0;
        card.add(AdminUi.fieldLabel("Khoảng thời gian"), c);
        c.gridx = 1;
        card.add(AdminUi.fieldLabel("Từ ngày"), c);
        c.gridx = 2;
        card.add(AdminUi.fieldLabel("Đến ngày"), c);

        // Hàng 2: ô nhập + Áp dụng
        c.gridy = 1;
        c.insets = new Insets(0, 0, 0, 16);
        c.gridx = 0;
        c.weightx = 0.34;
        card.add(range.getPresetCombo(), c);
        c.gridx = 1;
        c.weightx = 0.27;
        card.add(range.getFromField(), c);
        c.gridx = 2;
        c.weightx = 0.27;
        card.add(range.getToField(), c);
        c.gridx = 3;
        c.weightx = 0.12;
        c.insets = new Insets(0, 0, 0, 0);
        card.add(btnApply, c);

        // Hàng 3: tìm tên + sắp xếp + Đặt lại
        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        GridBagConstraints r = new GridBagConstraints();
        r.fill = GridBagConstraints.HORIZONTAL;
        r.insets = new Insets(0, 0, 0, 16);
        r.gridx = 0;
        r.weightx = 0.6;
        row.add(txtName, r);
        r.gridx = 1;
        r.weightx = 0.4;
        row.add(cboSort, r);
        r.gridx = 2;
        r.weightx = 0;
        r.insets = new Insets(0, 0, 0, 0);
        btnReset.setPreferredSize(new Dimension(136, AdminUi.FIELD_HEIGHT + 2));
        row.add(btnReset, r);

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 4;
        c.weightx = 1;
        c.insets = new Insets(14, 0, 0, 0);
        card.add(row, c);
        return card;
    }

    private JPanel buildTable() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        table = new JTable(tableModel);
        AdminUi.styleTable(table, 52);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.AvatarNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.DateTimeRenderer());
        AdminUi.setColumnWidth(table, 0, 234, false);
        AdminUi.setColumnWidth(table, 1, 152, false);
        AdminUi.setColumnWidth(table, 2, 218, false);
        AdminUi.setColumnWidth(table, 3, 128, true);
        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.USER_PLUS, "Không có đăng ký trong kỳ");
        card.add(scroll, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(10, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private void resetFilters() {
        range.reset();
        txtName.setText("");
        cboSort.setSelectedItem(UserSort.CREATED_NEWEST);
        applyFilters();
    }

    /**
     * Đọc bộ lọc trên EDT, gọi server ngoài EDT; chỉ áp dụng kết quả của lần lọc mới nhất
     * (người dùng có thể bấm Áp dụng liên tục trong lúc lần trước chưa trả về).
     */
    private void applyFilters() {
        LocalDate from;
        LocalDate to;
        try {
            from = range.getFrom();
            to = range.getTo();
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
            return;
        }
        String name = txtName.getText();
        UserSort sort = (UserSort) cboSort.getSelectedItem();
        int request = ++requestSeq;
        lblCount.setText("Đang tải...");
        lblRange.setText(AdminUi.RangeFilter.describe(from, to));
        BackgroundLoad.run(() -> statisticsBUS.getNewRegistrations(from, to, name, sort),
                users -> {
                    if (request == requestSeq) {
                        showUsers(users, from, to);
                    }
                },
                error -> {
                    if (request == requestSeq) {
                        lblCount.setText("Không tải được dữ liệu");
                        AdminUi.showError(this, BackgroundLoad.message(error));
                    }
                });
    }

    private void showUsers(List<User> users, LocalDate from, LocalDate to) {
        tableModel.setUsers(users);
        lblCount.setText(users.size() + " người dùng");
        lblRange.setText(AdminUi.RangeFilter.describe(from, to));
        if (users.isEmpty()) {
            scroll.setViewportView(emptyState);
        } else if (scroll.getViewport().getView() != table) {
            scroll.setViewportView(table);
        }
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.revalidate();
        scroll.repaint();
    }

    private static final class UserTableModel extends AbstractTableModel {
        private final String[] columns = {"Họ tên", "Username", "Email", "Ngày đăng ký"};
        private List<User> users = new ArrayList<>();

        void setUsers(List<User> users) {
            this.users = new ArrayList<>(users);
            fireTableDataChanged();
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
        public Class<?> getColumnClass(int columnIndex) {
            return columnIndex == 3 ? LocalDateTime.class : String.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            User u = users.get(row);
            switch (column) {
                case 0:
                    return u.getFullName();
                case 1:
                    return u.getUsername();
                case 2:
                    return u.getEmail();
                default:
                    return u.getCreatedAt();
            }
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }
}
