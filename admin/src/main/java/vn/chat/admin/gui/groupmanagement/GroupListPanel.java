package vn.chat.admin.gui.groupmanagement;

import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * A03: chỉ trình bày các frame danh sách/rỗng/chi tiết của Figma.
 * Câu chữ và số đếm là nội dung hiển thị cố định của frame, không phải dữ liệu mock.
 * Không gọi BUS/DAO, lọc/sắp xếp, tính số thành viên/admin hoặc thay đổi dữ liệu.
 */
public class GroupListPanel extends JPanel {
    public enum Presentation { LIST, EMPTY, MEMBERS, ADMINS }

    private final CardLayout pages = new CardLayout();
    private final JPanel memberPages = new JPanel(new CardLayout());
    private final AdminUi.TabBar detailTabs;
    private static final String[] GROUP_COLUMNS = {"Tên nhóm", "Ngày tạo", "Thành viên", "Admin", ""};
    private static final String[] MEMBER_COLUMNS = {"Họ tên", "Username", "Vai trò"};

    public GroupListPanel() {
        this(Presentation.LIST);
    }

    /** Cấu hình frame UI độc lập, không dựa trên kết quả truy vấn hay bộ lọc. */
    public GroupListPanel(Presentation presentation) {
        setLayout(pages);
        setBackground(AdminUi.BG);
        detailTabs = new AdminUi.TabBar(new String[]{"Thành viên (4)", "Admin (2)"}, index ->
                ((CardLayout) memberPages.getLayout()).show(memberPages, index == 0 ? "MEMBERS" : "ADMINS"));
        detailTabs.setLayout(new GridLayout(1, 2, 8, 0));
        add(buildList(false), "LIST");
        add(buildList(true), "EMPTY");
        add(buildDetail(), "DETAIL");
        showPresentation(presentation);
    }

    /** Chỉ chuyển khung trình bày; không đọc/lọc/tính lại dữ liệu. */
    public void showPresentation(Presentation presentation) {
        if (presentation == Presentation.LIST || presentation == Presentation.EMPTY) {
            pages.show(this, presentation == Presentation.EMPTY ? "EMPTY" : "LIST");
        } else {
            boolean admins = presentation == Presentation.ADMINS;
            detailTabs.setSelectedIndex(admins ? 1 : 0);
            ((CardLayout) memberPages.getLayout()).show(memberPages, admins ? "ADMINS" : "MEMBERS");
            pages.show(this, "DETAIL");
        }
    }

    private JPanel page() {
        JPanel page = AdminUi.page();
        // Chỉ thay lề A03; không chỉnh AdminUi hoặc AdminFrame.
        page.setBorder(new EmptyBorder(32, 24, 20, 24));
        return page;
    }

