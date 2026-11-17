package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;
import vn.chat.admin.bus.StatisticsBUS.ActivitySort;
import vn.chat.admin.bus.StatisticsBUS.ActivityStat;
import vn.chat.admin.bus.StatisticsBUS.CountOperator;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A08 - Thống kê hoạt động (ADM-08.01 đến ADM-08.06).
 * Chưa có bản Figma riêng: dựng theo cùng hệ thiết kế với A05 và A07.
 * Phân công: [TV3]
 */
public class ActivityStatsPanel extends JPanel {

    private final StatisticsBUS statisticsBUS = new StatisticsBUS();
    private final AdminUi.RangeFilter range = new AdminUi.RangeFilter();

    private JTextField txtName;
    private JComboBox<CountOperator> cboOperator;
    private JTextField txtCount;
    private JComboBox<ActivitySort> cboSort;
    private final JLabel lblCount = new JLabel();
    private final JLabel lblRange = new JLabel();

    private final ActivityTableModel tableModel = new ActivityTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;

    public ActivityStatsPanel() {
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
        JPanel header = AdminUi.header("Thống kê hoạt động", this::applyFilters);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(30));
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

        txtName = AdminUi.searchField("Tìm theo họ tên");
        txtName.addActionListener(e -> applyFilters());
        cboOperator = AdminUi.combo(CountOperator.values());
        cboOperator.setPreferredSize(new Dimension(128, AdminUi.FIELD_HEIGHT));
        txtCount = AdminUi.numberField("Số lần");
        txtCount.setPreferredSize(new Dimension(108, AdminUi.FIELD_HEIGHT));
        txtCount.addActionListener(e -> applyFilters());
        AdminUi.setFieldEnabled(txtCount, false);
        cboOperator.addActionListener(e -> {
            boolean on = cboOperator.getSelectedItem() != CountOperator.ALL;
            AdminUi.setFieldEnabled(txtCount, on);
            if (on) {
                txtCount.requestFocusInWindow();
            } else {
                txtCount.setText("");
            }
        });
        cboSort = AdminUi.combo(ActivitySort.values());
        cboSort.setPreferredSize(new Dimension(270, AdminUi.FIELD_HEIGHT));
        cboSort.addActionListener(e -> applyFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.addActionListener(e -> applyFilters());
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.addActionListener(e -> resetFilters());

        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        // Hàng 1: khoảng thời gian
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 16);
        c.gridx = 0;
        card.add(AdminUi.fieldLabel("Khoảng thời gian"), c);
        c.gridx = 1;
        card.add(AdminUi.fieldLabel("Từ ngày"), c);
        c.gridx = 2;
        card.add(AdminUi.fieldLabel("Đến ngày"), c);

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

        // Hàng 2: họ tên + lọc số lần mở app
        JPanel row2 = new JPanel(new GridBagLayout());
        row2.setOpaque(false);
        GridBagConstraints r = new GridBagConstraints();
        r.fill = GridBagConstraints.HORIZONTAL;
        r.anchor = GridBagConstraints.WEST;
        r.gridy = 0;
        r.insets = new Insets(0, 0, 6, 16);
        r.gridx = 0;
        row2.add(AdminUi.fieldLabel("Họ tên"), r);
        r.gridx = 1;
        r.gridwidth = 2;
        row2.add(AdminUi.fieldLabel("Số lần mở app"), r);
        r.gridwidth = 1;
        r.gridy = 1;
        r.gridx = 0;
        r.weightx = 1;
        r.insets = new Insets(0, 0, 0, 16);
        row2.add(txtName, r);
        r.gridx = 1;
        r.weightx = 0;
        row2.add(cboOperator, r);
        r.gridx = 2;
        r.insets = new Insets(0, 0, 0, 0);
        row2.add(txtCount, r);

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 4;
        c.weightx = 1;
        c.insets = new Insets(14, 0, 0, 0);
        card.add(row2, c);

        // Hàng 3: sắp xếp + Đặt lại
        JPanel sortRow = new JPanel(new BorderLayout());
        sortRow.setOpaque(false);
        JPanel sortLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortLeft.setOpaque(false);
        JLabel lblSort = AdminUi.mutedLabel("Sắp xếp:");
        lblSort.setBorder(new EmptyBorder(0, 0, 0, 18));
        sortLeft.add(lblSort);
        sortLeft.add(cboSort);
        sortRow.add(sortLeft, BorderLayout.WEST);
        sortRow.add(btnReset, BorderLayout.EAST);
        c.gridy = 3;
        card.add(sortRow, c);
        return card;
    }

    private JPanel buildTable() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        table = new JTable(tableModel);
        AdminUi.styleTable(table, 52);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.AvatarNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.PillNumberRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(4).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        for (int col = 2; col <= 4; col++) {
            AdminUi.setHeaderAlignment(table, col, SwingConstants.CENTER);
        }
        AdminUi.setColumnWidth(table, 0, 234, false);
        AdminUi.setColumnWidth(table, 1, 160, false);
        AdminUi.setColumnWidth(table, 2, 118, true);
        AdminUi.setColumnWidth(table, 3, 132, true);
        AdminUi.setColumnWidth(table, 4, 128, true);
        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.CHART, "Không có hoạt động trong kỳ");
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
        cboOperator.setSelectedItem(CountOperator.ALL);
        cboSort.setSelectedItem(ActivitySort.OPENS_DESC);
        applyFilters();
    }

    private void applyFilters() {
        CountOperator op = (CountOperator) cboOperator.getSelectedItem();
        Integer value = null;
        if (op != CountOperator.ALL) {
            String text = txtCount.getText().trim();
            if (text.isEmpty()) {
                AdminUi.showError(this, "Nhập số lần mở app để lọc theo \"" + op + "\".");
                txtCount.requestFocusInWindow();
                return;
            }
            value = Integer.parseInt(text);
        }
        LocalDate from;
        LocalDate to;
        List<ActivityStat> stats;
        try {
            from = range.getFrom();
            to = range.getTo();
            stats = statisticsBUS.getActivityStats(from, to, txtName.getText(), op, value,
                    (ActivitySort) cboSort.getSelectedItem());
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
            return;
        }
        tableModel.setStats(stats);
        lblCount.setText(stats.size() + " người dùng có hoạt động");
        lblRange.setText(AdminUi.RangeFilter.describe(from, to));
        if (stats.isEmpty()) {
            scroll.setViewportView(emptyState);
        } else if (scroll.getViewport().getView() != table) {
            scroll.setViewportView(table);
        }
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.revalidate();
        scroll.repaint();
    }

    private static final class ActivityTableModel extends AbstractTableModel {
        private final String[] columns = {"Họ tên", "Username", "Mở app", "Người đã chat", "Nhóm đã chat"};
        private List<ActivityStat> stats = new ArrayList<>();

        void setStats(List<ActivityStat> stats) {
            this.stats = new ArrayList<>(stats);
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return stats.size();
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
            return columnIndex >= 2 ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            ActivityStat s = stats.get(row);
            switch (column) {
                case 0:
                    return s.getUser().getFullName();
                case 1:
                    return s.getUser().getUsername();
                case 2:
                    return s.getAppOpens();
                case 3:
                    return s.getChattedPeople();
                default:
                    return s.getChattedGroups();
            }
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }
}
