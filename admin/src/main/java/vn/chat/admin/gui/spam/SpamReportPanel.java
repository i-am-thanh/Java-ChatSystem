package vn.chat.admin.gui.spam;

import vn.chat.admin.bus.SpamBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.BackgroundLoad;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.model.SpamReport;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A04 - Báo cáo spam (ADM-04.01 đến ADM-04.05), dựng theo Figma ChatMe Quản trị.
 * Gồm hai trang trong cùng một panel: danh sách báo cáo và chi tiết báo cáo.
 * Phân công: [TV3]
 */
public class SpamReportPanel extends JPanel {

    private static final String CARD_LIST = "LIST";
    private static final String CARD_DETAIL = "DETAIL";
    private static final String[] TAB_TITLES = {"Tất cả", "Chờ xử lý", "Đã xử lý"};
    private static final SpamReportStatus[] TAB_STATUS = {null, SpamReportStatus.PENDING, SpamReportStatus.RESOLVED};

    private final SpamBUS spamBUS = new SpamBUS();
    private final CardLayout pages = new CardLayout();
    private final SpamDetailPanel detailPanel;

    // Bộ lọc
    private JComboBox<SpamBUS.UserField> cboUserField;
    private JTextField txtUsername;
    private AdminUi.DateField dateFrom;
    private AdminUi.DateField dateTo;
    private JComboBox<SpamBUS.SortOption> cboSort;
    private AdminUi.TabBar tabs;

    // Bảng
    private final ReportTableModel tableModel = new ReportTableModel();
    private JTable table;
    private JScrollPane scroll;
    private JPanel emptyState;

    /** Kết quả lọc gần nhất (mọi trạng thái), tab chỉ chia lại danh sách này. */
    private List<SpamReport> appliedResult = new ArrayList<>();

    public SpamReportPanel() {
        setLayout(pages);
        setBackground(AdminUi.BG);
        detailPanel = new SpamDetailPanel(spamBUS, this::showList, this::reloadKeepingFilters);
        add(buildListPage(), CARD_LIST);
        add(detailPanel, CARD_DETAIL);
        applyFilters();
    }

    // ===================== Trang danh sách =====================

