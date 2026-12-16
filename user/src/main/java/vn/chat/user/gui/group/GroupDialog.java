package vn.chat.user.gui.group;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.GroupRole;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.GroupBUS;
import vn.chat.user.bus.GroupBUS.Candidate;
import vn.chat.user.bus.GroupBUS.GroupInfo;
import vn.chat.user.bus.GroupBUS.Member;
import vn.chat.user.gui.UserDesignAssets;
import vn.chat.user.gui.chat.ChatStyles;
import vn.chat.user.gui.chat.ChatTasks;
import java.util.function.Supplier;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongConsumer;

/** U11 dùng cùng Page trong vùng chat hoặc dialog tương thích với đường mở cũ. */
public class GroupDialog extends JDialog {
    public GroupDialog(JFrame parent, User currentUser) {
        super(parent, "Tạo nhóm", true);
        setContentPane(createPage(currentUser, this::dispose, id -> dispose()));
        setSize(650, 700);
        setLocationRelativeTo(parent);
    }

    public static Page createPage(User user, Runnable back, LongConsumer created) {
        return new Page(user, null, back, created, () -> {});
    }

    public static Page managePage(User user, long groupId, Runnable back, Runnable changed) {
        return new Page(user, groupId, back, id -> {}, changed);
    }

    public static final class Page extends JPanel {
        private final GroupBUS bus = new GroupBUS();
        private final long actorId;
        private final Long groupId;
        private final Runnable back;
        private final LongConsumer created;
        private final Runnable changed;
        private final JPanel heading = ChatStyles.panel(new BorderLayout(0, 16), ChatStyles.WHITE);
        private final JPanel body = new BodyPanel();
        private final JLabel feedback = ChatStyles.label("", 12, false, ChatStyles.GREEN);
        private final JTextField memberSearch = new JTextField();
        private final JPanel memberRows = vertical();
        private GroupInfo info;
        private String tab = "INFO";
        private boolean adminsOnly;
        private String memberQuery = "";

        private final JTextField groupName = new JTextField();
        private final JTextField username = new JTextField();
        private final Map<Long, Candidate> selected = new LinkedHashMap<>();
        private final JPanel selectedRows = ChatStyles.panel(new GridLayout(0, 2, 12, 8), ChatStyles.WHITE);
        private final JPanel candidateSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        private final JLabel selectedCount = ChatStyles.label("Thành viên (1)", 13, true, ChatStyles.TEXT);
        private final JLabel nameError = ChatStyles.label("", 11, false, ChatStyles.ERROR);
        private final JLabel memberError = ChatStyles.label("", 11, false, ChatStyles.ERROR);
        private final JToggleButton encrypted = securityToggle();
        private final JButton create = button("Tạo nhóm", true);
        private Candidate creator;
        private int lifecycle;
        private boolean fetching,creating;
        private boolean renderPending;
        private String pendingStatus="";
        private int candidateGeneration;
        private JPanel leaveRequests;
        private int leaveVersion;
        private record Mutation(Supplier<Runnable> capture,Runnable success) implements Runnable {public void run(){capture.get().run();success.run();}}
        private Runnable change(Supplier<Runnable> capture,Runnable success){return new Mutation(capture,success);}
        @Override public void removeNotify(){lifecycle++;fetching=false;super.removeNotify();}

