package vn.chat.admin.gui.groupmanagement;

import vn.chat.admin.bus.AdminGroupBUS;
import vn.chat.admin.bus.AdminGroupBUS.GroupMember;
import vn.chat.admin.bus.AdminGroupBUS.GroupSort;
import vn.chat.admin.bus.AdminGroupBUS.GroupSummary;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.model.Conversation;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình A03 - Quản lý nhóm (ADM-03), dựng theo Figma ChatMe Quản trị.
 * Danh sách nhóm lọc theo tên, sắp xếp theo tên / thời gian tạo; trang chi tiết có hai tab
 * "Thành viên" và "Admin". Dữ liệu lấy từ {@link AdminGroupBUS}.
 * Phân công: [TV2] Phụ trách chính
 */
public class GroupListPanel extends JPanel {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] GROUP_COLUMNS = {"Tên nhóm", "Ngày tạo", "Thành viên", "Admin", ""};
    private static final String[] MEMBER_COLUMNS = {"Họ tên", "Username", "Vai trò"};

    private final AdminGroupBUS groupBUS = new AdminGroupBUS();
    private final CardLayout pages = new CardLayout();
    private long listRequest,memberRequest,lifecycle;

    // Trang danh sách
    private JTextField txtSearch;
    private JComboBox<GroupSort> cboSort;
    private AdminUi.DateField dateFrom, dateTo;
    private final JLabel lblCount = AdminUi.sectionLabel("");
    private final DefaultTableModel groupModel = readOnlyModel(GROUP_COLUMNS);
    private JTable groupTable;
    private JScrollPane groupScroll;
    private JPanel groupEmpty;
    private List<GroupSummary> groups = new ArrayList<>();

    // Trang chi tiết
    private Conversation currentGroup;
    private final JLabel lblGroupName = new JLabel();
    private final JLabel lblCreated = AdminUi.mutedLabel("");
    private final JLabel lblMemberCount = AdminUi.mutedLabel("");
    private final AdminUi.TabBar detailTabs;
    private JTextField txtMemberSearch;
    private final DefaultTableModel memberModel = readOnlyModel(MEMBER_COLUMNS);
    private JScrollPane memberScroll;
    private JTable memberTable;
    private JPanel memberEmpty;

    public GroupListPanel() {
        setLayout(pages);
        setBackground(AdminUi.BG);
        detailTabs = new AdminUi.TabBar(new String[]{"Thành viên (0)", "Admin (0)"}, index -> loadMembers());
        detailTabs.setLayout(new GridLayout(1, 2, 8, 0));
        add(buildList(), "LIST");
        add(buildDetail(), "DETAIL");
        loadGroups();
        pages.show(this, "LIST");
    }

    // ===================== Trang danh sách =====================

    private JPanel page() {
        JPanel page = AdminUi.page();
        page.setBorder(new EmptyBorder(32, 24, 20, 24));
        return page;
    }

    private JPanel buildList() {
        JPanel page = page();
        JPanel content = column();
        content.add(fixed(AdminUi.header("Quản lý nhóm", this::loadGroups), 42));
        content.add(Box.createVerticalStrut(50));
        content.add(fixed(filterCard(), 142));
        content.add(Box.createVerticalStrut(20));
        content.add(fixed(groupTableCard(), 342));
        content.add(Box.createVerticalGlue());
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    private JPanel filterCard() {
        AdminUi.RoundedPanel card = AdminUi.card(new GridBagLayout());
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints constraints = new GridBagConstraints();
        txtSearch = AdminUi.searchField("Tìm theo tên nhóm");
        txtSearch.addActionListener(e -> loadGroups());
        dateFrom = new AdminUi.DateField();
        dateTo = new AdminUi.DateField();
        dateFrom.setName("groupDateFrom");dateTo.setName("groupDateTo");
        JButton apply = AdminUi.primaryButton("Áp dụng");
        apply.addActionListener(e -> loadGroups());
        JPanel row = AdminUi.filterRow(new Component[]{txtSearch,dateFrom,dateTo,apply},
                new int[]{240,144,144,144},new int[]{16,16,16},
                new String[]{"Tên nhóm","Từ ngày","Đến ngày",null});
        constraints.gridx=0;constraints.gridy=0;constraints.weightx=1;
        constraints.fill=GridBagConstraints.HORIZONTAL;
        card.add(row,constraints);
        JButton reset = AdminUi.secondaryButton("Đặt lại");
        reset.setPreferredSize(new Dimension(120, 36));
        reset.addActionListener(e -> {
            txtSearch.setText("");
            dateFrom.setDate(null);dateTo.setDate(null);
            cboSort.setSelectedItem(GroupSort.CREATED_NEWEST);
            loadGroups();
        });

        JPanel lower = new JPanel(new BorderLayout());
        lower.setOpaque(false);
        JPanel sort = new JPanel(new BorderLayout(18, 0)); sort.setOpaque(false);
        sort.add(AdminUi.mutedLabel("Sắp xếp:"), BorderLayout.WEST);
        cboSort = AdminUi.combo(GroupSort.values());
        cboSort.setPreferredSize(new Dimension(270, 36));
        cboSort.addActionListener(e -> loadGroups());
        sort.add(cboSort, BorderLayout.CENTER);
        lower.add(sort, BorderLayout.WEST);
        lblCount.setFont(AdminUi.bold(12));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT,12,0));right.setOpaque(false);
        right.add(lblCount);right.add(reset);lower.add(right, BorderLayout.EAST);
        constraints.gridy = 1; constraints.gridx = 0; constraints.gridwidth = 3;
        constraints.weightx = 1; constraints.insets = new Insets(12, 0, 0, 0);
        card.add(lower, constraints);
        return card;
    }

    private JPanel groupTableCard() {
        groupTable = table(groupModel, 50);
        groupTable.getColumnModel().getColumn(0).setCellRenderer(new GroupNameRenderer());
        groupTable.getColumnModel().getColumn(1).setCellRenderer(new DateCopyRenderer());
        groupTable.getColumnModel().getColumn(2).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        groupTable.getColumnModel().getColumn(3).setCellRenderer(new AdminUi.TextRenderer(true, SwingConstants.CENTER, AdminUi.TEXT));
        groupTable.getColumnModel().getColumn(4).setCellRenderer(new DetailButtonRenderer());
        AdminUi.setHeaderAlignment(groupTable, 2, SwingConstants.CENTER);
        AdminUi.setHeaderAlignment(groupTable, 3, SwingConstants.CENTER);
        AdminUi.setColumnWidth(groupTable, 0, 318, false);
        AdminUi.setColumnWidth(groupTable, 1, 104, false);
        AdminUi.setColumnWidth(groupTable, 2, 90, true);
        AdminUi.setColumnWidth(groupTable, 3, 90, true);
        AdminUi.setColumnWidth(groupTable, 4, 140, true);
        groupTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                int row = groupTable.rowAtPoint(event.getPoint());
                if (row < 0 || row >= groups.size()) return;
                if (groupTable.columnAtPoint(event.getPoint()) == 4 || event.getClickCount() == 2) {
                    openDetail(groups.get(row).getGroup());
                }
            }
        });
        groupTable.addMouseMotionListener(new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent event) {
                boolean onButton = groupTable.columnAtPoint(event.getPoint()) == 4
                        && groupTable.rowAtPoint(event.getPoint()) >= 0;
                groupTable.setCursor(Cursor.getPredefinedCursor(onButton ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
        groupScroll = tableScroll(groupTable);
        groupEmpty = AdminUi.emptyState(LineIcon.Kind.USERS, "Chưa có nhóm");
        groupEmpty.setBorder(new EmptyBorder(26, 0, 0, 0));
        return tableCard(groupScroll);
    }

    /** ADM-03.01 - 03.02: đọc lại danh sách theo ô tìm kiếm và kiểu sắp xếp. */
    private void loadGroups() {
        if (cboSort == null) return;
        final LocalDate from,to;
        try {
            from=dateFrom.getDate();to=dateTo.getDate();
            AdminGroupBUS.validateDateRange(from,to);
        } catch(IllegalArgumentException error) {
            listRequest++;
            AdminUi.showError(this,error.getMessage());return;
        }
        if(groupBUS.isRemote()){
            String query=txtSearch.getText();GroupSort sort=(GroupSort)cboSort.getSelectedItem();
            long request=++listRequest,epoch=lifecycle;memberRequest++;
            groups=List.of();groupModel.setRowCount(0);lblCount.setText("Đang tải nhóm…");lblCount.setToolTipText(null);
            background(()->groupBUS.searchGroups(query,from,to,sort),result->{
                if(request!=listRequest||epoch!=lifecycle||!isDisplayable()||!groupBUS.currentSession())return;
                groups=result;renderGroups();
            },error->{if(request==listRequest&&epoch==lifecycle&&isDisplayable()){lblCount.setText("Lỗi tải nhóm");lblCount.setToolTipText(error.getMessage());}});
            return;
        }
        groups = groupBUS.searchGroups(txtSearch.getText(), from,to,(GroupSort) cboSort.getSelectedItem());
        renderGroups();
    }

    private void renderGroups(){
        groupModel.setRowCount(0);
        for (GroupSummary s : groups) {
            Conversation g = s.getGroup();
            groupModel.addRow(new Object[]{g.getName(), dateTime(g.getCreatedAt()),
                    String.valueOf(s.getMemberCount()), String.valueOf(s.getAdminCount()), "Chi tiết"});
        }
        lblCount.setText(groups.size() + " nhóm");
        showTableOrEmpty(groupScroll, groupTable, groupEmpty, groups.isEmpty());
    }

    // ===================== Trang chi tiết =====================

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
        back.addActionListener(event -> {
            currentGroup=null;
            loadGroups();
            pages.show(this, "LIST");
        });
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); backRow.setOpaque(false); backRow.add(back);
        title.add(fixed(backRow, 16)); title.add(Box.createVerticalStrut(8));
        JLabel label = new JLabel("Chi tiết nhóm"); label.setFont(AdminUi.bold(26)); label.setForeground(AdminUi.TEXT);
        title.add(fixed(label, 32)); heading.add(title, BorderLayout.CENTER);
        JPanel refresh = AdminUi.header("", () -> {
            if (currentGroup != null) openDetail(currentGroup);
        });
        JPanel refreshSlot = new JPanel(new GridBagLayout()); refreshSlot.setOpaque(false);
        refreshSlot.add(refresh); heading.add(refreshSlot, BorderLayout.EAST);
        content.add(fixed(heading, 56));
        content.add(Box.createVerticalStrut(44));
        content.add(fixed(summary(), 100));
        content.add(Box.createVerticalStrut(16));
        JPanel tabRow = new JPanel(new BorderLayout()); tabRow.setOpaque(false);
        detailTabs.setPreferredSize(new Dimension(360, 40)); tabRow.add(detailTabs, BorderLayout.WEST);
        content.add(fixed(tabRow, 40)); content.add(Box.createVerticalStrut(14));
        txtMemberSearch = AdminUi.searchField("Tìm tên hoặc username");
        txtMemberSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { loadMembers(); }
            @Override public void removeUpdate(DocumentEvent e) { loadMembers(); }
            @Override public void changedUpdate(DocumentEvent e) { loadMembers(); }
        });
        content.add(fixed(txtMemberSearch, 36));
        content.add(Box.createVerticalStrut(16));

        memberTable = table(memberModel, 44);
        memberTable.getColumnModel().getColumn(0).setCellRenderer(new MemberNameRenderer());
        memberTable.getColumnModel().getColumn(1).setCellRenderer(new AdminUi.TextRenderer(false, SwingConstants.LEFT, AdminUi.TEXT));
        memberTable.getColumnModel().getColumn(2).setCellRenderer(new RoleRenderer());
        AdminUi.setColumnWidth(memberTable, 0, 300, false);
        AdminUi.setColumnWidth(memberTable, 1, 290, false);
        AdminUi.setColumnWidth(memberTable, 2, 160, true);
        memberScroll = tableScroll(memberTable);
        memberEmpty = AdminUi.emptyState(LineIcon.Kind.USERS, "Không có thành viên phù hợp");
        memberEmpty.setBorder(new EmptyBorder(16, 0, 0, 0));
        content.add(fixed(tableCard(memberScroll), 260));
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
        lblGroupName.setFont(AdminUi.bold(21)); lblGroupName.setForeground(AdminUi.TEXT);
        labels.add(fixed(lblGroupName, 26)); labels.add(Box.createVerticalStrut(10));
        lblCreated.setFont(AdminUi.font(12)); labels.add(lblCreated);
        card.add(labels, BorderLayout.CENTER);
        JPanel countSlot = new JPanel(new BorderLayout()); countSlot.setOpaque(false);
        lblMemberCount.setFont(AdminUi.font(12));
        countSlot.add(lblMemberCount, BorderLayout.SOUTH); card.add(countSlot, BorderLayout.EAST);
        return card;
    }

    /** Mở trang chi tiết của một nhóm (tab Thành viên). */
    private void openDetail(Conversation group) {
        listRequest++;
        currentGroup = groupBUS.isRemote()?group:groupBUS.getGroup(group.getId()).orElse(group);
        lblGroupName.setText(currentGroup.getName());
        LocalDateTime created = currentGroup.getCreatedAt();
        lblCreated.setText(created == null ? "Ngày tạo: -" : "Ngày tạo: " + created.format(DATE) + " · " + created.format(TIME));
        txtMemberSearch.setText("");
        detailTabs.setSelectedIndex(0);
        loadMembers();
        pages.show(this, "DETAIL");
    }

    /** ADM-03.03 - 03.04: danh sách thành viên hoặc admin theo tab đang chọn, lọc theo ô tìm kiếm. */
    private void loadMembers() {
        if (currentGroup == null) return;
        long id = currentGroup.getId();
        if(groupBUS.isRemote()){
            String query=txtMemberSearch.getText();boolean admins=detailTabs.getSelectedIndex()==1;
            long request=++memberRequest,epoch=lifecycle;memberModel.setRowCount(0);lblMemberCount.setText("Đang tải…");
            background(()->groupBUS.detail(id,query,admins),detail->{
                if(request!=memberRequest||epoch!=lifecycle||currentGroup==null||currentGroup.getId()!=id||!isDisplayable()||!groupBUS.currentSession())return;
                currentGroup=detail.group().getGroup();lblGroupName.setText(currentGroup.getName());
                LocalDateTime created=currentGroup.getCreatedAt();lblCreated.setText(created==null?"Ngày tạo: -":"Ngày tạo: "+created.format(DATE)+" · "+created.format(TIME));
                detailTabs.setLabel(0,"Thành viên ("+detail.group().getMemberCount()+")");
                detailTabs.setLabel(1,"Admin ("+detail.group().getAdminCount()+")");
                lblMemberCount.setText(detail.group().getMemberCount()+" thành viên");lblMemberCount.setToolTipText(null);
                renderMembers(detail.members());
            },error->{if(request==memberRequest&&epoch==lifecycle&&isDisplayable()){lblMemberCount.setText("Lỗi tải thành viên");lblMemberCount.setToolTipText(error.getMessage());}});
            return;
        }
        int memberCount = groupBUS.getMembers(id, "", false).size();
        int adminCount = groupBUS.getMembers(id, "", true).size();
        detailTabs.setLabel(0, "Thành viên (" + memberCount + ")");
        detailTabs.setLabel(1, "Admin (" + adminCount + ")");
        lblMemberCount.setText(memberCount + " thành viên");
        List<GroupMember> members = groupBUS.getMembers(id, txtMemberSearch.getText(), detailTabs.getSelectedIndex() == 1);
        renderMembers(members);
    }

    private void renderMembers(List<GroupMember> members){
        memberModel.setRowCount(0);
        for (GroupMember m : members) {
            memberModel.addRow(new Object[]{m.getUser().getFullName(), m.getUser().getUsername(),
                    m.isAdmin() ? "Admin" : "Thành viên"});
        }
        showTableOrEmpty(memberScroll, memberTable, memberEmpty, members.isEmpty());
    }

    private static <T> void background(java.util.concurrent.Callable<T> work,java.util.function.Consumer<T> success,java.util.function.Consumer<Throwable> failure){
        new SwingWorker<T,Void>(){
            protected T doInBackground()throws Exception{return work.call();}
            protected void done(){try{success.accept(get());}catch(Exception e){failure.accept(e.getCause()==null?e:e.getCause());}}
        }.execute();
    }
    @Override public void addNotify(){super.addNotify();if(groupBUS.isRemote()){if(currentGroup==null)loadGroups();else loadMembers();}}
    @Override public void removeNotify(){lifecycle++;listRequest++;memberRequest++;super.removeNotify();}

    // ===================== Tiện ích =====================

    private static String dateTime(LocalDateTime t) {
        return t == null ? "-" : t.format(DATE) + "\n" + t.format(TIME);
    }

    private static DefaultTableModel readOnlyModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private JTable table(DefaultTableModel model, int rowHeight) {
        JTable table = new JTable(model);
        AdminUi.styleTable(table, rowHeight);
        table.getTableHeader().setPreferredSize(new Dimension(0, 40));
        table.setAutoCreateRowSorter(false);
        table.setRowSelectionAllowed(false);
        table.setColumnSelectionAllowed(false);
        return table;
    }

    private static JScrollPane tableScroll(JTable table) {
        JScrollPane scroll = AdminUi.tableScroll(table);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        return scroll;
    }

    private static JPanel tableCard(JScrollPane scroll) {
        AdminUi.RoundedPanel card = AdminUi.card(new BorderLayout());
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    /** Không có dòng nào thì hiện trạng thái rỗng dưới tiêu đề cột như Figma. */
    private static void showTableOrEmpty(JScrollPane scroll, JTable table, JPanel empty, boolean isEmpty) {
        scroll.setViewportView(isEmpty ? empty : table);
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.revalidate();
        scroll.repaint();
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

    // ===================== Renderer =====================

    private static final class GroupNameRenderer implements TableCellRenderer {
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            JPanel cell = new JPanel(new BorderLayout(10, 0)); cell.setBackground(AdminUi.CARD);
            cell.setBorder(new EmptyBorder(0, 16, 0, 8));
            JPanel tileSlot = new JPanel(new GridBagLayout()); tileSlot.setOpaque(false); tileSlot.add(groupTile(32, 17));
            cell.add(tileSlot, BorderLayout.WEST);
            JTextArea name = new JTextArea(value == null ? "" : value.toString());
            name.setFont(AdminUi.bold(12.5f)); name.setForeground(AdminUi.TEXT);
            name.setLineWrap(true); name.setWrapStyleWord(true);
            name.setEditable(false); name.setOpaque(false); name.setBorder(null);
            // Tên dài xuống tối đa 2 dòng như "Nhóm phát triển ứng dụng / ChatMe" trong Figma
            int width = Math.max(60, table.getColumnModel().getColumn(column).getWidth() - 16 - 8 - 32 - 10);
            name.setSize(new Dimension(width, Short.MAX_VALUE));
            name.setPreferredSize(new Dimension(width, Math.min(name.getPreferredSize().height, 34)));
            JPanel text = new JPanel(new GridBagLayout()); text.setOpaque(false);
            GridBagConstraints constraints = new GridBagConstraints(); constraints.weightx = 1;
            constraints.anchor = GridBagConstraints.WEST; constraints.fill = GridBagConstraints.HORIZONTAL;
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
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int column) {
            String fullName = value == null ? "" : value.toString();
            JPanel cell = new JPanel(new BorderLayout(12, 0)); cell.setBackground(AdminUi.CARD);
            cell.setBorder(new EmptyBorder(0, 16, 0, 8));
            cell.add(new AdminUi.Avatar(AdminUi.initials(fullName), 32), BorderLayout.WEST);
            JLabel name = new JLabel(fullName); name.setFont(AdminUi.bold(12)); name.setForeground(AdminUi.TEXT);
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