    private JPanel buildListPage() {
        JPanel page = AdminUi.page();
        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));

        JPanel header = AdminUi.header("Báo cáo spam", this::refresh);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(53)); // khoảng cách tiêu đề - thẻ lọc như Figma
        JPanel filter = buildFilterCard();
        filter.setAlignmentX(LEFT_ALIGNMENT);
        north.add(filter);
        north.add(Box.createVerticalStrut(16));

        tabs = new AdminUi.TabBar(TAB_TITLES, i -> showTab());
        tabs.setAlignmentX(LEFT_ALIGNMENT);
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        north.add(tabs);

        page.add(north, BorderLayout.NORTH);
        page.add(buildTableCard(), BorderLayout.CENTER);
        return page;
    }

    private JPanel buildFilterCard() {
        AdminUi.RoundedPanel card = new FilterCard();
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        cboUserField = AdminUi.combo(SpamBUS.UserField.values());
        cboUserField.setPreferredSize(new Dimension(160, AdminUi.FIELD_HEIGHT));
        txtUsername = AdminUi.textField("Tên đăng nhập hoặc email");
        txtUsername.addActionListener(e -> applyFilters());
        dateFrom = new AdminUi.DateField();
        dateTo = new AdminUi.DateField();
        cboSort = AdminUi.combo(SpamBUS.SortOption.values());
        cboSort.setPreferredSize(new Dimension(270, AdminUi.FIELD_HEIGHT));

        // Hàng nhãn
        c.gridy = 0;
        c.insets = new Insets(0, 0, 6, 12);
        c.gridx = 0;
        c.gridwidth = 2;
        card.add(AdminUi.fieldLabel("Lọc người dùng"), c);
        c.gridwidth = 1;
        c.gridx = 2;
        card.add(AdminUi.fieldLabel("Từ ngày"), c);
        c.gridx = 3;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(AdminUi.fieldLabel("Đến ngày"), c);

        // Hàng ô nhập
        c.gridy = 1;
        c.insets = new Insets(0, 0, 0, 12);
        c.gridx = 0;
        c.weightx = 0;
        card.add(cboUserField, c);
        c.gridx = 1;
        c.weightx = 1;
        card.add(txtUsername, c);
        c.gridx = 2;
        c.weightx = 0;
        c.ipadx = 0;
        dateFrom.setPreferredSize(new Dimension(142, AdminUi.FIELD_HEIGHT));
        card.add(dateFrom, c);
        c.gridx = 3;
        c.insets = new Insets(0, 0, 0, 0);
        dateTo.setPreferredSize(new Dimension(142, AdminUi.FIELD_HEIGHT));
        card.add(dateTo, c);

        // Hàng sắp xếp + nút
        JPanel sortRow = new JPanel(new BorderLayout());
        sortRow.setOpaque(false);
        JPanel sortLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortLeft.setOpaque(false);
        JLabel lblSort = AdminUi.mutedLabel("Sắp xếp:");
        lblSort.setBorder(new EmptyBorder(0, 0, 0, 18));
        sortLeft.add(lblSort);
        sortLeft.add(cboSort);
        JButton btnReset = AdminUi.secondaryButton("Đặt lại");
        btnReset.setPreferredSize(new Dimension(108, AdminUi.FIELD_HEIGHT + 2));
        JButton btnApply = AdminUi.primaryButton("Áp dụng");
        btnApply.setPreferredSize(new Dimension(136, AdminUi.FIELD_HEIGHT + 2));
        btnReset.addActionListener(e -> {
            resetFilters();
            applyFilters();
        });
        btnApply.addActionListener(e -> applyFilters());
        JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        btnWrap.setOpaque(false);
        btnWrap.add(btnReset);
        btnWrap.add(Box.createHorizontalStrut(20));
        btnWrap.add(btnApply);
        sortRow.add(sortLeft, BorderLayout.WEST);
        sortRow.add(btnWrap, BorderLayout.EAST);

        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 4;
        c.weightx = 1;
        c.insets = new Insets(14, 0, 0, 0);
        card.add(sortRow, c);
        JScrollPane scroll = new JScrollPane(card, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setName("adminSpamFilterScroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(scroll);
        return wrapper;
    }

    /** Giữ đủ chiều rộng bộ lọc; cửa sổ hẹp cuộn ngang thay vì cắt nút và ngày. */
    private static final class FilterCard extends AdminUi.RoundedPanel implements Scrollable {
        FilterCard() { super(12, AdminUi.CARD, AdminUi.BORDER); setLayout(new GridBagLayout()); }
        @Override public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            return new Dimension(Math.max(780, size.width), size.height);
        }
        @Override public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(1, super.getPreferredSize().height + 18);
        }
        @Override public boolean getScrollableTracksViewportWidth() {
            return getParent() != null && getParent().getWidth() >= getPreferredSize().width;
        }
        @Override public boolean getScrollableTracksViewportHeight() { return true; }
        @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) { return 120; }
    }

    private JPanel buildTableCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        table = new JTable(tableModel);
        AdminUi.styleTable(table, 48);
        table.getColumnModel().getColumn(0).setCellRenderer(new AdminUi.DateTimeRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setCellRenderer(new ReasonRenderer());
        table.getColumnModel().getColumn(4).setCellRenderer(new StatusRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(new AdminUi.ButtonRenderer("Xem"));
        AdminUi.setColumnWidth(table, 0, 110, false);
        AdminUi.setColumnWidth(table, 1, 156, false);
        AdminUi.setColumnWidth(table, 2, 156, false);
        AdminUi.setColumnWidth(table, 3, 122, false);
        AdminUi.setColumnWidth(table, 4, 110, true);
        AdminUi.setColumnWidth(table, 5, 84, true);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                int col = table.columnAtPoint(e.getPoint());
                if (row < 0) {
                    return;
                }
                if (col == 5 || e.getClickCount() == 2) {
                    openDetail(tableModel.getReport(row));
                }
            }
        });
        table.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int col = table.columnAtPoint(e.getPoint());
                table.setCursor(Cursor.getPredefinedCursor(col == 5 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });

        scroll = AdminUi.tableScroll(table);
        emptyState = AdminUi.emptyState(LineIcon.Kind.WARNING, "Chưa có báo cáo");
        card.add(scroll, BorderLayout.CENTER);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(14, 0, 0, 0));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    // ===================== Xử lý =====================

    /** "Làm mới": tải lại dữ liệu, giữ nguyên bộ lọc đang dùng. */
    private void refresh() {
        applyFilters();
    }

    private void resetFilters() {
        cboUserField.setSelectedIndex(0);
        txtUsername.setText("");
        dateFrom.setDate(null);
        dateTo.setDate(null);
        cboSort.setSelectedIndex(0);
        tabs.setSelectedIndex(0);
    }

    /** Đọc bộ lọc, gọi BUS, cập nhật số đếm trên tab và bảng. */
    private int requestSeq;
    private boolean loading;
    private void applyFilters() {
        LocalDate from, to;
        try { from = dateFrom.getDate(); to = dateTo.getDate(); }
        catch (IllegalArgumentException error) { AdminUi.showError(this, error.getMessage()); return; }
        SpamBUS.UserField userField = (SpamBUS.UserField) cboUserField.getSelectedItem();
        String username = txtUsername.getText();
        SpamBUS.SortOption sort = (SpamBUS.SortOption) cboSort.getSelectedItem();
        int request = ++requestSeq;
        loading = true;
        scroll.setViewportView(AdminUi.loadingState());
        BackgroundLoad.run(() -> spamBUS.searchReports(userField, username, from, to, sort), reports -> {
            if (request != requestSeq) return;
            loading = false;
            appliedResult = reports;
            for (int i = 0; i < TAB_TITLES.length; i++)
                tabs.setLabel(i, TAB_TITLES[i] + " (" + SpamBUS.count(appliedResult, TAB_STATUS[i]) + ")");
            showTab();
        }, error -> {
            if (request != requestSeq) return;
            loading = false;
            scroll.setViewportView(AdminUi.loadErrorState(error, this::applyFilters));
        });
    }
    @Override public void removeNotify() { requestSeq++; super.removeNotify(); }
    private void showTab() {
        if (loading) { scroll.setViewportView(AdminUi.loadingState()); return; }
        List<SpamReport> rows = SpamBUS.filterByStatus(appliedResult, TAB_STATUS[tabs.getSelectedIndex()]);
        tableModel.setReports(rows);
        boolean empty = rows.isEmpty();
        if (empty) {
            scroll.setViewportView(emptyState);
            scroll.setColumnHeaderView(table.getTableHeader());
        } else if (scroll.getViewport().getView() != table) {
            scroll.setViewportView(table);
            scroll.setColumnHeaderView(table.getTableHeader());
        }
        scroll.revalidate();
        scroll.repaint();
    }

    /** Sau khi khóa/bỏ qua ở trang chi tiết: giữ nguyên bộ lọc, tải lại số liệu. */
    private void reloadKeepingFilters() {
        applyFilters();
    }

    private void openDetail(SpamReport report) {
        detailPanel.showReport(report.getId());
        pages.show(this, CARD_DETAIL);
    }

    private void showList() {
        applyFilters();
        pages.show(this, CARD_LIST);
    }

    // ===================== Bảng =====================

    private final class ReportTableModel extends AbstractTableModel {
        private final String[] columns = {"Thời gian", "Người báo cáo", "Người bị báo", "Lý do", "Trạng thái", ""};
        private List<SpamReport> reports = new ArrayList<>();

        void setReports(List<SpamReport> reports) {
            this.reports = new ArrayList<>(reports);
            fireTableDataChanged();
        }

        SpamReport getReport(int row) {
            return reports.get(row);
        }

        @Override
        public int getRowCount() {
            return reports.size();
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
            return columnIndex == 0 ? LocalDateTime.class : Object.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            SpamReport r = reports.get(row);
            switch (column) {
                case 0:
                    return r.getReportedAt();
                case 1:
                    return spamBUS.usernameOf(r.getReporterId());
                case 2:
                    return spamBUS.usernameOf(r.getReportedUserId());
                case 3:
                    return r;
                case 4:
                    return r.getStatus();
                default:
                    return "";
            }
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    /** Lý do hai dòng: tóm tắt lý do (tự cắt "...") và mã SR bên dưới. */
    private static final class ReasonRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel reason = new JLabel();
        private final JLabel code = new JLabel();

        ReasonRenderer() {
            JPanel stack = new JPanel(new GridLayout(2, 1, 0, 2));
            stack.setOpaque(false);
            reason.setFont(AdminUi.font(12));
            reason.setForeground(AdminUi.MUTED);
            code.setFont(AdminUi.font(11.5f));
            code.setForeground(AdminUi.MUTED);
            stack.add(reason);
            stack.add(code);
            GridBagConstraints c = new GridBagConstraints();
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            c.insets = new Insets(0, 16, 0, 8);
            panel.add(stack, c);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            SpamReport r = (SpamReport) value;
            reason.setText(r.getReason());
            code.setText(SpamBUS.code(r.getId()));
            panel.setToolTipText(r.getReason());
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }

    /** Nhãn trạng thái: "Chờ xử lý" màu cam, "Đã xử lý" màu xanh. */
    static final class StatusRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel pending = AdminUi.badge("Chờ xử lý", AdminUi.PRIMARY_SOFT, AdminUi.ACCENT);
        private final JLabel resolved = AdminUi.badge("Đã xử lý", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);

        StatusRenderer() {
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.weightx = 1;
            c.insets = new Insets(0, 10, 0, 0);
            panel.add(pending, c);
            panel.add(resolved, c);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            boolean isPending = value == SpamReportStatus.PENDING;
            pending.setVisible(isPending);
            resolved.setVisible(!isPending);
            panel.setBackground(isSelected ? AdminUi.PRIMARY_SOFT : AdminUi.CARD);
            return panel;
        }
    }
}
