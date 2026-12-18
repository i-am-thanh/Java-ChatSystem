package vn.chat.admin.gui.loginhistory;

import vn.chat.admin.bus.LoginHistoryBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.BackgroundLoad;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.model.LoginHistory;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A02 - Nhật ký đăng nhập (ADM-02.01, ADM-02.02), dựng chuẩn theo Figma ChatMe Quản trị.
 * Danh sách đăng nhập theo thời gian (thời gian, username, họ tên), lọc theo username / khoảng ngày.
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class LoginHistoryPanel extends JPanel {

    private static final DateTimeFormatter TIME_SEC = DateTimeFormatter.ofPattern("HH:mm:ss");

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
        north.add(Box.createVerticalStrut(30));

        // Filter Card
        JPanel filterCard = buildFilterCard();
        filterCard.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filterCard);
        north.add(Box.createVerticalStrut(12));

        // Summary bar
        JPanel summaryBar = buildSummaryBar();
        summaryBar.setAlignmentX(LEFT_ALIGNMENT);
        north.add(summaryBar);

        page.add(north, BorderLayout.NORTH);
        page.add(buildTableCard(), BorderLayout.CENTER);
        add(page, BorderLayout.CENTER);
    }

    /** Bộ lọc theo Figma A02: Username, Từ ngày, Đến ngày, Áp dụng; dòng dưới là Sắp xếp và Đặt lại. */
    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(12, 16, 10, 16));

        txtSearch = AdminUi.textField("Nhập username");
        txtSearch.addActionListener(e -> applyFilters());
        dateFrom = new AdminUi.DateField();
        dateTo = new AdminUi.DateField();
        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.addActionListener(e -> applyFilters());

        // ADM-02.02: sắp xếp theo thời gian đăng nhập
        cboSort = AdminUi.combo(new LoginHistoryBUS.SortOption[]{
                LoginHistoryBUS.SortOption.TIME_DESC, LoginHistoryBUS.SortOption.TIME_ASC});
        cboSort.addActionListener(e -> applyFilters());
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.addActionListener(e -> resetFilters());

        // Độ rộng các ô đo từ Figma A02 (px trên khung 1024)
        JPanel row1 = AdminUi.filterRow(new Component[]{txtSearch, dateFrom, dateTo, btnApply},
                new int[]{240, 144, 144, 144}, new int[]{16, 16, 16},
                new String[]{"Username", "Từ ngày", "Đến ngày", null});

        JPanel row2 = new JPanel(new BorderLayout());
        row2.setOpaque(false);
        JPanel sortLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortLeft.setOpaque(false);
        JLabel lblSort = AdminUi.mutedLabel("Sắp xếp:");
        lblSort.setBorder(new EmptyBorder(0, 0, 0, 18));
        sortLeft.add(lblSort);
        cboSort.setPreferredSize(new Dimension(248, AdminUi.FIELD_HEIGHT));
        sortLeft.add(cboSort);
        btnReset.setPreferredSize(new Dimension(112, AdminUi.FIELD_HEIGHT));
        row2.add(sortLeft, BorderLayout.WEST);
        row2.add(btnReset, BorderLayout.EAST);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 18, 0);
        card.add(row1, c);
        c.insets = new Insets(0, 0, 0, 0);
        card.add(row2, c);
        return card;
    }

    private JPanel buildSummaryBar() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        lblSummary = new JLabel("0 lần đăng nhập");
        lblSummary.setFont(AdminUi.bold(13));
        lblSummary.setForeground(AdminUi.TEXT);
        p.add(lblSummary, BorderLayout.WEST);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));
        return p;
    }

    private JPanel buildTableCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        table = new JTable(tableModel);
        AdminUi.styleTable(table, 44);

        table.getColumnModel().getColumn(0).setCellRenderer(new LoginTimeRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        // Cột thời gian chỉ có mũi tên sắp xếp ở bên phải tiêu đề như Figma; bấm vào để đổi chiều
        table.getColumnModel().getColumn(0).setHeaderRenderer(new SortArrowHeaderRenderer());
        table.getTableHeader().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (table.getTableHeader().columnAtPoint(e.getPoint()) == 0) {
                    cboSort.setSelectedItem(cboSort.getSelectedItem() == LoginHistoryBUS.SortOption.TIME_DESC
                            ? LoginHistoryBUS.SortOption.TIME_ASC : LoginHistoryBUS.SortOption.TIME_DESC);
                }
            }
        });

        AdminUi.setColumnWidth(table, 0, 232, false);
        AdminUi.setColumnWidth(table, 1, 228, false);
        AdminUi.setColumnWidth(table, 2, 292, false);

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.CALENDAR, "Không có lịch sử đăng nhập phù hợp");

        tableCardLayout = new CardLayout();
        tableCardContainer = new JPanel(tableCardLayout);
        tableCardContainer.setOpaque(false);
        tableCardContainer.add(scroll, "TABLE");
        tableCardContainer.add(emptyState, "EMPTY");
        tableCardContainer.add(AdminUi.loadingState(), "LOADING");

        card.add(tableCardContainer, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(10, 0, 0, 0));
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

    private int requestSeq;
    private void applyFilters() {
        String query = txtSearch.getText().trim();
        LocalDate from, to;
        try { from = dateFrom.getDate(); to = dateTo.getDate(); }
        catch (IllegalArgumentException error) { AdminUi.showError(this, error.getMessage()); return; }
        LoginHistoryBUS.SortOption sort = (LoginHistoryBUS.SortOption) cboSort.getSelectedItem();
        int request = ++requestSeq;
        lblSummary.setText("Đang tải…");
        tableCardLayout.show(tableCardContainer, "LOADING");
        BackgroundLoad.run(() -> loginHistoryBUS.searchLoginHistories(query, from, to, sort), histories -> {
            if (request != requestSeq) return;
            currentResults = histories;
            lblSummary.setText(currentResults.size() + " lần đăng nhập");
            table.getTableHeader().repaint();
            tableModel.setHistories(currentResults);
            tableCardLayout.show(tableCardContainer, currentResults.isEmpty() ? "EMPTY" : "TABLE");
        }, error -> {
            if (request != requestSeq) return;
            lblSummary.setText("Không tải được lịch sử đăng nhập");
            tableCardContainer.add(AdminUi.loadErrorState(error, this::applyFilters), "ERROR");
            tableCardLayout.show(tableCardContainer, "ERROR");
        });
    }
    @Override public void removeNotify() { requestSeq++; super.removeNotify(); }
    // ===================== Table Model & Custom Renderers =====================

    private static class HistoryTableModel extends AbstractTableModel {
        private final String[] columns = {"", "Username", "Họ tên"};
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
                case 1 -> h.getUsername() != null ? h.getUsername() : "";
                case 2 -> h.getFullName() != null ? h.getFullName() : "";
                default -> "";
            };
        }
    }

    /** Thời gian đăng nhập hai dòng: ngày in đậm, giờ:phút:giây nhỏ màu nhạt bên dưới. */
    private static class LoginTimeRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel date = new JLabel();
        private final JLabel time = new JLabel();

        LoginTimeRenderer() {
            JPanel stack = new JPanel(new GridLayout(2, 1, 0, 1));
            stack.setOpaque(false);
            date.setFont(AdminUi.bold(13));
            date.setForeground(AdminUi.TEXT);
            time.setFont(AdminUi.font(11.5f));
            time.setForeground(AdminUi.MUTED);
            stack.add(date);
            stack.add(time);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.weightx = 1;
            c.insets = new Insets(0, 16, 0, 8);
            panel.add(stack, c);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int r, int c) {
            LocalDateTime dt = value instanceof LocalDateTime ? (LocalDateTime) value : null;
            date.setText(dt == null ? "-" : dt.format(AdminUi.DATE));
            time.setText(dt == null ? "" : dt.format(TIME_SEC));
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    /** Tiêu đề cột thời gian: không có chữ, chỉ có mũi tên chiều sắp xếp ở bên phải. */
    private class SortArrowHeaderRenderer extends AdminUi.HeaderRenderer {
        private final Icon down = new LineIcon(LineIcon.Kind.ARROW_DOWN, AdminUi.ACCENT, 13);
        private final Icon up = new LineIcon(LineIcon.Kind.ARROW_UP, AdminUi.ACCENT, 13);

        SortArrowHeaderRenderer() {
            super(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
            l.setText("");
            l.setIcon(cboSort.getSelectedItem() == LoginHistoryBUS.SortOption.TIME_ASC ? up : down);
            l.setToolTipText("Sắp xếp theo thời gian đăng nhập");
            return l;
        }
    }
}