    private JPanel buildList(boolean empty) {
        JPanel page = page();
        JPanel content = column();
        content.add(fixed(AdminUi.header("Quản lý nhóm", () -> {}), 42));
        content.add(Box.createVerticalStrut(50));
        content.add(fixed(filterCard(empty ? "0 nhóm" : "12 nhóm"), 112));
        content.add(Box.createVerticalStrut(20));

        JTable table = groupTable(empty);
        content.add(fixed(tableCard(table, empty), 342));
        content.add(Box.createVerticalGlue());
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    private JPanel filterCard(String countText) {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = 0; constraints.gridx = 0;
        constraints.weightx = 1; constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(0, 0, 0, 16);
        JTextField search = AdminUi.searchField("Tìm theo tên nhóm");
        search.setMinimumSize(new Dimension(80, 36));
        card.add(search, constraints);
        JButton apply = AdminUi.primaryButton("Áp dụng");
        apply.setPreferredSize(new Dimension(124, 36));
        constraints.gridx = 1; constraints.weightx = 0; constraints.insets = new Insets(0, 0, 0, 12);
        card.add(apply, constraints);
        JButton reset = AdminUi.secondaryButton("Đặt lại");
        reset.setPreferredSize(new Dimension(120, 36));
        constraints.gridx = 2; constraints.insets = new Insets(0, 0, 0, 0);
        card.add(reset, constraints);

        JPanel lower = new JPanel(new BorderLayout());
        lower.setOpaque(false);
        JPanel sort = new JPanel(new BorderLayout(18, 0)); sort.setOpaque(false);
        sort.add(AdminUi.mutedLabel("Sắp xếp:"), BorderLayout.WEST);
        JComboBox<String> options = AdminUi.combo(new String[]{
                "Ngày tạo · Mới nhất", "Ngày tạo · Cũ nhất", "Tên nhóm · A–Z", "Tên nhóm · Z–A"});
        options.setPreferredSize(new Dimension(270, 36));
        sort.add(options, BorderLayout.CENTER);
        lower.add(sort, BorderLayout.WEST);
        JLabel count = AdminUi.sectionLabel(countText);
        count.setFont(AdminUi.bold(12)); lower.add(count, BorderLayout.EAST);
        constraints.gridy = 1; constraints.gridx = 0; constraints.gridwidth = 3;
        constraints.weightx = 1; constraints.insets = new Insets(12, 0, 0, 0);
        card.add(lower, constraints);
        // Không gắn xử lý áp dụng/đặt lại hoặc RowSorter cho combo trên.
        return card;
    }

    private JTable groupTable(boolean empty) {
        String[][] copy = empty ? new String[0][5] : new String[][]{
                {"Nhóm Đồ án Java", "16/11/2026\n15:30", "4", "2", "Chi tiết"},
                {"Nhóm học tập", "16/11/2026\n15:10", "3", "1", "Chi tiết"},
                {"Nhóm Thiết kế UI", "16/11/2026\n14:30", "5", "3", "Chi tiết"},
                {"Nhóm phát triển ứng dụng\nChatMe", "16/11/2026\n14:10", "12", "3", "Chi tiết"},
                {"Nhóm Java cơ bản", "16/11/2026\n13:30", "4", "1", "Chi tiết"},
                {"Nhóm Java nâng cao", "16/11/2026\n13:10", "5", "2", "Chi tiết"}
        };
        JTable table = table(copy, GROUP_COLUMNS, 50);
        table.getColumnModel().getColumn(0).setCellRenderer(new GroupNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new DateCopyRenderer());
        table.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        table.getColumnModel().getColumn(4).setCellRenderer(new DetailButtonRenderer());
        AdminUi.setHeaderAlignment(table, 2, SwingConstants.CENTER);
        AdminUi.setHeaderAlignment(table, 3, SwingConstants.CENTER);
        AdminUi.setColumnWidth(table, 0, 318, false);
        AdminUi.setColumnWidth(table, 1, 104, false);
        AdminUi.setColumnWidth(table, 2, 90, true);
        AdminUi.setColumnWidth(table, 3, 90, true);
        AdminUi.setColumnWidth(table, 4, 140, true);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                // Chỉ mở khung chi tiết mẫu có trong SVG, không tra nhóm theo ID.
                if (table.rowAtPoint(event.getPoint()) == 0 && table.columnAtPoint(event.getPoint()) == 4)
                    showPresentation(Presentation.MEMBERS);
            }
        });
        return table;
    }

    private JPanel buildDetail() {
        JPanel page = page();
        page.setBorder(new EmptyBorder(24, 24, 20, 24));
        JPanel content = column();
        JPanel heading = new JPanel(new BorderLayout()); heading.setOpaque(false);
        JPanel title = column();
        JButton back = new AdminUi.FlatButton("Danh sách nhóm", AdminUi.BG, AdminUi.HEADER_BG, null, AdminUi.ACCENT);
        back.setFont(AdminUi.bold(12));
        back.setIcon(new LineIcon(LineIcon.Kind.ARROW_LEFT, AdminUi.ACCENT, 16));
        back.setIconTextGap(8); back.setBorder(new EmptyBorder(0, 0, 0, 0));
        back.addActionListener(event -> showPresentation(Presentation.LIST));
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); backRow.setOpaque(false); backRow.add(back);
        title.add(fixed(backRow, 16)); title.add(Box.createVerticalStrut(8));
        JLabel label = new JLabel("Chi tiết nhóm"); label.setFont(AdminUi.bold(26)); label.setForeground(AdminUi.TEXT);
        title.add(fixed(label, 32)); heading.add(title, BorderLayout.CENTER);
        JPanel refresh = AdminUi.header("", () -> {});
        JPanel refreshSlot = new JPanel(new GridBagLayout()); refreshSlot.setOpaque(false);
        refreshSlot.add(refresh); heading.add(refreshSlot, BorderLayout.EAST);
        content.add(fixed(heading, 56));
        content.add(Box.createVerticalStrut(44));
        content.add(fixed(summary(), 100));
        content.add(Box.createVerticalStrut(16));
        JPanel tabRow = new JPanel(new BorderLayout()); tabRow.setOpaque(false);
        detailTabs.setPreferredSize(new Dimension(360, 40)); tabRow.add(detailTabs, BorderLayout.WEST);
        content.add(fixed(tabRow, 40)); content.add(Box.createVerticalStrut(14));
        content.add(fixed(AdminUi.searchField("Tìm tên hoặc username"), 36));
        content.add(Box.createVerticalStrut(16));

        memberPages.setOpaque(false);
        memberPages.add(tableCard(memberTable(false), false), "MEMBERS");
        memberPages.add(tableCard(memberTable(true), false), "ADMINS");
        content.add(fixed(memberPages, 260));
        content.add(Box.createVerticalGlue());
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    private JPanel summary() {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout(16, 0));
        card.setBorder(new EmptyBorder(18, 16, 18, 16));
        JPanel tileSlot = new JPanel(new BorderLayout()); tileSlot.setOpaque(false);
        tileSlot.add(groupTile(60, 28), BorderLayout.NORTH); card.add(tileSlot, BorderLayout.WEST);
        JPanel labels = column();
        JLabel title = new JLabel("Nhóm Đồ án Java"); title.setFont(AdminUi.bold(21)); title.setForeground(AdminUi.TEXT);
        labels.add(fixed(title, 26)); labels.add(Box.createVerticalStrut(10));
        JLabel created = AdminUi.mutedLabel("Ngày tạo: 16/11/2026 · 15:30");
        created.setFont(AdminUi.font(12)); labels.add(created);
        card.add(labels, BorderLayout.CENTER);
        JPanel countSlot = new JPanel(new BorderLayout()); countSlot.setOpaque(false);
        JLabel count = AdminUi.mutedLabel("4 thành viên"); count.setFont(AdminUi.font(12));
        countSlot.add(count, BorderLayout.SOUTH); card.add(countSlot, BorderLayout.EAST);
        return card;
    }

    private JTable memberTable(boolean admins) {
        // Hai bảng trình bày riêng từ hai frame, không lọc danh sách theo vai trò.
        String[][] copy = admins ? new String[][]{
                {"Nguyễn Văn An", "nguyenvana", "Admin"},
                {"Trần Thị Bích", "tranthibich", "Admin"}
        } : new String[][]{
                {"Nguyễn Văn An", "nguyenvana", "Admin"},
                {"Trần Thị Bích", "tranthibich", "Admin"},
                {"Lê Quang Cường", "lequangcuong", "Thành viên"},
                {"Phạm Thị Dung", "phamthidung", "Thành viên"}
        };
        JTable table = table(copy, MEMBER_COLUMNS, 44);
        table.getColumnModel().getColumn(0).setCellRenderer(new MemberNameRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        table.getColumnModel().getColumn(2).setCellRenderer(new RoleRenderer());
        AdminUi.setColumnWidth(table, 0, 300, false);
        AdminUi.setColumnWidth(table, 1, 290, false);
        AdminUi.setColumnWidth(table, 2, 160, true);
        return table;
    }

    private JTable table(String[][] copy, String[] columns, int rowHeight) {
        // TableModel là thành phần Swing chỉ đọc, không phải model nghiệp vụ.
        JTable table = new JTable(new DefaultTableModel(copy, columns) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        AdminUi.styleTable(table, rowHeight);
        table.getTableHeader().setPreferredSize(new Dimension(0, 40));
        table.setAutoCreateRowSorter(false);
        table.setRowSelectionAllowed(false);
        table.setColumnSelectionAllowed(false);
        return table;
    }

    private JPanel tableCard(JTable table, boolean empty) {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        JScrollPane scroll = AdminUi.tableScroll(table);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        if (empty) {
            JPanel blank = AdminUi.emptyState(LineIcon.Kind.USERS, "Chưa có nhóm");
            blank.setBorder(new EmptyBorder(26, 0, 0, 0));
            scroll.setViewportView(blank);
            scroll.setColumnHeaderView(table.getTableHeader());
        }
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private static JPanel groupTile(int size, int iconSize) {
        AdminUi.RoundedPanel tile = new AdminUi.RoundedPanel(size > 40 ? 16 : 10, AdminUi.AVATAR_BG, null);
        tile.setLayout(new GridBagLayout()); tile.setPreferredSize(new Dimension(size, size));
        tile.add(new JLabel(new LineIcon(LineIcon.Kind.USERS, AdminUi.ACCENT, iconSize)));
        return tile;
    }

    private static JPanel column() {
        JPanel panel = new JPanel() {
            @Override protected void addImpl(Component component, Object constraints, int index) {
                if (component instanceof JComponent child) child.setAlignmentX(Component.LEFT_ALIGNMENT);
                super.addImpl(component, constraints, index);
            }
        };
        panel.setOpaque(false); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT); return panel;
    }

    private static JPanel fixed(JComponent component, int height) {
        JPanel row = new JPanel(new BorderLayout()); row.setOpaque(false); row.add(component);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(0, height)); row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return row;
    }

    private static final class GroupNameRenderer implements TableCellRenderer {
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            JPanel cell = new JPanel(new BorderLayout(10, 0)); cell.setBackground(AdminUi.CARD);
            cell.setBorder(new EmptyBorder(0, 16, 0, 8));
            JPanel tileSlot = new JPanel(new GridBagLayout()); tileSlot.setOpaque(false); tileSlot.add(groupTile(32, 17));
            cell.add(tileSlot, BorderLayout.WEST);
            JTextArea name = new JTextArea(value == null ? "" : value.toString());
            name.setFont(AdminUi.bold(12.5f)); name.setForeground(AdminUi.TEXT);
            name.setEditable(false); name.setOpaque(false); name.setBorder(null);
            JPanel text = new JPanel(new GridBagLayout()); text.setOpaque(false);
            GridBagConstraints constraints = new GridBagConstraints(); constraints.weightx = 1; constraints.anchor = GridBagConstraints.WEST;
            text.add(name, constraints); cell.add(text, BorderLayout.CENTER);
            return cell;
        }
    }

    private static final class DateCopyRenderer implements TableCellRenderer {
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            String[] lines = (value == null ? "" : value.toString()).split("\n", 2);
            JPanel cell = new JPanel(new GridBagLayout()); cell.setBackground(AdminUi.CARD);
            cell.setBorder(new EmptyBorder(0, 16, 0, 8));
            JPanel text = new JPanel(new GridLayout(2, 1, 0, 2)); text.setOpaque(false);
            JLabel date = new JLabel(lines[0]); date.setFont(AdminUi.font(12)); date.setForeground(AdminUi.TEXT);
            JLabel time = new JLabel(lines.length > 1 ? lines[1] : ""); time.setFont(AdminUi.font(10)); time.setForeground(AdminUi.MUTED);
            text.add(date); text.add(time);
            GridBagConstraints constraints = new GridBagConstraints(); constraints.weightx = 1; constraints.anchor = GridBagConstraints.WEST;
            cell.add(text, constraints); return cell;
        }
    }

    private static final class DetailButtonRenderer implements TableCellRenderer {
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            JPanel cell = new JPanel(new GridBagLayout()); cell.setBackground(AdminUi.CARD);
            JButton button = AdminUi.smallButton("Chi tiết"); button.setPreferredSize(new Dimension(114, 36));
            cell.add(button); return cell;
        }
    }

    private static final class MemberNameRenderer implements TableCellRenderer {
        private static final String[] INITIALS = {"AN", "TB", "LC", "PD"};
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            JPanel cell = new JPanel(new BorderLayout(12, 0)); cell.setBackground(AdminUi.CARD);
            cell.setBorder(new EmptyBorder(0, 16, 0, 8));
            cell.add(new AdminUi.Avatar(INITIALS[row], 32), BorderLayout.WEST);
            JLabel name = new JLabel(value == null ? "" : value.toString()); name.setFont(AdminUi.bold(12)); name.setForeground(AdminUi.TEXT);
            cell.add(name, BorderLayout.CENTER); return cell;
        }
    }

    private static final class RoleRenderer implements TableCellRenderer {
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            String text = value == null ? "" : value.toString();
            boolean admin = "Admin".equals(text);
            JPanel cell = new JPanel(new GridBagLayout()); cell.setBackground(AdminUi.CARD);
            AdminUi.RoundedPanel pill = new AdminUi.RoundedPanel(6, admin ? AdminUi.PRIMARY_SOFT : AdminUi.DISABLED_BG, null);
            pill.setLayout(new BorderLayout()); pill.setPreferredSize(new Dimension(114, 26));
            JLabel label = new JLabel(text, SwingConstants.CENTER); label.setFont(AdminUi.bold(11));
            label.setForeground(admin ? AdminUi.ACCENT : AdminUi.MUTED); pill.add(label);
            cell.add(pill); return cell;
        }
    }
}
