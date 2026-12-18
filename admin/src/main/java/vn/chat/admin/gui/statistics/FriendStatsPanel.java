package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;
import vn.chat.admin.bus.StatisticsBUS.CountOperator;
import vn.chat.admin.bus.StatisticsBUS.FriendStat;
import vn.chat.admin.bus.StatisticsBUS.UserSort;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A07 - Thống kê bạn bè (ADM-07.01 đến ADM-07.04), dựng theo Figma ChatMe Quản trị.
 * Cột "Bạn bè" là số bạn trực tiếp; cột "Bạn của bạn" là số người khác nhau trong phạm vi 2 bước,
 * gồm cả bạn trực tiếp, không tính trùng.
 * Phân công: [TV3]
 */
public class FriendStatsPanel extends JPanel {

    private static final String FOF_TOOLTIP = "<html><b>Bạn của bạn</b><br>"
            + "Gồm bạn trực tiếp và bạn của bạn trong 2 bước.<br>"
            + "<font color='#76665D'>Mỗi người tính một lần, không tính chính mình.</font></html>";

    private final StatisticsBUS statisticsBUS = new StatisticsBUS();

    private JTextField txtName;
    private JComboBox<CountOperator> cboOperator;
    private JTextField txtCount;
    private JComboBox<UserSort> cboSort;
    private final JLabel lblCount = new JLabel();

    private final FriendTableModel tableModel = new FriendTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;

    public FriendStatsPanel() {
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
        JPanel header = AdminUi.header("Thống kê bạn bè", this::applyFilters);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(53)); // khoảng cách tiêu đề - thẻ lọc như Figma
        JPanel filter = buildFilterCard();
        filter.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filter);
        north.add(Box.createVerticalStrut(22));
        lblCount.setFont(AdminUi.bold(13));
        lblCount.setForeground(AdminUi.TEXT);
        lblCount.setAlignmentX(LEFT_ALIGNMENT);
        north.add(lblCount);
        return north;
    }

    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        txtName = AdminUi.searchField("Tìm theo họ tên");
        txtName.addActionListener(e -> applyFilters());
        cboOperator = AdminUi.combo(CountOperator.values());
        cboOperator.setPreferredSize(new Dimension(128, AdminUi.FIELD_HEIGHT));
        txtCount = AdminUi.numberField("Số bạn");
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
        cboSort = AdminUi.combo(new UserSort[]{UserSort.CREATED_NEWEST, UserSort.CREATED_OLDEST,
                UserSort.NAME_AZ, UserSort.NAME_ZA});
        cboSort.setPreferredSize(new Dimension(270, AdminUi.FIELD_HEIGHT));
        cboSort.addActionListener(e -> applyFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.addActionListener(e -> applyFilters());
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.addActionListener(e -> resetFilters());

        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 16);
        c.gridx = 0;
        card.add(AdminUi.fieldLabel("Họ tên"), c);
        c.gridx = 1;
        c.gridwidth = 2;
        card.add(AdminUi.fieldLabel("Số bạn trực tiếp"), c);
        c.gridwidth = 1;

        c.gridy = 1;
        c.gridx = 0;
        c.weightx = 1;
        card.add(txtName, c);
        c.gridx = 1;
        c.weightx = 0;
        card.add(cboOperator, c);
        c.gridx = 2;
        card.add(txtCount, c);
        c.gridx = 3;
        c.insets = new Insets(0, 0, 0, 0);
        card.add(btnApply, c);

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

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 4;
        c.weightx = 1;
        c.insets = new Insets(14, 0, 0, 0);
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
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.DateTimeRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(4).setCellRenderer(new AdminUi.PillNumberRenderer());
        AdminUi.setHeaderAlignment(table, 3, SwingConstants.CENTER);
        table.getColumnModel().getColumn(4).setHeaderRenderer(new AdminUi.InfoHeaderRenderer());
        AdminUi.setColumnWidth(table, 0, 234, false);
        AdminUi.setColumnWidth(table, 1, 160, false);
        AdminUi.setColumnWidth(table, 2, 128, true);
        AdminUi.setColumnWidth(table, 3, 92, true);
        AdminUi.setColumnWidth(table, 4, 150, true);

        // Tooltip giải thích cột "Bạn của bạn" khi rê chuột lên tiêu đề cột
        table.getTableHeader().addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int col = table.getTableHeader().columnAtPoint(e.getPoint());
                table.getTableHeader().setToolTipText(col == 4 ? FOF_TOOLTIP : null);
            }
        });

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.USERS, "Chưa có người dùng");
        card.add(scroll, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(10, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private void resetFilters() {
        txtName.setText("");
        cboOperator.setSelectedItem(CountOperator.ALL);
        cboSort.setSelectedItem(UserSort.CREATED_NEWEST);
        applyFilters();
    }

    private void applyFilters() {
        CountOperator op = (CountOperator) cboOperator.getSelectedItem();
        Integer value = null;
        if (op != CountOperator.ALL) {
            String text = txtCount.getText().trim();
            if (text.isEmpty()) {
                AdminUi.showError(this, "Nhập số bạn trực tiếp để lọc theo \"" + op + "\".");
                txtCount.requestFocusInWindow();
                return;
            }
            value = Integer.parseInt(text);
        }
        String name = txtName.getText();
        Integer wanted = value;
        UserSort sort = (UserSort) cboSort.getSelectedItem();
        int request = ++requestSeq;
        lblCount.setText("Đang tải…"); scroll.setViewportView(AdminUi.loadingState());
        BackgroundLoad.run(() -> statisticsBUS.getFriendStats(name, op, wanted, sort), stats -> {
            if (request != requestSeq) return;
            showStats(stats);
        }, error -> {
            if (request != requestSeq) return;
            lblCount.setText("Không tải được thống kê bạn bè");
            scroll.setViewportView(AdminUi.loadErrorState(error, this::applyFilters));
        });
    }
    private int requestSeq;
    @Override public void removeNotify() { requestSeq++; super.removeNotify(); }
    private void showStats(List<FriendStat> stats) {
        tableModel.setStats(stats);
        lblCount.setText(stats.size() + " người dùng");
        if (stats.isEmpty()) {
            scroll.setViewportView(emptyState);
        } else if (scroll.getViewport().getView() != table) {
            scroll.setViewportView(table);
        }
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.revalidate();
        scroll.repaint();
    }

    private static final class FriendTableModel extends AbstractTableModel {
        private final String[] columns = {"Họ tên", "Username", "Ngày tạo", "Bạn bè", "Bạn của bạn"};
        private List<FriendStat> stats = new ArrayList<>();

        void setStats(List<FriendStat> stats) {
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
            FriendStat s = stats.get(row);
            switch (column) {
                case 0:
                    return s.getUser().getFullName();
                case 1:
                    return s.getUser().getUsername();
                case 2:
                    return s.getUser().getCreatedAt();
                case 3:
                    return s.getDirectFriends();
                default:
                    return s.getFriendsWithinTwoSteps();
            }
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }
}