        private Page(User user, Long groupId, Runnable back, LongConsumer created, Runnable changed) {
            setName("U11Content");groupName.setName("groupName");username.setName("groupUsername");create.setName("groupCreate");encrypted.setName("groupEncrypted");encrypted.setEnabled(!bus.isRemote()||vn.chat.user.net.ClientRuntime.e2eeGuiEnabled());
            actorId = user == null || user.getId() == null ? -1 : user.getId();
            this.groupId = groupId;
            this.back = back;
            this.created = created;
            this.changed = changed;
            setLayout(new BorderLayout());
            setBackground(ChatStyles.WHITE);
            heading.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, ChatStyles.LINE),
                    BorderFactory.createEmptyBorder(24, 28, 16, 28)));
            add(heading, BorderLayout.NORTH);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            body.setBackground(ChatStyles.WHITE);
            body.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
            JScrollPane scroll = new JScrollPane(body) {
                @Override public Dimension getMinimumSize() { return new Dimension(0, 0); }
            };
            scroll.setBorder(null);
            scroll.setBackground(ChatStyles.WHITE);
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.getVerticalScrollBar().setUnitIncrement(20);
            scroll.getViewport().setBackground(ChatStyles.WHITE);
            add(scroll, BorderLayout.CENTER);
            memberSearch.setFont(AppFont.body());
            memberSearch.setPreferredSize(new Dimension(0, 42));
            ChatStyles.styleSearchField(memberSearch);
            memberSearch.putClientProperty("JTextField.placeholderText", "Tìm tên hoặc username");
            memberSearch.getDocument().addDocumentListener(onChange(() -> {
                memberQuery = memberSearch.getText();
                renderMemberRows();
            }));
            if (groupId == null) buildCreate(); else refreshView("");
        }

        public boolean isCreating() { return groupId == null; }
        public Long getGroupId() { return groupId; }
        public void showStatus(String message) { if (groupId != null) refreshView(message); }
        public void showMembers() { if (groupId != null) { tab = "MEMBERS"; refreshView(""); } }

        /** Làm mới snapshot; giữ form tạo nhóm đang nhập. */
        public void refreshIfChanged() {
            if (groupId == null) return;
            if(bus.isRemote()){refreshRemote("",false);return;}
            try {
                GroupInfo latest = bus.getGroup(groupId, actorId);
                if (!latest.equals(info)) refreshView("");
            } catch (IllegalArgumentException | IllegalStateException exception) {
                showUnavailable(exception.getMessage());
            }
        }

        private void buildHeading(String title, String role) {
            heading.removeAll();
            JButton goBack = ChatStyles.link("Về trò chuyện");
            goBack.setIcon(UserDesignAssets.icon("u11-back"));
            goBack.setIconTextGap(6);
            goBack.setFont(AppFont.bold(12));
            goBack.setBackground(ChatStyles.WHITE);
            goBack.addActionListener(event -> back.run());
            JPanel backRow = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
            backRow.add(goBack);
            heading.add(backRow, BorderLayout.NORTH);
            JPanel titleRow = ChatStyles.panel(new BorderLayout(10, 0), ChatStyles.WHITE);
            titleRow.add(ChatStyles.label(title, 24, true, ChatStyles.TEXT), BorderLayout.CENTER);
            if (role != null) titleRow.add(centered(badge(role, ChatStyles.SOFT, 134)), BorderLayout.EAST);
            heading.add(titleRow, BorderLayout.CENTER);
            heading.revalidate();
            heading.repaint();
        }

        private void buildCreate() {
            buildHeading("Tạo nhóm mới", null);
            try { creator = bus.getCreator(actorId); }
            catch (IllegalStateException exception) { showUnavailable(exception.getMessage()); return; }
            body.removeAll();
            JPanel nameBlock = vertical();
            nameBlock.add(ChatStyles.label("Tên nhóm", 12, true, ChatStyles.TEXT));
            nameBlock.add(Box.createVerticalStrut(8));
            configureField(groupName, "Nhập tên nhóm");
            nameBlock.add(groupName);
            nameBlock.add(nameError);
            addBlock(nameBlock, 28);
            JPanel searchBlock = vertical();
            searchBlock.add(ChatStyles.label("Tìm người bằng username", 12, true, ChatStyles.TEXT));
            searchBlock.add(Box.createVerticalStrut(8));
            searchBlock.add(usernameRow(() -> searchCandidate(false)));
            searchBlock.add(Box.createVerticalStrut(12));
            candidateSlot.setPreferredSize(new Dimension(0, 58));
            searchBlock.add(candidateSlot);
            addBlock(searchBlock, 24);
            JPanel members = vertical();
            members.add(selectedCount);
            members.add(Box.createVerticalStrut(12));
            members.add(selectedRows);
            members.add(memberError);
            addBlock(members, 30);
            body.add(divider());
            body.add(Box.createVerticalStrut(22));
            JPanel security = ChatStyles.panel(new BorderLayout(12, 8), ChatStyles.WHITE);
            JLabel securityTitle = ChatStyles.label("Mã hóa đầu cuối (E2EE)", 14, true, ChatStyles.TEXT);
            securityTitle.setIcon(UserDesignAssets.icon("u11-shield-config"));
            securityTitle.setIconTextGap(12);
            security.add(securityTitle, BorderLayout.CENTER);
            encrypted.addActionListener(event -> encrypted.setToolTipText("Mã hóa đầu cuối: " + (encrypted.isSelected() ? "Bật" : "Tắt")));
            security.add(encrypted, BorderLayout.EAST);
            security.add(indentedDescription("Chọn cấu hình cho nhóm trước khi tạo."), BorderLayout.SOUTH);
            addBlock(security, 16);
            body.add(ChatStyles.label(bus.isRemote()?"Tin nhắn chỉ dành cho thành viên của nhóm. Tối đa 6 người.":"V1 chỉ có cờ mẫu, không phải E2EE.", 11, false, ChatStyles.MUTED));
            JPanel buttons = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 12, 0), ChatStyles.WHITE);
            JButton cancel = button("Hủy", false);
            cancel.setPreferredSize(new Dimension(110, 36));
            cancel.addActionListener(event -> back.run());
            create.setPreferredSize(new Dimension(170, 36));
            create.addActionListener(event -> {
                if(bus.isRemote()){String name=groupName.getText();List<Long> ids=List.copyOf(selected.keySet());boolean secure=encrypted.isSelected();creating=true;updateCreateState();int epoch=lifecycle;ChatTasks.run(()->bus.createGroup(name,actorId,ids,secure).getId(),id->{if(epoch!=lifecycle)return;creating=false;created.accept(id);},error->{if(epoch!=lifecycle)return;creating=false;updateCreateState();nameError.setText(ChatTasks.message(error));});return;}
                try {
                    long id = bus.createGroup(groupName.getText(), actorId, List.copyOf(selected.keySet()), encrypted.isSelected()).getId();
                    created.accept(id);
                } catch (IllegalArgumentException | IllegalStateException exception) { alert(exception.getMessage()); }
            });
            buttons.add(cancel); buttons.add(create);
            buttons.setBorder(BorderFactory.createEmptyBorder(16, 28, 14, 28));
            add(buttons, BorderLayout.SOUTH);
            groupName.getDocument().addDocumentListener(onChange(this::updateCreateState));
            redrawSelected();
            updateCreateState();
        }

        private void updateCreateState() {
            String value = groupName.getText().trim();
            boolean hasName = !value.isBlank();
            boolean lengthValid = value.codePointCount(0, value.length()) <= 150;
            create.setEnabled(!creating && hasName && lengthValid && !selected.isEmpty());
            nameError.setText(!lengthValid ? "Tên nhóm tối đa 150 ký tự." : !hasName && !selected.isEmpty() ? "Vui lòng nhập tên nhóm." : "");
            memberError.setText(hasName && selected.isEmpty() ? "Chọn ít nhất một thành viên khác ngoài bạn." : "");
            body.revalidate();
        }

        private JPanel usernameRow(Runnable searchAction) {
            ChatStyles.RoundedPanel row = new ChatStyles.RoundedPanel(new BorderLayout(8, 0), ChatStyles.WHITE, true);
            row.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 6));
            username.setFont(AppFont.body());
            username.setBorder(BorderFactory.createEmptyBorder());
            username.putClientProperty("JTextField.placeholderText", "Nhập username");
            JButton search = button("Tìm kiếm", false);
            search.setPreferredSize(new Dimension(122, 34));
            search.addActionListener(event -> searchAction.run());
            for (var listener : username.getActionListeners()) username.removeActionListener(listener);
            username.addActionListener(event -> searchAction.run());
            row.add(username, BorderLayout.CENTER); row.add(search, BorderLayout.EAST);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            return row;
        }

        private void searchCandidate(boolean adding) {
            String query=username.getText();int epoch=lifecycle;int request=++candidateGeneration;candidateSlot.removeAll();
            if(bus.isRemote()){ChatTasks.run(()->bus.findCandidate(actorId,adding?groupId:null,query),candidate->{if(epoch==lifecycle&&request==candidateGeneration)renderCandidate(adding,candidate);},error->{if(epoch!=lifecycle||request!=candidateGeneration)return;candidateSlot.add(ChatStyles.text(ChatTasks.message(error),ChatStyles.ERROR));candidateSlot.revalidate();candidateSlot.repaint();});return;}
            try{renderCandidate(adding,bus.findCandidate(actorId,adding?groupId:null,query));}catch(RuntimeException e){candidateSlot.add(ChatStyles.text(e.getMessage(),ChatStyles.ERROR));candidateSlot.revalidate();}
        }
        private void renderCandidate(boolean adding,Candidate candidate){
            candidateSlot.removeAll();
            try {
                JPanel row = person(candidate.id(), candidate.name(), "@" + candidate.username(), null);
                JButton pick = button(adding ? "Thêm" : selected.containsKey(candidate.id()) ? "Đã chọn" : "Chọn", adding);
                pick.setEnabled(adding || !selected.containsKey(candidate.id()));
                pick.setPreferredSize(new Dimension(118, 36));
                pick.addActionListener(event -> {
                    if (adding) {
                        if(bus.isRemote()){pick.setEnabled(false);int epoch=lifecycle;ChatTasks.run(()->bus.addMember(groupId,actorId,candidate.id()),ok->{if(epoch!=lifecycle)return;if(SwingUtilities.getWindowAncestor(candidateSlot) instanceof JDialog d)d.dispose();committed("Đã thêm "+candidate.name()+" vào nhóm.");},error->{if(epoch!=lifecycle)return;pick.setEnabled(true);alert(ChatTasks.message(error));});return;}
                        try {
                            bus.addMember(groupId, actorId, candidate.id());
                            if (SwingUtilities.getWindowAncestor(candidateSlot) instanceof JDialog dialog) dialog.dispose();
                            committed("Đã thêm " + candidate.name() + " vào nhóm.");
                        } catch (IllegalArgumentException | IllegalStateException exception) { alert(exception.getMessage()); }
                    } else {
                        selected.put(candidate.id(), candidate);
                        redrawSelected();
                        pick.setText("Đã chọn"); pick.setEnabled(false);
                    }
                });
                row.add(pick, BorderLayout.EAST);
                candidateSlot.add(row, BorderLayout.CENTER);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                candidateSlot.add(ChatStyles.text(exception.getMessage(), ChatStyles.ERROR), BorderLayout.CENTER);
            }
            candidateSlot.revalidate(); candidateSlot.repaint();
        }

        private void redrawSelected() {
            selectedRows.removeAll();
            selectedRows.add(selectedCard(creator, true));
            for (Candidate candidate : selected.values()) selectedRows.add(selectedCard(candidate, false));
            selectedCount.setText("Thành viên (" + (selected.size() + 1) + ")");
            selectedRows.revalidate(); selectedRows.repaint();
            updateCreateState();
        }

        private JPanel selectedCard(Candidate candidate, boolean self) {
            JPanel row = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 8, 0), ChatStyles.WHITE);
            row.add(new ChatStyles.Avatar(candidate.name(), 32, !self));
            row.add(ChatStyles.label(self ? "Bạn" : candidate.name(), 12, true, ChatStyles.TEXT));
            if (self) row.add(badge("Admin", ChatStyles.SOFT, 68));
            else {
                JButton remove = ChatStyles.iconButton("close", 22, 28, "Bỏ chọn " + candidate.name(), ChatStyles.WHITE);
                remove.addActionListener(event -> { selected.remove(candidate.id()); redrawSelected(); });
                row.add(remove);
            }
            return row;
        }

        private void refreshView(String status) {
            if(bus.isRemote()){refreshRemote(status,true);return;}
            try {
                if(!bus.isRemote())info = bus.getGroup(groupId, actorId);
            } catch (IllegalArgumentException | IllegalStateException exception) { showUnavailable(exception.getMessage()); return; }
            renderView(status);
        }

        private void renderView(String status){
            buildHeading("Quản lý nhóm", info.admin() ? "Quản trị viên" : "Thành viên");
            body.removeAll();
            JPanel summary = ChatStyles.panel(new BorderLayout(16, 0), ChatStyles.WHITE);
            summary.add(new ChatStyles.Avatar(info.name(), 54, true), BorderLayout.WEST);
            JPanel title = vertical();
            title.add(ChatStyles.label(info.name(), 20, true, ChatStyles.TEXT));
            title.add(Box.createVerticalStrut(8));
            title.add(ChatStyles.label(info.members().size() + " thành viên", 12, false, ChatStyles.MUTED));
            summary.add(title, BorderLayout.CENTER);
            JLabel security = ChatStyles.label("E2EE · " + (info.encrypted() ? "Bật" : "Tắt"), 11, true,
                    info.encrypted() ? ChatStyles.GREEN : ChatStyles.MUTED);
            security.setIcon(UserDesignAssets.icon(info.encrypted() ? "u11-shield-status" : "u11-lock"));
            security.setIconTextGap(8);
            summary.add(security, BorderLayout.EAST);
            addBlock(summary, 28);
            JPanel tabs = ChatStyles.panel(new BorderLayout(16, 0), ChatStyles.WHITE);
            JPanel choices = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
            addTab(choices, tabButton("Thông tin", "INFO"), 0, 1);
            addTab(choices, tabButton("Thành viên (" + info.members().size() + ")", "MEMBERS"), 1, 1.3);
            addTab(choices, tabButton("Bảo mật", "SECURITY"), 2, 1);
            tabs.add(choices, BorderLayout.CENTER);
            tabs.add(centered(badge(info.adminCount() + "/3 admin",
                    info.adminCount() >= 3 ? new Color(0xFEF3F2) : ChatStyles.SOFT, 118,
                    info.adminCount() >= 3 ? ChatStyles.ERROR : ChatStyles.ACCENT)), BorderLayout.EAST);
            addBlock(tabs, 28);
            feedback.setText(status);
            feedback.setVisible(!status.isEmpty());
            addBlock(feedback, status.isEmpty() ? 0 : 10);
            leaveRequests=null;
            if(bus.isRemote()&&info.encrypted()){
                leaveRequests=ChatStyles.panel(new BorderLayout(0,8),ChatStyles.WHITE);leaveRequests.setName("groupLeaveRequests");leaveRequests.setVisible(false);addBlock(leaveRequests,12);loadLeaveRequests();
            }
            if ("MEMBERS".equals(tab)) buildMembers();
            else if ("SECURITY".equals(tab)) buildSecurity();
            else buildInfo();
            body.revalidate(); body.repaint();
        }

        private JButton tabButton(String text, String target) {
            JButton button = button(text, false);
            button.putClientProperty("chat.flat", true);
            button.setBorder(BorderFactory.createEmptyBorder(8, 3, 8, 3));
            button.setFont(AppFont.bold(12));
            button.setPreferredSize(new Dimension("MEMBERS".equals(target) ? 144 : 112, 34));
            button.setMinimumSize(new Dimension(0, 34));
            button.setBackground(tab.equals(target) ? ChatStyles.SOFT : ChatStyles.WHITE);
            button.setForeground(tab.equals(target) ? ChatStyles.ACCENT : ChatStyles.MUTED);
            button.addActionListener(event -> { tab = target; refreshView(""); });
            return button;
        }

        private void addTab(JPanel row, JButton button, int index, double weight) {
            GridBagConstraints constraints = new GridBagConstraints();
            constraints.gridx = index; constraints.gridy = 0;
            constraints.weightx = weight; constraints.fill = GridBagConstraints.BOTH;
            constraints.insets = new Insets(0, 0, 0, index < 2 ? 12 : 0);
            row.add(button, constraints);
        }

        private void buildInfo() {
            JPanel name = ChatStyles.panel(new BorderLayout(12, 8), ChatStyles.WHITE);
            JPanel labels = vertical();
            labels.add(ChatStyles.label("Tên nhóm", 12, false, ChatStyles.MUTED));
            labels.add(Box.createVerticalStrut(10));
            labels.add(ChatStyles.label(info.name(), 18, true, ChatStyles.TEXT));
            name.add(labels, BorderLayout.CENTER);
            if (info.admin()) {
                JButton rename = button("Đổi tên", false);
                rename.setPreferredSize(new Dimension(112, 36));
                rename.addActionListener(event -> showRename());
                name.add(centered(rename), BorderLayout.EAST);
            }
            addBlock(name, 24); body.add(divider()); body.add(Box.createVerticalStrut(20));
            body.add(ChatStyles.label("Thành viên", 14, true, ChatStyles.TEXT));
            body.add(Box.createVerticalStrut(16));
            JPanel members = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
            JPanel avatars = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
            info.members().stream().limit(4).forEach(member -> {
                avatars.add(new ChatStyles.Avatar(member.name(), 32, true));
                avatars.add(Box.createHorizontalStrut(8));
            });
            members.add(avatars, BorderLayout.CENTER);
            JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), ChatStyles.WHITE);
            JButton all = button("Xem tất cả", false);
            all.setPreferredSize(new Dimension(124, 36));
            all.addActionListener(event -> { tab = "MEMBERS"; refreshView(""); });
            actions.add(all);
            if (info.admin()) { actions.add(Box.createHorizontalStrut(10)); actions.add(addButton()); }
            members.add(actions, BorderLayout.EAST);
            addBlock(members, 12);
            addBlock(ChatStyles.label(info.adminCount() + "/3 quản trị viên", 12, false, ChatStyles.MUTED), 24);
            body.add(divider()); body.add(Box.createVerticalStrut(22));
            JPanel security = ChatStyles.panel(new BorderLayout(12, 10), ChatStyles.WHITE);
            JLabel label = ChatStyles.label("Mã hóa đầu cuối (E2EE)", 14, true, ChatStyles.TEXT);
            label.setIcon(UserDesignAssets.icon("u11-shield")); label.setIconTextGap(12);
            security.add(label, BorderLayout.CENTER);
            JButton details = button("Chi tiết", false);
            details.setPreferredSize(new Dimension(112, 36));
            details.addActionListener(event -> { tab = "SECURITY"; refreshView(""); });
            security.add(centered(details), BorderLayout.EAST);
            security.add(indentedDescription("Mã hóa đầu cuối của nhóm đang " + (info.encrypted() ? "bật." : "tắt.")), BorderLayout.SOUTH);
            addBlock(security, 22); body.add(divider()); body.add(Box.createVerticalStrut(20));
            JButton leave = button("Rời nhóm", false);
            leave.setBackground(new Color(0xFEF3F2)); leave.setForeground(ChatStyles.ERROR);
            leave.setPreferredSize(new Dimension(128, 36));
            leave.addActionListener(event -> showLeave());
            JPanel row = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
            row.add(leave);
            addBlock(row, 0);
        }

        private void buildMembers() {
            addBlock(memberSearch, 12);
            JPanel tools = ChatStyles.panel(new BorderLayout(8, 0), ChatStyles.WHITE);
            JPanel filters = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
            JButton all = ChatStyles.link("Tất cả (" + info.members().size() + ")");
            JButton admins = ChatStyles.link("Quản trị viên (" + info.adminCount() + "/3)");
            for (JButton filter : new JButton[]{all, admins}) {
                filter.setPreferredSize(new Dimension(140, 36));
                filter.setFont(AppFont.bold(12));
                filter.setHorizontalAlignment(SwingConstants.LEFT);
            }
            all.setForeground(adminsOnly ? ChatStyles.MUTED : ChatStyles.ACCENT);
            admins.setForeground(adminsOnly ? ChatStyles.ACCENT : ChatStyles.MUTED);
            all.addActionListener(event -> { adminsOnly = false; refreshView(""); });
            admins.addActionListener(event -> { adminsOnly = true; refreshView(""); });
            filters.add(all); filters.add(admins);
            tools.add(filters, BorderLayout.CENTER);
            if (info.admin()) tools.add(addButton(), BorderLayout.EAST);
            addBlock(tools, 8);
            renderMemberRows();
            addBlock(memberRows, 0);
        }

        private void renderMemberRows() {
            if (info == null) return;
            memberRows.removeAll();
            String query = memberQuery.trim().toLowerCase(Locale.ROOT);
            for (Member member : info.members()) {
                if (adminsOnly && member.role() != GroupRole.ADMIN) continue;
                if (!(member.name() + " " + member.username()).toLowerCase(Locale.ROOT).contains(query)) continue;
                JPanel row = person(member.id(), member.name() + (member.id() == actorId ? " (Bạn)" : ""),
                        "@" + member.username() + (member.status() == AccountStatus.LOCKED ? " · Không khả dụng" : ""), member.role());
                JPanel actions = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
                if (member.role() == GroupRole.ADMIN) actions.add(centered(badge("Admin", ChatStyles.SOFT, 70)), BorderLayout.WEST);
                if (info.admin()) {
                    JButton more = ChatStyles.iconButton("u11-more", 34, 34, "Tùy chọn " + member.name(), ChatStyles.WHITE);
                    more.setName("groupMemberMore_"+member.id());
                    more.putClientProperty("chat.flat", false);
                    more.putClientProperty("chat.disabledFill", ChatStyles.WHITE);
                    if (member.id() != actorId && member.role() == GroupRole.ADMIN) {
                        more.setEnabled(false);
                        more.setToolTipText("Không thể gỡ quyền hoặc xóa một admin khác.");
                    }
                    more.addActionListener(event -> memberMenu(more, member));
                    actions.add(centered(more), BorderLayout.EAST);
                }
                row.add(actions, BorderLayout.EAST);
                row.setBorder(new javax.swing.border.AbstractBorder() {
                    @Override public Insets getBorderInsets(Component component) { return new Insets(9, 4, 9, 4); }
                    @Override public Insets getBorderInsets(Component component, Insets insets) {
                        insets.set(9, 4, 9, 4); return insets;
                    }
                    @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
                        graphics.setColor(ChatStyles.LINE); graphics.drawLine(x + 54, y + height - 1, x + width, y + height - 1);
                    }
                });
                memberRows.add(fullWidth(row, 54));
            }
            if (memberRows.getComponentCount() == 0) memberRows.add(ChatStyles.label("Không có thành viên phù hợp.", 12, false, ChatStyles.MUTED));
            memberRows.revalidate(); memberRows.repaint();
        }

        private JPanel person(long id, String name, String subtitle, GroupRole role) {
            JPanel row = ChatStyles.panel(new BorderLayout(14, 0), ChatStyles.WHITE);
            row.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
            row.add(new ChatStyles.Avatar(name, 36, true), BorderLayout.WEST);
            JPanel text = vertical();
            text.add(ChatStyles.label(name, 12, true, ChatStyles.TEXT));
            text.add(Box.createVerticalStrut(5));
            text.add(ChatStyles.label(subtitle, 11, false, ChatStyles.MUTED));
            row.add(text, BorderLayout.CENTER);
            return row;
        }

        private void memberMenu(JButton source, Member member) {
            JPopupMenu menu = ChatStyles.groupPopup();
            if (member.id() == actorId) {
                item(menu, "Tự gỡ quyền admin", "u11-admin", () -> {
                    if (info.adminCount() == 1) {
                        confirm("Bạn là admin cuối cùng", "Cần chuyển quyền cho một thành viên ACTIVE trước khi tự gỡ.",
                                "Chuyển quyền", false, () -> SwingUtilities.invokeLater(() -> showSuccessor(false)));
                    } else confirm("Tự gỡ quyền admin?", "Bạn vẫn ở trong nhóm với vai trò thành viên.", "Tự gỡ quyền", true,
                            change(()->()->bus.removeOwnAdmin(groupId,actorId),()->committed("Đã tự gỡ quyền admin.")));
                }, false);
                item(menu, "Chuyển quyền admin", "u11-admin", () -> showSuccessor(false), false);
                item(menu, "Rời nhóm", "u11-leave", this::showLeave, true);
            } else {
                JMenuItem assign = item(menu, "Gán làm admin", "u11-admin", () -> showAssign(member), false);
                assign.setEnabled(member.status() == AccountStatus.ACTIVE);
                item(menu, "Xóa khỏi nhóm", "u11-remove-member", () -> confirm("Xóa thành viên?",
                        "Xóa " + member.name() + " khỏi nhóm? Lịch sử của các thành viên khác được giữ nguyên.", "Xóa thành viên", true,
                        change(()->()->bus.removeMember(groupId,actorId,member.id()),()->committed("Đã xóa thành viên khỏi nhóm."))), true);
            }
            ChatStyles.showGroupPopup(menu, source);
        }

        private void showAssign(Member member) {
            try {
                if(!bus.isRemote())info = bus.getGroup(groupId, actorId);
                if (info.adminCount() >= 3) {
                    JTextArea detail = ChatStyles.text("Bạn không thể gán thêm quản trị viên.\nGỡ quyền một admin trước khi gán người mới.", ChatStyles.MUTED);
                    detail.putClientProperty("u11.icon", "u11-members-modal");
                    detail.putClientProperty("u11.singleAction", true);
                    detail.putClientProperty("u11.minimumHeight", 318);
                    modal("Nhóm đã có đủ 3 admin", detail, "Đã hiểu", false, () -> {});
                    return;
                }
                confirm("Gán làm quản trị viên?", member.name() + " sẽ được quyền quản lý nhóm. Nhóm có tối đa 3 admin.",
                        "Gán admin", false,
                        change(()->()->bus.assignAdmin(groupId,actorId,member.id()),()->committed("Đã gán quyền admin.")));
            } catch (IllegalArgumentException | IllegalStateException exception) { alert(exception.getMessage()); }
        }

        private JMenuItem item(JPopupMenu menu, String title, String asset, Runnable action, boolean danger) {
            return ChatStyles.groupMenuItem(menu, title, asset, danger, action);
        }

        private void buildSecurity() {
            ChatStyles.RoundedPanel card = new ChatStyles.RoundedPanel(new BorderLayout(16, 14), ChatStyles.CANVAS, true);
            card.setBorder(BorderFactory.createEmptyBorder(20, 18, 20, 18));
            JLabel title = ChatStyles.label("Mã hóa đầu cuối (E2EE)", 16, true, ChatStyles.TEXT);
            title.setIcon(UserDesignAssets.icon(info.encrypted() ? "u11-shield-on" : "u11-shield-off")); title.setIconTextGap(12);
            card.add(title, BorderLayout.CENTER);
            card.add(badge(info.encrypted() ? "Đang bật" : "Đang tắt", info.encrypted() ? new Color(0xEFF7F2) : ChatStyles.SOFT, 104), BorderLayout.EAST);
            card.add(ChatStyles.text(info.encrypted()?"Chỉ thành viên có quyền mới đọc được tin nhắn. Khi thêm hoặc xóa thành viên, ứng dụng tự cập nhật bảo mật. Thành viên mới không được cấp tin nhắn trước lúc tham gia.":"Nhóm này không sử dụng mã hóa đầu cuối. Chọn mã hóa đầu cuối khi tạo nhóm mới nếu cần.", ChatStyles.MUTED), BorderLayout.SOUTH);
            addBlock(card, 28);
            addBlock(ChatStyles.label("Quyền quản lý", 14, true, ChatStyles.TEXT), 16);
            addBlock(ChatStyles.text("Chỉ admin được đổi tên, thêm người, gán quyền và xóa thành viên.\nMột nhóm có tối đa 3 quản trị viên. Admin cuối phải chuyển quyền trước khi rời nhóm.", ChatStyles.MUTED), 36);
            JButton backInfo = button("Về thông tin nhóm", false);
            backInfo.addActionListener(event -> { tab = "INFO"; refreshView(""); });
            JPanel row = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
            row.add(backInfo); addBlock(row, 0);
        }

        private JButton addButton() {
            JButton add = button("Thêm người", true);
            add.setPreferredSize(new Dimension(128, 36));
            add.addActionListener(event -> showAdd());
            return add;
        }

        private void showRename() {
            JTextField name = new JTextField(info.name());
            configureField(name, "Nhập tên nhóm");
            JPanel fields = vertical();
            fields.add(ChatStyles.label("Tên nhóm mới", 12, true, ChatStyles.TEXT));
            fields.add(Box.createVerticalStrut(8)); fields.add(name);
            modal("Đổi tên nhóm", fields, "Lưu thay đổi", false,
                    change(()->{String value=name.getText();return ()->bus.renameGroup(groupId,actorId,value);},()->committed("Đã đổi tên nhóm.")));
        }

        private void showAdd() {
            candidateSlot.removeAll(); username.setText("");
            JPanel fields = vertical();
            fields.add(ChatStyles.label("Tìm người bằng username", 12, true, ChatStyles.TEXT));
            fields.add(Box.createVerticalStrut(8)); fields.add(usernameRow(() -> searchCandidate(true)));
            fields.add(Box.createVerticalStrut(16));
            candidateSlot.setPreferredSize(new Dimension(0, 64)); fields.add(candidateSlot);
            modal("Thêm thành viên", fields, null, false, () -> {});
        }

        private void showLeave() {
            try {
                if(!bus.isRemote())info = bus.getGroup(groupId, actorId);
                if (info.members().size() == 1) { alert("Bạn là thành viên cuối cùng. Không thể rời nhóm về 0 người."); return; }
                if (info.admin() && info.adminCount() == 1) { showSuccessor(true); return; }
                confirm("Rời nhóm " + info.name() + "?", "Bạn sẽ không còn xem hoặc gửi tin trong nhóm sau khi rời.",
                        "Rời nhóm", true, change(()->()->bus.leaveGroup(groupId,actorId,null),()->{back.run();changed.run();}));
            } catch (IllegalArgumentException | IllegalStateException exception) { alert(exception.getMessage()); }
        }

        private void showSuccessor(boolean leaving) {
            try {
                if(!bus.isRemote())info = bus.getGroup(groupId, actorId);
                List<Member> candidates = bus.isRemote()?info.members().stream().filter(m->m.id()!=actorId&&m.role()==GroupRole.MEMBER&&m.status()==AccountStatus.ACTIVE).toList():bus.getSuccessors(groupId, actorId);
                if (candidates.isEmpty()) { alert("Chưa có thành viên ACTIVE hợp lệ để tiếp quản. Nhóm được giữ nguyên."); return; }
                JPanel fields = vertical();
                fields.putClientProperty("u11.icon", leaving ? "u11-warning" : "u11-shield-config");
                fields.putClientProperty("u11.minimumHeight", leaving ? 404 : 488);
                fields.add(ChatStyles.text(leaving ? "Bạn là admin cuối của nhóm.\nChọn một thành viên làm admin trước khi rời."
                        : "Người được chọn sẽ nhận quyền admin thay bạn.\nBạn sẽ là thành viên thường và vẫn ở trong nhóm.", ChatStyles.MUTED));
                fields.add(Box.createVerticalStrut(14));
                JTextField search = new JTextField();
                if (!leaving) {
                    configureField(search, "Tìm tên hoặc username");
                    ChatStyles.styleSearchField(search);
                    fields.add(search); fields.add(Box.createVerticalStrut(16));
                }
                ButtonGroup choice = new ButtonGroup();
                final long[] target = {-1};
                Map<Long, JRadioButton> radios = new LinkedHashMap<>();
                for (Member member : candidates) {
                    JRadioButton radio = successorChoice(member, !leaving);
                    radio.setName("groupSuccessor_"+member.id());
                    radio.addActionListener(event -> target[0] = member.id());
                    choice.add(radio); radios.put(member.id(), radio);
                }
                JPanel choices = vertical();
                Runnable filter = () -> {
                    choices.removeAll();
                    String query = search.getText().trim().toLowerCase(Locale.ROOT);
                    boolean selectionVisible = false;
                    for (Member member : candidates) {
                        if (!(member.name() + " " + member.username()).toLowerCase(Locale.ROOT).contains(query)) continue;
                        JRadioButton radio = radios.get(member.id());
                        choices.add(radio); choices.add(Box.createVerticalStrut(6));
                        if (target[0] == member.id()) selectionVisible = true;
                    }
                    if (!selectionVisible) { choice.clearSelection(); target[0] = -1; }
                    if (choices.getComponentCount() == 0)
                        choices.add(ChatStyles.label("Không có thành viên phù hợp.", 12, false, ChatStyles.MUTED));
                    choices.revalidate(); choices.repaint();
                };
                search.getDocument().addDocumentListener(onChange(filter));
                filter.run();
                fields.add(choices);
                if (!leaving) {
                    JLabel count = ChatStyles.label("Tổng admin sau chuyển vẫn là " + info.adminCount() + "/3.", 12, false, ChatStyles.MUTED);
                    count.setBorder(BorderFactory.createEmptyBorder(80, 0, 0, 0));
                    fields.add(count);
                }
                modal(leaving ? "Chọn admin tiếp quản" : "Chuyển quyền admin", fields,
                        leaving ? "Gán admin và rời" : "Tiếp tục", leaving, leaving ? change(()->{long id=target[0];if(id<0)throw new IllegalArgumentException("Vui lòng chọn người tiếp quản.");return ()->bus.leaveGroup(groupId,actorId,id);},()->{back.run();changed.run();}) : () -> {
                            if (target[0] < 0) throw new IllegalArgumentException("Vui lòng chọn người tiếp quản.");
                            SwingUtilities.invokeLater(() -> confirm("Chuyển quyền admin?",
                                    "Bạn sẽ trở thành thành viên và người được chọn nhận quyền admin.", "Chuyển quyền", false,
                                    change(()->{long id=target[0];return ()->bus.transferAdmin(groupId,actorId,id);},()->committed("Đã chuyển quyền admin."))));
                        });
            } catch (IllegalArgumentException | IllegalStateException exception) { alert(exception.getMessage()); }
        }

        private void refreshRemote(String status,boolean force){
            if (fetching) {if(force){renderPending=true;pendingStatus=status;}return;}
            fetching = true;
            int epoch = lifecycle;
            ChatTasks.run(() -> bus.getGroup(groupId, actorId), latest -> {
                if (epoch != lifecycle) return;
                fetching = false;
                boolean redraw=force||renderPending||!latest.equals(info);String message=renderPending?pendingStatus:status;renderPending=false;
                if (redraw) { info = latest; renderView(message); }else loadLeaveRequests();
            }, error -> {
                if (epoch != lifecycle) return;
                fetching = false;
                info = null; // A later successful refresh must rebuild the unavailable view.
                showUnavailable(ChatTasks.message(error));
            });
        }

        private void committed(String message) { refreshView(message); changed.run(); }
        private void loadLeaveRequests(){
            if(leaveRequests==null||info==null||!info.encrypted())return;
            JPanel slot=leaveRequests;int version=++leaveVersion,epoch=lifecycle;var members=info.members();
            ChatTasks.run(()->bus.pendingGroupLeaves(groupId,actorId),users->{
                if(epoch!=lifecycle||version!=leaveVersion||slot!=leaveRequests)return;
                slot.removeAll();slot.putClientProperty("requestCount",users.size());slot.setVisible(!users.isEmpty());
                if(!users.isEmpty()){
                    slot.add(ChatStyles.label("Yêu cầu rời nhóm",14,true,ChatStyles.TEXT),BorderLayout.NORTH);JPanel rows=vertical();
                    for(long user:users){String name=members.stream().filter(m->m.id()==user).map(Member::name).findFirst().orElse("Thành viên #"+user);
                        JPanel row=ChatStyles.panel(new BorderLayout(12,6),ChatStyles.SOFT);row.setBorder(BorderFactory.createEmptyBorder(10,12,10,12));row.add(ChatStyles.label(name+" muốn rời nhóm",12,false,ChatStyles.TEXT));
                        JButton approve=button("Xác nhận",false);approve.setName("groupApproveLeave_"+user);approve.addActionListener(e->confirm("Xác nhận rời nhóm?","Cho "+name+" rời nhóm? Sau khi xác nhận, người này không nhận được tin nhắn mới. Nếu được chọn tiếp quản, bạn sẽ trở thành quản trị viên.","Xác nhận",false,change(()->()->bus.approveGroupLeave(groupId,actorId,user),()->committed("Đã xác nhận rời nhóm và cập nhật bảo mật."))));row.add(approve,BorderLayout.EAST);rows.add(row);rows.add(Box.createVerticalStrut(6));
                    }slot.add(rows);
                }slot.revalidate();slot.repaint();
            },error->{if(epoch!=lifecycle||version!=leaveVersion||slot!=leaveRequests)return;slot.removeAll();slot.setVisible(true);slot.add(ChatStyles.label("Không tải được yêu cầu rời nhóm.",12,false,ChatStyles.ERROR));JButton retry=button("Thử lại",false);retry.addActionListener(e->loadLeaveRequests());slot.add(retry,BorderLayout.EAST);slot.revalidate();});
        }

        private void confirm(String title, String detail, String action, boolean danger, Runnable mutation) {
            modal(title, ChatStyles.text(detail, ChatStyles.MUTED), action, danger, mutation);
        }

        private void alert(String message) { modal("Thông báo", ChatStyles.text(message, ChatStyles.MUTED), null, false, () -> {}); }

        private void modal(String title, JComponent fields, String action, boolean danger, Runnable mutation) {
            Window owner = SwingUtilities.getWindowAncestor(this);
            JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setUndecorated(true); dialog.setBackground(new Color(0, 0, 0, 0));
            ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new BorderLayout(0, 22), ChatStyles.WHITE, true, 32);
            panel.setBorder(BorderFactory.createEmptyBorder(26, 28, 24, 28));
            JPanel top = ChatStyles.panel(new BorderLayout(14, 0), ChatStyles.WHITE);
            JLabel label = ChatStyles.label(title, 21, true, ChatStyles.TEXT);
            String titleIcon = fields.getClientProperty("u11.icon") instanceof String icon ? icon : danger ? "u11-warning" : null;
            if (titleIcon != null) { label.setIcon(UserDesignAssets.icon(titleIcon)); label.setIconTextGap(12); }
            top.add(label, BorderLayout.CENTER);
            JButton close = ChatStyles.iconButton("close", 22, 22, "Đóng", ChatStyles.WHITE);
            close.addActionListener(event -> dialog.dispose());
            top.add(close, BorderLayout.EAST); panel.add(top, BorderLayout.NORTH);
            JScrollPane content = new JScrollPane(fields);
            content.setBorder(null); content.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            content.setBackground(ChatStyles.WHITE);
            content.getViewport().setBackground(ChatStyles.WHITE);
            content.getVerticalScrollBar().setUnitIncrement(20);
            panel.add(content, BorderLayout.CENTER);
            JPanel bottom = ChatStyles.panel(new BorderLayout(0, 12), ChatStyles.WHITE);
            JTextArea error = ChatStyles.text("", ChatStyles.ERROR);
            error.setRows(2); error.setVisible(false); bottom.add(error, BorderLayout.NORTH);
            JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 12, 0), ChatStyles.WHITE);
            JButton cancel = button(action == null ? "Đóng" : "Hủy", false);
            cancel.setPreferredSize(new Dimension(110, 36)); cancel.addActionListener(event -> dialog.dispose());
            if (!Boolean.TRUE.equals(fields.getClientProperty("u11.singleAction"))) actions.add(cancel);
            if (action != null) {
                JButton submit = button(action, !danger);
                submit.setPreferredSize(new Dimension(170, 36));
                if (danger) { submit.setForeground(ChatStyles.ERROR); submit.setBackground(new Color(0xFEF3F2)); }
                submit.addActionListener(event -> {
                    try {
                        if(bus.isRemote()&&mutation instanceof Mutation m){Runnable work=m.capture().get();submit.setEnabled(false);cancel.setEnabled(false);close.setEnabled(false);int epoch=lifecycle;ChatTasks.run(()->{work.run();return true;},ok->{if(epoch==lifecycle&&dialog.isDisplayable()){m.success().run();dialog.dispose();}},failure->{if(epoch!=lifecycle||!dialog.isDisplayable())return;if(failure instanceof vn.chat.user.net.RemoteChatData.PendingGroupLeave){dialog.dispose();committed(failure.getMessage());return;}submit.setEnabled(true);cancel.setEnabled(true);close.setEnabled(true);error.setText(ChatTasks.message(failure));error.setVisible(true);bottom.revalidate();});return;}
                        mutation.run(); dialog.dispose(); }
                    catch (IllegalArgumentException | IllegalStateException exception) {
                        error.setText(exception.getMessage());
                        error.setVisible(true); bottom.revalidate();
                    }
                });
                actions.add(submit);
            }
            bottom.add(actions, BorderLayout.SOUTH); panel.add(bottom, BorderLayout.SOUTH);
            dialog.setContentPane(panel);
            dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            int width = owner == null ? 620 : Math.min(660, Math.max(480, owner.getWidth() - 100));
            int minimumHeight = fields.getClientProperty("u11.minimumHeight") instanceof Integer minimum ? minimum : 300;
            int height = Math.min(560, Math.max(minimumHeight, fields.getPreferredSize().height + 190));
            dialog.setSize(width, height); dialog.setLocationRelativeTo(owner);
            JRootPane root = owner instanceof RootPaneContainer container ? container.getRootPane() : null;
            Component oldGlass = root == null ? null : root.getGlassPane();
            boolean oldVisible = oldGlass != null && oldGlass.isVisible();
            if (root != null) {
                JComponent shade = new JComponent() {
                    @Override protected void paintComponent(Graphics graphics) {
                        graphics.setColor(new Color(48, 37, 31, 55));
                        graphics.fillRect(0, 44, getWidth(), Math.max(0, getHeight() - 44));
                    }
                };
                root.setGlassPane(shade); shade.setVisible(true);
            }
            try { dialog.setVisible(true); }
            finally { if (root != null && oldGlass != null) { root.setGlassPane(oldGlass); oldGlass.setVisible(oldVisible); } }
        }

        private void showUnavailable(String message) {
            buildHeading("Quản lý nhóm", null);
            body.removeAll();
            body.add(ChatStyles.text(message, ChatStyles.ERROR));
            body.revalidate(); body.repaint();
        }

        private static JPanel vertical() {
            JPanel panel = new ContentPanel();
            panel.setBackground(ChatStyles.WHITE);
            panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
            panel.setAlignmentX(Component.LEFT_ALIGNMENT);
            return panel;
        }

        private void addBlock(JComponent component, int gap) {
            JPanel row = new JPanel(new BorderLayout()) {
                @Override public Dimension getMaximumSize() {
                    return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
                }
            };
            row.setBackground(ChatStyles.WHITE);
            row.add(component, BorderLayout.CENTER);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.add(row);
            if (gap > 0) body.add(Box.createVerticalStrut(gap));
        }

        private static JPanel fullWidth(JComponent component, int height) {
            JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
            row.add(component, BorderLayout.CENTER);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.setPreferredSize(new Dimension(0, height));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
            return row;
        }

        private static class ContentPanel extends JPanel implements Scrollable {
            ContentPanel() { setBackground(ChatStyles.WHITE); }
            @Override protected void addImpl(Component component, Object constraints, int index) {
                if (component instanceof JComponent child) child.setAlignmentX(Component.LEFT_ALIGNMENT);
                super.addImpl(component, constraints, index);
            }
            public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            public boolean getScrollableTracksViewportWidth() { return true; }
            public boolean getScrollableTracksViewportHeight() { return false; }
            public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 20; }
            public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
                return Math.max(20, visible.height - 20);
            }
        }

        private static final class BodyPanel extends ContentPanel {
            public Dimension getPreferredScrollableViewportSize() { return new Dimension(624, 570); }
        }

        private static JComponent divider() {
            JPanel line = ChatStyles.panel(null, ChatStyles.LINE);
            line.setPreferredSize(new Dimension(0, 1)); line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
            line.setAlignmentX(Component.LEFT_ALIGNMENT); return line;
        }

        private static JPanel badge(String text, Color background, int width) {
            return badge(text, background, width, ChatStyles.ACCENT);
        }

        private static JPanel badge(String text, Color background, int width, Color foreground) {
            ChatStyles.RoundedPanel badge = new ChatStyles.RoundedPanel(new BorderLayout(), background, false);
            badge.setPreferredSize(new Dimension(width, 24));
            JLabel label = ChatStyles.label(text, 11, true, foreground); label.setHorizontalAlignment(SwingConstants.CENTER);
            badge.add(label, BorderLayout.CENTER);
            return badge;
        }

        private static JPanel centered(JComponent component) {
            JPanel panel = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
            panel.add(component);
            return panel;
        }

        private static JButton button(String text, boolean primary) {
            JButton button = ChatStyles.button(text, primary);
            if (!primary) button.setForeground(ChatStyles.TEXT);
            return button;
        }

        private static JLabel indentedDescription(String text) {
            JLabel label = ChatStyles.label(text, 12, false, ChatStyles.MUTED);
            label.setBorder(BorderFactory.createEmptyBorder(0, 34, 0, 0));
            return label;
        }

        private static JRadioButton successorChoice(Member member, boolean withUsername) {
            int avatarSize = withUsername ? 32 : 28;
            ChatStyles.Avatar avatar = new ChatStyles.Avatar(member.name(), avatarSize, true);
            avatar.setSize(avatarSize, avatarSize);
            JRadioButton radio = new JRadioButton(member.name()) {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(isSelected() ? ChatStyles.SOFT : ChatStyles.WHITE);
                    g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                    g.setColor(hasFocus() ? ChatStyles.ACCENT : ChatStyles.LINE);
                    g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                    Graphics avatarGraphics = g.create(12, (getHeight() - avatarSize) / 2, avatarSize, avatarSize);
                    avatar.paint(avatarGraphics); avatarGraphics.dispose();
                    g.setFont(AppFont.bold(12)); g.setColor(ChatStyles.TEXT);
                    FontMetrics metrics = g.getFontMetrics();
                    String name = getText();
                    int available = Math.max(0, getWidth() - 104);
                    if (metrics.stringWidth(name) > available) {
                        while (!name.isEmpty() && metrics.stringWidth(name + "…") > available)
                            name = name.substring(0, name.offsetByCodePoints(name.length(), -1));
                        name += "…";
                    }
                    int baseline = withUsername ? getHeight() / 2 - 3 : (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
                    g.drawString(name, 56, baseline);
                    if (withUsername) {
                        g.setFont(AppFont.regular(11)); g.setColor(ChatStyles.MUTED);
                        String username = "@" + member.username();
                        while (!username.isEmpty() && g.getFontMetrics().stringWidth(username) > available)
                            username = username.substring(0, username.offsetByCodePoints(username.length(), -1));
                        g.drawString(username, 56, baseline + 17);
                    }
                    int x = getWidth() - 32, y = (getHeight() - 16) / 2;
                    g.setColor(ChatStyles.WHITE); g.fillOval(x, y, 16, 16);
                    g.setColor(isSelected() ? ChatStyles.ACCENT : ChatStyles.LINE); g.drawOval(x, y, 16, 16);
                    if (isSelected()) { g.setColor(ChatStyles.ACCENT); g.fillOval(x + 4, y + 4, 8, 8); }
                    g.dispose();
                }
            };
            radio.setOpaque(false); radio.setContentAreaFilled(false); radio.setBorderPainted(false);
            int height = withUsername ? 48 : 46;
            radio.setPreferredSize(new Dimension(0, height));
            radio.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
            radio.setMinimumSize(new Dimension(0, height));
            radio.setToolTipText("@" + member.username());
            radio.getAccessibleContext().setAccessibleName(member.name() + ", @" + member.username());
            radio.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            return radio;
        }

        private static JToggleButton securityToggle() {
            JToggleButton toggle = new JToggleButton() {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int x = (getWidth() - 40) / 2, y = (getHeight() - 22) / 2;
                    g.setColor(isSelected() ? ChatStyles.PEACH : new Color(0xD8D0CA));
                    g.fillRoundRect(x, y, 40, 22, 22, 22);
                    g.setColor(ChatStyles.WHITE);
                    g.fillOval(x + (isSelected() ? 21 : 3), y + 3, 16, 16);
                    if (hasFocus()) {
                        g.setColor(ChatStyles.ACCENT);
                        g.drawRoundRect(x - 2, y - 2, 44, 26, 24, 24);
                    }
                    g.dispose();
                }
            };
            toggle.setPreferredSize(new Dimension(44, 30));
            toggle.setContentAreaFilled(false); toggle.setBorderPainted(false);
            toggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            toggle.setToolTipText("Mã hóa đầu cuối: Tắt");
            toggle.getAccessibleContext().setAccessibleName("Chọn mã hóa đầu cuối khi tạo nhóm");
            return toggle;
        }

        private static void configureField(JTextField field, String hint) {
            field.setFont(AppFont.body());
            field.setAlignmentX(Component.LEFT_ALIGNMENT);
            field.putClientProperty("JTextField.placeholderText", hint);
            field.putClientProperty("FlatLaf.style", "arc: 8; focusWidth: 0; borderColor: #E7DED8; focusedBorderColor: #93451F");
            field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            field.setPreferredSize(new Dimension(0, 42));
        }

        private static DocumentListener onChange(Runnable action) {
            return new DocumentListener() {
                public void insertUpdate(DocumentEvent event) { action.run(); }
                public void removeUpdate(DocumentEvent event) { action.run(); }
                public void changedUpdate(DocumentEvent event) { action.run(); }
            };
        }
    }
}
