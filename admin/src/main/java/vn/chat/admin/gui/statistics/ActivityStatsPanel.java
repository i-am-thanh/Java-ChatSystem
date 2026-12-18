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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A08 - Thống kê hoạt động (ADM-08.01 đến ADM-08.06).
 * Dựng theo Figma A08: bộ lọc 3 hàng, bảng có cột "Ngày tạo" và thẻ giải thích chỉ số ở cột "Mở app".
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
        north.add(Box.createVerticalStrut(53));
        JPanel filter = buildFilterCard();
        filter.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filter);
        north.add(Box.createVerticalStrut(14));

        JPanel summary = new JPanel(new BorderLayout());
        summary.setOpaque(false);
        lblCount.setFont(AdminUi.bold(13));
        lblCount.setForeground(AdminUi.TEXT);
        lblRange.setFont(AdminUi.font(12));
        lblRange.setForeground(AdminUi.MUTED);
        summary.add(lblCount, BorderLayout.WEST);
        summary.add(lblRange, BorderLayout.EAST);
        summary.setAlignmentX(LEFT_ALIGNMENT);
        summary.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        north.add(summary);
        return north;
    }

    /**
     * Thẻ bộ lọc 3 hàng theo Figma A08:
     * (1) khoảng thời gian, từ ngày, đến ngày, Áp dụng; (2) tìm họ tên, sắp xếp, Đặt lại; (3) lọc số lần mở app.
     */
    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 16, 16));

        txtName = AdminUi.searchField("Tìm theo họ tên");
        txtName.addActionListener(e -> applyFilters());
        cboOperator = AdminUi.combo(CountOperator.values());
        txtCount = AdminUi.numberField("Số lần");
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
        // ADM-08.03: sắp xếp theo thời gian tạo hoặc họ tên
        cboSort = AdminUi.combo(new ActivitySort[]{ActivitySort.CREATED_NEWEST, ActivitySort.CREATED_OLDEST,
                ActivitySort.NAME_AZ, ActivitySort.NAME_ZA});
        cboSort.addActionListener(e -> applyFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.addActionListener(e -> applyFilters());
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.addActionListener(e -> resetFilters());

        // Độ rộng các ô đo từ Figma A08 (px trên khung 1024), co giãn theo tỉ lệ
        JPanel row1 = AdminUi.filterRow(new Component[]{range.getPresetCombo(), range.getFromField(), range.getToField(), btnApply},
                new int[]{200, 160, 160, 136}, new int[]{16, 16, 32},
                new String[]{"Khoảng thời gian", "Từ ngày", "Đến ngày", null});
        JPanel row2 = AdminUi.filterRow(new Component[]{txtName, cboSort, btnReset},
                new int[]{320, 232, 136}, new int[]{16, 16}, null);

        JPanel row3 = new JPanel(new GridBagLayout());
        row3.setOpaque(false);
        GridBagConstraints r = new GridBagConstraints();
        r.anchor = GridBagConstraints.WEST;
        r.fill = GridBagConstraints.HORIZONTAL;
        JLabel lblOpens = AdminUi.fieldLabel("Số lần mở app");
        lblOpens.setPreferredSize(new Dimension(104, AdminUi.FIELD_HEIGHT));
        r.insets = new Insets(0, 0, 0, 16);
        row3.add(lblOpens, r);
        cboOperator.setPreferredSize(new Dimension(176, AdminUi.FIELD_HEIGHT));
        row3.add(cboOperator, r);
        txtCount.setPreferredSize(new Dimension(128, AdminUi.FIELD_HEIGHT));
        r.insets = new Insets(0, 0, 0, 0);
        row3.add(txtCount, r);
        r.weightx = 1;
        row3.add(Box.createHorizontalGlue(), r);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 16, 0);
        card.add(row1, c);
        card.add(row2, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(row3, c);
        return card;
    }

    private JPanel buildTable() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        table = new JTable(tableModel);
        AdminUi.styleTable(table, 52);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.AvatarNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.DateTimeRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.PillNumberRenderer());
        table.getColumnModel().getColumn(4).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(5).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setHeaderRenderer(new AdminUi.InfoHeaderRenderer());
        AdminUi.setHeaderAlignment(table, 4, SwingConstants.CENTER);
        AdminUi.setHeaderAlignment(table, 5, SwingConstants.CENTER);
        // Độ rộng cột đo từ Figma A08: Họ tên ~200, Username ~150, Ngày tạo 120, Mở app 84, hai cột chat 96
        AdminUi.setColumnWidth(table, 0, 200, false);
        AdminUi.setColumnWidth(table, 1, 150, false);
        AdminUi.setColumnWidth(table, 2, 120, true);
        AdminUi.setColumnWidth(table, 3, 84, true);
        AdminUi.setColumnWidth(table, 4, 96, true);
        AdminUi.setColumnWidth(table, 5, 96, true);
        installMetricInfo();

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.CHART, "Không có hoạt động trong kỳ");
        card.add(scroll, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(12, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    /** Rê chuột lên tiêu đề cột "Mở app" (i) sẽ hiện thẻ "Chỉ số trong kỳ" giải thích ba chỉ số. */
    private void installMetricInfo() {
        JPopupMenu popup = new JPopupMenu();
        popup.setFocusable(false);
        popup.setBorder(new AdminUi.RoundedBorder(AdminUi.BORDER, 10, new Insets(1, 1, 1, 1)));
        popup.setBackground(AdminUi.CARD);
        JPanel box = new JPanel(new GridLayout(0, 1, 0, 6));
        box.setBackground(AdminUi.CARD);
        box.setBorder(new EmptyBorder(12, 14, 14, 18));
        JLabel title = AdminUi.sectionLabel("Chỉ số trong kỳ");
        title.setBorder(new EmptyBorder(0, 0, 4, 0));
        box.add(title);
        for (String line : new String[]{
                "Mở app: mỗi lần đăng nhập thành công.",
                "Người đã chat: số người bạn đã nhắn tin.",
                "Nhóm đã chat: số nhóm bạn đã gửi tin."}) {
            JLabel l = new JLabel(line);
            l.setFont(AdminUi.font(12.5f));
            l.setForeground(AdminUi.TEXT);
            box.add(l);
        }
        JLabel note = new JLabel("Chỉ tính tin gửi thành công; không đếm trùng.");
        note.setFont(AdminUi.font(12));
        note.setForeground(AdminUi.PLACEHOLDER);
        box.add(note);
        popup.add(box);

        JComponent header = table.getTableHeader();
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                boolean onInfo = table.getTableHeader().columnAtPoint(e.getPoint()) == 3;
                if (onInfo && !popup.isVisible()) {
                    Rectangle r = table.getTableHeader().getHeaderRect(3);
                    int width = popup.getPreferredSize().width;
                    popup.show(header, Math.max(0, r.x + r.width - width + 40), r.y + r.height + 4);
                } else if (!onInfo && popup.isVisible()) {
                    popup.setVisible(false);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                popup.setVisible(false);
            }
        };
        header.addMouseMotionListener(hover);
        header.addMouseListener(hover);
    }

    private void resetFilters() {
        range.reset();
        txtName.setText("");
        cboOperator.setSelectedItem(CountOperator.ALL);
        cboSort.setSelectedItem(ActivitySort.CREATED_NEWEST);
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
        LocalDate from, to;
        try { from = range.getFrom(); to = range.getTo(); }
        catch (IllegalArgumentException error) { AdminUi.showError(this, error.getMessage()); return; }
        String name = txtName.getText();
        Integer wanted = value;
        ActivitySort sort = (ActivitySort) cboSort.getSelectedItem();
        int request = ++requestSeq;
        lblCount.setText("Đang tải…"); scroll.setViewportView(AdminUi.loadingState());
        BackgroundLoad.run(() -> statisticsBUS.getActivityStats(from, to, name, op, wanted, sort), stats -> {
            if (request != requestSeq) return;
            showStats(stats, from, to);
        }, error -> {
            if (request != requestSeq) return;
            lblCount.setText("Không tải được thống kê hoạt động");
            scroll.setViewportView(AdminUi.loadErrorState(error, this::applyFilters));
        });
    }
    private int requestSeq;
    @Override public void removeNotify() { requestSeq++; super.removeNotify(); }
    private void showStats(List<ActivityStat> stats, LocalDate from, LocalDate to) {
        tableModel.setStats(stats);
        lblCount.setText(stats.size() + " người dùng");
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
        private final String[] columns = {"Họ tên", "Username", "Ngày tạo", "Mở app", "Người đã chat", "Nhóm đã chat"};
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
            if (columnIndex == 2) {
                return LocalDateTime.class;
            }
            return columnIndex >= 3 ? Integer.class : String.class;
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
                    return s.getUser().getCreatedAt();
                case 3:
                    return s.getAppOpens();
                case 4:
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
