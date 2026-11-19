package vn.chat.admin.gui.loginhistory;

import vn.chat.admin.bus.LoginHistoryBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.model.LoginHistory;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A02 - Nhật ký đăng nhập (ADM-02.01, ADM-02.02), dựng chuẩn theo Figma ChatMe Quản trị.
 * Hiển thị toàn bộ lịch sử đăng nhập theo thời gian, lọc theo tài khoản / khoảng ngày, thống kê số lượt đăng nhập.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class LoginHistoryPanel extends JPanel {

    private static final DateTimeFormatter DATE_TIME_SEC = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final LoginHistoryBUS loginHistoryBUS = new LoginHistoryBUS();

    // Bộ lọc
    private JTextField txtSearch;
    private AdminUi.DateField dateFrom;
    private AdminUi.DateField dateTo;
    private JComboBox<LoginHistoryBUS.SortOption> cboSort;

    // Bảng dữ liệu
    private final HistoryTableModel tableModel = new HistoryTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;
    private CardLayout tableCardLayout;
    private JPanel tableCardContainer;

    private JLabel lblSummary;
    private List<LoginHistory> currentResults = new ArrayList<>();

    public LoginHistoryPanel() {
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

        // Header
        JPanel header = AdminUi.header("Nhật ký đăng nhập", this::applyFilters);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(20));

        // Filter Card
        JPanel filterCard = buildFilterCard();
        filterCard.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filterCard);
        north.add(Box.createVerticalStrut(16));

        // Summary bar
        JPanel summaryBar = buildSummaryBar();
        summaryBar.setAlignmentX(LEFT_ALIGNMENT);
        north.add(summaryBar);
        north.add(Box.createVerticalStrut(10));

        page.add(north, BorderLayout.NORTH);
        page.add(buildTableCard(), BorderLayout.CENTER);
        add(page, BorderLayout.CENTER);
    }

    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        txtSearch = AdminUi.textField("Tìm theo username, họ tên, IP, thiết bị...");
        txtSearch.addActionListener(e -> applyFilters());

        dateFrom = new AdminUi.DateField();
        dateTo = new AdminUi.DateField();

        cboSort = AdminUi.combo(LoginHistoryBUS.SortOption.values());
        cboSort.setPreferredSize(new Dimension(220, AdminUi.FIELD_HEIGHT));

        // Hàng 0: Nhãn
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 12);
        c.gridx = 0;
        c.weightx = 1.0;
        card.add(AdminUi.fieldLabel("Tìm kiếm nhật ký"), c);

        c.gridx = 1;
        c.weightx = 0;
        card.add(AdminUi.fieldLabel("Từ ngày"), c);

        c.gridx = 2;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(AdminUi.fieldLabel("Đến ngày"), c);

        // Hàng 1: Ô nhập
        c.gridy = 1;
        c.insets = new Insets(0, 0, 0, 12);
        c.gridx = 0;
        c.weightx = 1.0;
        card.add(txtSearch, c);

        c.gridx = 1;
        c.weightx = 0;
        dateFrom.setPreferredSize(new Dimension(142, AdminUi.FIELD_HEIGHT));
        card.add(dateFrom, c);

        c.gridx = 2;
        c.insets = new Insets(0, 0, 0, 0);
        dateTo.setPreferredSize(new Dimension(142, AdminUi.FIELD_HEIGHT));
        card.add(dateTo, c);

        // Hàng 2: Sắp xếp + Nút bấm
        JPanel bottomRow = new JPanel(new BorderLayout());
        bottomRow.setOpaque(false);

        JPanel sortLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortLeft.setOpaque(false);
        JLabel lblSort = AdminUi.mutedLabel("Sắp xếp:");
        lblSort.setBorder(new EmptyBorder(0, 0, 0, 14));
        sortLeft.add(lblSort);
        sortLeft.add(cboSort);

        JPanel btnRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        btnRight.setOpaque(false);

        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.setPreferredSize(new Dimension(108, AdminUi.FIELD_HEIGHT + 2));
        btnReset.addActionListener(e -> resetFilters());

        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.setPreferredSize(new Dimension(136, AdminUi.FIELD_HEIGHT + 2));
        btnApply.addActionListener(e -> applyFilters());

        btnRight.add(btnReset);
        btnRight.add(btnApply);

        bottomRow.add(sortLeft, BorderLayout.WEST);
        bottomRow.add(btnRight, BorderLayout.EAST);

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 3;
        c.weightx = 1.0;
        c.insets = new Insets(14, 0, 0, 0);
        card.add(bottomRow, c);

        return card;
    }

    private JPanel buildSummaryBar() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        lblSummary = new JLabel("0 lượt đăng nhập");
        lblSummary.setFont(AdminUi.bold(13));
        lblSummary.setForeground(AdminUi.MUTED);
        p.add(lblSummary, BorderLayout.WEST);
        return p;
    }

    private JPanel buildTableCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        table = new JTable(tableModel);
        AdminUi.styleTable(table, 48);

        table.getColumnModel().getColumn(0).setCellRenderer(new DateTimeSecRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new UserInfoCellRenderer());
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.MUTED));
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(4).setCellRenderer(new StatusBadgeRenderer());

        AdminUi.setColumnWidth(table, 0, 160, false);
        AdminUi.setColumnWidth(table, 1, 220, false);
        AdminUi.setColumnWidth(table, 2, 140, false);
        AdminUi.setColumnWidth(table, 3, 260, false);
        AdminUi.setColumnWidth(table, 4, 120, true);

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.CALENDAR, "Không có lịch sử đăng nhập phù hợp");

        tableCardLayout = new CardLayout();
        tableCardContainer = new JPanel(tableCardLayout);
        tableCardContainer.setOpaque(false);
        tableCardContainer.add(scroll, "TABLE");
        tableCardContainer.add(emptyState, "EMPTY");

        card.add(tableCardContainer, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(6, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private void resetFilters() {
        txtSearch.setText("");
        dateFrom.setDate(null);
        dateTo.setDate(null);
        cboSort.setSelectedIndex(0);
        applyFilters();
    }

    private void applyFilters() {
        String query = txtSearch.getText().trim();
        LocalDate from;
        LocalDate to;
        try {
            from = dateFrom.getDate();
            to = dateTo.getDate();
            currentResults = loginHistoryBUS.searchLoginHistories(query, from, to,
                    (LoginHistoryBUS.SortOption) cboSort.getSelectedItem());
        } catch (IllegalArgumentException ex) {
            AdminUi.showError(this, ex.getMessage());
            return;
        }

        lblSummary.setText(currentResults.size() + " lượt đăng nhập");
        tableModel.setHistories(currentResults);

        if (currentResults.isEmpty()) {
            tableCardLayout.show(tableCardContainer, "EMPTY");
        } else {
            tableCardLayout.show(tableCardContainer, "TABLE");
        }
    }

    // ===================== Table Model & Custom Renderers =====================

    private static class HistoryTableModel extends AbstractTableModel {
        private final String[] columns = {"Thời gian", "Người dùng", "Địa chỉ IP", "Thiết bị / Nền tảng", "Trạng thái"};
        private List<LoginHistory> list = new ArrayList<>();

        public void setHistories(List<LoginHistory> histories) {
            this.list = new ArrayList<>(histories);
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return list.size();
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
            LoginHistory h = list.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> h.getLoginTime();
                case 1 -> h;
                case 2 -> h.getIpAddress() != null ? h.getIpAddress() : "127.0.0.1";
                case 3 -> h.getDeviceInfo() != null ? h.getDeviceInfo() : "Desktop Application";
                case 4 -> "Đã xác thực";
                default -> "";
            };
        }
    }

    private static class DateTimeSecRenderer implements TableCellRenderer {
        private final JLabel label = new JLabel();

        DateTimeSecRenderer() {
            label.setFont(AdminUi.font(13));
            label.setForeground(AdminUi.TEXT);
            label.setBorder(new EmptyBorder(0, 16, 0, 8));
            label.setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            if (value instanceof java.time.LocalDateTime dt) {
                label.setText(dt.format(DATE_TIME_SEC));
            } else {
                label.setText(value != null ? value.toString() : "-");
            }
            label.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return label;
        }
    }

    private static class UserInfoCellRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new BorderLayout(10, 0));
        private final AdminUi.Avatar avatar = new AdminUi.Avatar("", 32);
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
            if (value instanceof LoginHistory h) {
                String fullName = h.getFullName() != null && !h.getFullName().isBlank() ? h.getFullName() : h.getUsername();
                avatar.setText(AdminUi.initials(fullName));
                lblName.setText(fullName);
                lblUsername.setText("@" + (h.getUsername() != null ? h.getUsername() : ""));
            }
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    private static class StatusBadgeRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        private final JLabel badge = AdminUi.badge("Đã xác thực", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);

        StatusBadgeRenderer() {
            panel.setOpaque(true);
            panel.add(badge);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }
}
