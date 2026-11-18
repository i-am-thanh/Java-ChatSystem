package vn.chat.user.gui.chat;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.enums.MessageStatus;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.bus.ChatBUS.ConversationItem;
import vn.chat.user.bus.ChatBUS.Participant;
import vn.chat.user.bus.ChatBUS.ReceiptDetail;
import vn.chat.user.bus.ChatBUS.SendPermission;
import vn.chat.user.bus.ChatBUS.ThreadMessage;
import vn.chat.user.gui.group.GroupDialog;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.awt.datatransfer.StringSelection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** U09: GUI chỉ gọi ChatBUS; không đọc/ghi MockDatabase hay gọi DAO. */
public class ChatPanel extends JPanel {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final User currentUser;
    private final long viewerId;
    private final ChatBUS chatBUS = new ChatBUS();
    private final Map<Long, String> drafts = new HashMap<>();
    private final DefaultListModel<ConversationItem> conversationModel = new DefaultListModel<>();
    private final JList<ConversationItem> conversationList = new JList<>(conversationModel) {
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
    };
    private final JTextField conversationSearch = new JTextField();
    private final JLabel listEmpty = ChatStyles.label("Chưa có cuộc trò chuyện", 13, false, ChatStyles.MUTED);
    private final JPanel listCards = ChatStyles.panel(new CardLayout(), ChatStyles.WHITE);
    private final JPanel content = ChatStyles.panel(new CardLayout(), ChatStyles.CANVAS);
    private final JPanel header = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
    private final JPanel messages = new MessageListPanel();
    private final JScrollPane messageScroll = new JScrollPane(messages);
    private final JTextArea composer = new JTextArea(1, 20);
    private final JButton send = ChatStyles.iconButton("send", 50, 50, "Gửi tin nhắn", ChatStyles.PEACH);
    private final JButton emoji = ChatStyles.iconButton("emoji", 30, 30, "Chọn biểu cảm", ChatStyles.WHITE);
    private final JButton newest = ChatStyles.button("Có tin mới · Xuống cuối", false);
    private final JPanel newestBar = ChatStyles.panel(new FlowLayout(FlowLayout.CENTER, 0, 4), ChatStyles.CANVAS);
    private final JTextArea notice = ChatStyles.text("", ChatStyles.MUTED);
    private final JButton[] filterButtons = new JButton[3];
    // Chỉ theo dõi mock cùng JVM; không đánh dấu đọc thay cho người nhận khác.
    private final Timer refreshTimer = new Timer(1500, event -> {
        if (isShowing() && isWindowActive()) refresh(false, false);
    });
    private List<ConversationItem> allItems = List.of();
    private List<ThreadMessage> displayedMessages = List.of();
    private ConversationItem renderedHeader;
    private ConversationType filterType;
    private Long selectedId;
    private boolean selecting;
    private boolean refreshing;
    private String sendError = "";

    public ChatPanel(User user) {
        currentUser = user;
        viewerId = user == null || user.getId() == null ? -1 : user.getId();
        initUI();
        refresh(true, false);
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setBackground(ChatStyles.WHITE);
        add(buildConversationList(), BorderLayout.WEST);
        content.add(buildEmptyThread(), "EMPTY");
        content.add(buildThread(), "THREAD");
        add(content, BorderLayout.CENTER);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) refresh(true, false);
        });
    }

    private JPanel buildConversationList() {
        JPanel left = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        left.setPreferredSize(new Dimension(320, 0));
        left.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, ChatStyles.LINE));
        JPanel controls = ChatStyles.panel(null, ChatStyles.WHITE);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.setBorder(BorderFactory.createEmptyBorder(32, 16, 16, 16));
        JPanel title = ChatStyles.panel(new BorderLayout(8, 0), ChatStyles.WHITE);
        title.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        title.add(ChatStyles.label("Trò chuyện", 20, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton open = ChatStyles.iconButton("new-chat", 34, 34, "Mở cuộc trò chuyện", ChatStyles.SOFT);
        open.addActionListener(event -> showNewChatMenu(open));
        open.setEnabled(viewerId > 0);
        title.add(open, BorderLayout.EAST);
        controls.add(title);
        controls.add(Box.createVerticalStrut(22));
        conversationSearch.setFont(AppFont.regular(12));
        conversationSearch.setPreferredSize(new Dimension(288, 38));
        conversationSearch.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        conversationSearch.putClientProperty("JTextField.placeholderText", "Tìm tên hội thoại");
        conversationSearch.putClientProperty("JTextField.showClearButton", true);
        ChatStyles.styleSearchField(conversationSearch);
        conversationSearch.getAccessibleContext().setAccessibleName("Tìm hội thoại theo tên");
        conversationSearch.getDocument().addDocumentListener(onChange(this::filterConversations));
        controls.add(conversationSearch);
        controls.add(Box.createVerticalStrut(14));
        JPanel tabs = ChatStyles.panel(new GridLayout(1, 3, 6, 0), ChatStyles.WHITE);
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        tabs.setPreferredSize(new Dimension(288, 30));
        String[] labels = {"Tất cả", "Cá nhân", "Nhóm"};
        for (int index = 0; index < labels.length; index++) {
            final int tab = index;
            filterButtons[index] = ChatStyles.button(labels[index], false);
            filterButtons[index].setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
            filterButtons[index].setFont(AppFont.regular(11));
            filterButtons[index].putClientProperty("chat.flat", true);
            filterButtons[index].addActionListener(event -> {
                filterType = tab == 0 ? null : tab == 1 ? ConversationType.DIRECT : ConversationType.GROUP;
                filterConversations();
            });
            tabs.add(filterButtons[index]);
        }
        controls.add(tabs);
        left.add(controls, BorderLayout.NORTH);
        conversationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        conversationList.setFixedCellHeight(78);
        conversationList.setFixedCellWidth(303);
        conversationList.setBackground(ChatStyles.WHITE);
        conversationList.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        conversationList.setCellRenderer(new ConversationRenderer());
        conversationList.getAccessibleContext().setAccessibleName("Danh sách cuộc trò chuyện");
        conversationList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !selecting && conversationList.getSelectedValue() != null) {
                selectConversation(conversationList.getSelectedValue().id());
            }
        });
        JScrollPane scroll = new JScrollPane(conversationList);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                Insets insets = conversationList.getInsets();
                int width = Math.max(1, scroll.getViewport().getWidth() - insets.left - insets.right);
                if (conversationList.getFixedCellWidth() != width) conversationList.setFixedCellWidth(width);
            }
        });
        listCards.add(scroll, "LIST");
        listEmpty.setHorizontalAlignment(SwingConstants.CENTER);
        listCards.add(listEmpty, "EMPTY");
        left.add(listCards, BorderLayout.CENTER);
        return left;
    }

    private JPanel buildEmptyThread() {
        JPanel empty = ChatStyles.panel(new GridBagLayout(), ChatStyles.CANVAS);
        JPanel text = ChatStyles.panel(null, ChatStyles.CANVAS);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel symbol = new JLabel(UserDesignAssets.icon("empty-chat"));
        symbol.setAlignmentX(Component.CENTER_ALIGNMENT);
        text.add(symbol);
        text.add(Box.createVerticalStrut(18));
        JLabel title = ChatStyles.label("Chọn một cuộc trò chuyện", 20, true, ChatStyles.TEXT);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        text.add(title);
        text.add(Box.createVerticalStrut(12));
        JLabel hint = ChatStyles.label("Bắt đầu trò chuyện với bạn bè của bạn", 13, false, ChatStyles.MUTED);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        text.add(hint);
        // Đường bắt đầu chat ở nút góc trên danh sách như thiết kế U09.
        empty.add(text, new GridBagConstraints(0, 0, 1, 1, 1, 1,
                GridBagConstraints.CENTER, GridBagConstraints.NONE, new Insets(0, 0, 140, 0), 0, 0));
        return empty;
    }

    private JPanel buildThread() {
        JPanel thread = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        header.setPreferredSize(new Dimension(0, 86));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(22, 16, 22, 16)));
        thread.add(header, BorderLayout.NORTH);
        messages.setBorder(BorderFactory.createEmptyBorder(8, 0, 20, 0));
        messageScroll.setBorder(null);
        messageScroll.getViewport().setBackground(ChatStyles.CANVAS);
        messageScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        messageScroll.getVerticalScrollBar().setUnitIncrement(20);
        messageScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                if (selectedId != null) renderMessages(displayedMessages, isAtEnd());
            }
        });
        JPanel center = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        center.add(messageScroll, BorderLayout.CENTER);
        setNewestVisible(false);
        newestBar.setVisible(false);
        newest.addActionListener(event -> {
            scrollToEnd();
            SwingUtilities.invokeLater(() -> refresh(false, false));
        });
        newestBar.add(newest);
        center.add(newestBar, BorderLayout.SOUTH);
        thread.add(center, BorderLayout.CENTER);
        thread.add(buildComposer(), BorderLayout.SOUTH);
        return thread;
    }

    private JPanel buildComposer() {
        JPanel footer = ChatStyles.panel(new BorderLayout(0, 7), ChatStyles.WHITE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(0, 16, 29, 16)));
        JPanel tools = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
        tools.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        // Giữ đường mở màn hình đã có; chưa tích hợp nghiệp vụ U10/U11/U12 ở mốc U09.
        JButton ai = ChatStyles.link("Gợi ý AI");
        ai.setIcon(UserDesignAssets.icon("ai"));
        ai.setIconTextGap(2);
        ai.setFont(AppFont.bold(10));
        ai.setBackground(ChatStyles.WHITE);
        ai.addActionListener(event -> new LlmAssistDialog(ownerFrame()).setVisible(true));
        tools.add(ai);
        footer.add(tools, BorderLayout.NORTH);
        JPanel input = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
        ChatStyles.RoundedPanel editor = new ChatStyles.RoundedPanel(new BorderLayout(8, 0), ChatStyles.WHITE, true);
        editor.setBorder(BorderFactory.createEmptyBorder(12, 12, 10, 8));
        composer.setFont(AppFont.body());
        composer.setForeground(ChatStyles.TEXT);
        composer.setLineWrap(true);
        composer.setWrapStyleWord(true);
        composer.putClientProperty("JTextArea.placeholderText", "Nhập tin nhắn...");
        composer.getAccessibleContext().setAccessibleName("Soạn tin nhắn. Enter để gửi, Shift Enter để xuống dòng.");
        JScrollPane editorScroll = new JScrollPane(composer);
        editorScroll.setBorder(null);
        editorScroll.setPreferredSize(new Dimension(100, 26));
        editor.add(editorScroll, BorderLayout.CENTER);
        emoji.setFont(AppFont.regular(22));
        emoji.setToolTipText("Chọn biểu cảm");
        emoji.addActionListener(event -> showEmoji());
        editor.add(emoji, BorderLayout.EAST);
        input.add(editor, BorderLayout.CENTER);
        send.setPreferredSize(new Dimension(50, 50));
        send.addActionListener(event -> sendDraft());
        input.add(send, BorderLayout.EAST);
        composer.getDocument().addDocumentListener(onChange(() -> {
            if (selectedId != null) drafts.put(selectedId, composer.getText());
            updateSendPermission();
        }));
        composer.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send-draft");
        composer.getActionMap().put("send-draft", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { sendDraft(); }
        });
        composer.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "new-line");
        composer.getActionMap().put("new-line", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { composer.replaceSelection("\n"); }
        });
        footer.add(input, BorderLayout.CENTER);
        notice.setRows(2);
        notice.setVisible(false);
        notice.setFont(AppFont.small());
        footer.add(notice, BorderLayout.SOUTH);
        return footer;
    }

    private void showNewChatMenu(JButton source) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem direct = new JMenuItem("Chat riêng");
        direct.addActionListener(event -> showDirectPicker());
        menu.add(direct);
        JMenuItem group = new JMenuItem("Tạo nhóm");
        group.addActionListener(event -> {
            if (currentUser != null) new GroupDialog(ownerFrame(), currentUser).setVisible(true);
        });
        menu.add(group);
        menu.show(source, 0, source.getHeight());
    }

    private void showDirectPicker() {
        SendPermission account = chatBUS.getAccountPermission(viewerId);
        if (!account.allowed()) {
            JOptionPane.showMessageDialog(this, account.reason(), "Không thể mở chat", JOptionPane.WARNING_MESSAGE);
            return;
        }
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Bắt đầu chat riêng", Dialog.ModalityType.APPLICATION_MODAL);
        JPanel body = ChatStyles.panel(new BorderLayout(12, 14), ChatStyles.WHITE);
        body.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        body.add(ChatStyles.label("Mở cuộc trò chuyện bằng username", 18, true, ChatStyles.TEXT), BorderLayout.NORTH);
        JPanel center = ChatStyles.panel(new BorderLayout(0, 12), ChatStyles.WHITE);
        JTextField username = new JTextField();
        username.setFont(AppFont.body());
        username.putClientProperty("JTextField.placeholderText", "Nhập username");
        username.setPreferredSize(new Dimension(300, 38));
        username.getAccessibleContext().setAccessibleName("Username người muốn trò chuyện");
        center.add(username, BorderLayout.NORTH);
        DefaultListModel<Participant> contacts = new DefaultListModel<>();
        chatBUS.getDirectContacts(viewerId).forEach(contacts::addElement);
        JList<Participant> friends = new JList<>(contacts);
        friends.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        friends.setFixedCellHeight(54);
        friends.setCellRenderer((list, person, index, selected, focused) -> {
            JPanel row = ChatStyles.panel(new BorderLayout(12, 0), selected ? ChatStyles.SOFT : ChatStyles.WHITE);
            row.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            row.add(new ChatStyles.Avatar(person.name(), 36, false), BorderLayout.WEST);
            JPanel texts = ChatStyles.panel(new GridLayout(2, 1), row.getBackground());
            texts.add(ChatStyles.label(person.name(), 13, true, ChatStyles.TEXT));
            texts.add(ChatStyles.label("@" + person.username(), 11, false, ChatStyles.MUTED));
            row.add(texts, BorderLayout.CENTER);
            String state = person.status() == AccountStatus.ACTIVE ? person.online() ? "Online" : "Offline" : "Không khả dụng";
            row.add(ChatStyles.label(state, 11, false, ChatStyles.MUTED), BorderLayout.EAST);
            return row;
        });
        friends.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && friends.getSelectedValue() != null) username.setText(friends.getSelectedValue().username());
        });
        JScrollPane contactsScroll = new JScrollPane(friends);
        contactsScroll.setBorder(BorderFactory.createLineBorder(ChatStyles.LINE));
        contactsScroll.setPreferredSize(new Dimension(410, 220));
        center.add(contactsScroll, BorderLayout.CENTER);
        center.add(ChatStyles.label(contacts.isEmpty() ? "Chưa có bạn bè. Có thể nhập username của chat cũ."
                : "Chọn một người bạn hoặc nhập username của chat cũ.", 11, false, ChatStyles.MUTED), BorderLayout.SOUTH);
        body.add(center, BorderLayout.CENTER);
        JPanel bottom = ChatStyles.panel(new BorderLayout(0, 8), ChatStyles.WHITE);
        JTextArea error = ChatStyles.text("", ChatStyles.ERROR);
        error.setRows(3);
        bottom.add(error, BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), ChatStyles.WHITE);
        JButton cancel = ChatStyles.button("Hủy", false);
        cancel.addActionListener(event -> dialog.dispose());
        JButton open = ChatStyles.button("Mở trò chuyện", true);
        open.addActionListener(event -> {
            try {
                long id = chatBUS.openDirectConversation(viewerId, username.getText()).getId();
                dialog.dispose();
                filterType = ConversationType.DIRECT;
                conversationSearch.setText("");
                refresh(true, false);
                selectConversation(id);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                error.setText(exception.getMessage());
            }
        });
        actions.add(cancel);
        actions.add(open);
        bottom.add(actions, BorderLayout.SOUTH);
        body.add(bottom, BorderLayout.SOUTH);
        dialog.setContentPane(body);
        dialog.getRootPane().setDefaultButton(open);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void selectConversation(long id) {
        if (Objects.equals(selectedId, id)) return;
        if (selectedId != null) drafts.put(selectedId, composer.getText());
        selectedId = id;
        sendError = "";
        displayedMessages = List.of();
        setNewestVisible(false);
        composer.setText(drafts.getOrDefault(id, ""));
        refresh(true, true);
        composer.requestFocusInWindow();
    }

    private void refresh(boolean force, boolean toEnd) {
        if (refreshing) return;
        refreshing = true;
        try {
            boolean atEnd = isAtEnd();
            if (isShowing() && isWindowActive()) {
                for (var conversation : chatBUS.getConversations(viewerId)) chatBUS.markAsDelivered(conversation.getId(), viewerId);
                if (selectedId != null && (toEnd || atEnd)) chatBUS.markAsRead(selectedId, viewerId);
            }
            List<ConversationItem> updated = chatBUS.getConversationItems(viewerId);
            if (force || !updated.equals(allItems)) {
                allItems = updated;
                filterConversations();
            }
            ConversationItem selected = selectedItem();
            if (selected == null) {
                if (selectedId != null) drafts.put(selectedId, composer.getText());
                selectedId = null;
                renderedHeader = null;
                displayedMessages = List.of();
                ((CardLayout) content.getLayout()).show(content, "EMPTY");
                return;
            }
            ((CardLayout) content.getLayout()).show(content, "THREAD");
            if (!selected.equals(renderedHeader)) {
                renderHeader(selected);
                renderedHeader = selected;
            }
            updateSendPermission();
            List<ThreadMessage> thread = chatBUS.getThread(selected.id(), viewerId);
            if (force || !thread.equals(displayedMessages)) {
                long previousLastId = displayedMessages.isEmpty() ? -1 : displayedMessages.get(displayedMessages.size() - 1).id();
                if (!atEnd && !toEnd && !thread.isEmpty() && thread.get(thread.size() - 1).id() != previousLastId) setNewestVisible(true);
                displayedMessages = thread;
                renderMessages(thread, toEnd || atEnd);
            }
        } finally {
            refreshing = false;
        }
    }

    private void filterConversations() {
        selecting = true;
        try {
            conversationModel.clear();
            String query = conversationSearch.getText().trim().toLowerCase(Locale.ROOT);
            for (ConversationItem item : allItems) {
                if ((filterType == null || item.type() == filterType) && item.title().toLowerCase(Locale.ROOT).contains(query)) conversationModel.addElement(item);
            }
            for (int index = 0; index < conversationModel.size(); index++) {
                if (Objects.equals(selectedId, conversationModel.get(index).id())) conversationList.setSelectedIndex(index);
            }
            for (int index = 0; index < filterButtons.length; index++) {
                boolean active = index == 0 ? filterType == null
                        : index == 1 ? filterType == ConversationType.DIRECT : filterType == ConversationType.GROUP;
                if (filterButtons[index] != null) {
                    filterButtons[index].setBackground(active ? ChatStyles.SOFT : ChatStyles.WHITE);
                    filterButtons[index].setForeground(active ? ChatStyles.ACCENT : ChatStyles.MUTED);
                    filterButtons[index].setFont(active ? AppFont.bold(11) : AppFont.regular(11));
                }
            }
            listEmpty.setText(viewerId <= 0 ? "Vui lòng đăng nhập để trò chuyện."
                    : !chatBUS.getAccountPermission(viewerId).allowed() ? "Tài khoản không khả dụng."
                    : allItems.isEmpty() ? "Chưa có cuộc trò chuyện" : "Không tìm thấy hội thoại");
            ((CardLayout) listCards.getLayout()).show(listCards, conversationModel.isEmpty() ? "EMPTY" : "LIST");
        } finally {
            selecting = false;
        }
    }

    private ConversationItem selectedItem() {
        return selectedId == null ? null : allItems.stream().filter(item -> item.id() == selectedId).findFirst().orElse(null);
    }

    private void renderHeader(ConversationItem item) {
        header.removeAll();
        header.add(new ChatStyles.Avatar(item.title(), 40, item.type() == ConversationType.GROUP), BorderLayout.WEST);
        JPanel texts = ChatStyles.panel(new GridLayout(2, 1, 0, 6), ChatStyles.WHITE);
        texts.add(ChatStyles.label(item.title(), 17, true, ChatStyles.TEXT));
        String detail = item.type() == ConversationType.DIRECT ? item.online() ? "● Đang online" : "Offline"
                : item.memberCount() + " thành viên" + (item.encrypted() ? " · Cờ E2EE: Bật" : " · Cờ E2EE: Tắt");
        texts.add(ChatStyles.label(detail, 11, false, item.online() ? ChatStyles.GREEN : ChatStyles.MUTED));
        header.add(texts, BorderLayout.CENTER);
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), ChatStyles.WHITE);
        actions.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        JButton search = ChatStyles.iconButton("header-search", 34, 30, "Tìm tin nhắn", ChatStyles.WHITE);
        search.addActionListener(event -> new MessageSearchDeletePanel(currentUser).showDialog(ownerFrame()));
        JButton more = ChatStyles.iconButton("more", 30, 30, "Tùy chọn hội thoại", ChatStyles.WHITE);
        more.addActionListener(event -> {
            JPopupMenu menu = new JPopupMenu();
            JMenuItem reload = new JMenuItem("Làm mới");
            reload.addActionListener(action -> refresh(true, false));
            menu.add(reload);
            menu.show(more, 0, more.getHeight());
        });
        actions.add(search);
        actions.add(more);
        header.add(actions, BorderLayout.EAST);
        header.revalidate();
        header.repaint();
    }

    private void updateSendPermission() {
        if (selectedId == null) {
            send.setEnabled(false);
            return;
        }
        SendPermission permission = chatBUS.getSendPermission(selectedId, viewerId);
        composer.setEnabled(permission.allowed());
        emoji.setEnabled(permission.allowed());
        send.setEnabled(permission.allowed() && !composer.getText().isBlank());
        String text = permission.allowed() ? sendError : permission.reason();
        notice.setForeground(permission.allowed() && sendError.isEmpty() ? ChatStyles.MUTED : ChatStyles.ERROR);
        notice.setText(text);
        notice.setVisible(!text.isEmpty());
        notice.getParent().revalidate();
    }

    private void sendDraft() {
        if (selectedId == null || composer.getText().isBlank()) return;
        try {
            if (!chatBUS.sendMessage(selectedId, viewerId, composer.getText())) {
                throw new IllegalStateException("Chưa gửi được tin nhắn. Bản nháp vẫn được giữ; bạn có thể thử lại.");
            }
            sendError = "";
            composer.setText("");
            drafts.remove(selectedId);
            refresh(true, true);
            composer.requestFocusInWindow();
        } catch (IllegalArgumentException | IllegalStateException exception) {
            sendError = exception.getMessage();
            updateSendPermission();
        }
    }

    private void renderMessages(List<ThreadMessage> thread, boolean toEnd) {
        Long renderedConversation = selectedId;
        int oldPosition = messageScroll.getVerticalScrollBar().getValue();
        messages.removeAll();
        if (thread.isEmpty()) {
            JLabel empty = ChatStyles.label("Chưa có tin nhắn. Hãy bắt đầu cuộc trò chuyện!", 13, false, ChatStyles.MUTED);
            empty.setHorizontalAlignment(SwingConstants.CENTER);
            messages.add(Box.createVerticalStrut(60));
            messages.add(fullWidthMessageRow(empty));
        } else {
            LocalDate lastDate = null;
            for (ThreadMessage message : thread) {
                LocalDate date = message.createdAt() == null ? null : message.createdAt().toLocalDate();
                if (!Objects.equals(date, lastDate)) {
                    String dayText = date == null ? "" : (date.equals(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))
                            ? "Hôm nay · " : "") + DATE.format(date);
                    JLabel day = ChatStyles.label(dayText, 11, false, ChatStyles.MUTED);
                    day.setHorizontalAlignment(SwingConstants.CENTER);
                    day.setBorder(BorderFactory.createEmptyBorder(12, 0, 16, 0));
                    messages.add(fullWidthMessageRow(day));
                    lastDate = date;
                }
                messages.add(buildMessage(message));
                messages.add(Box.createVerticalStrut(message.senderId() == viewerId ? 6 : 16));
            }
        }
        messages.add(Box.createVerticalGlue());
        messages.revalidate();
        messages.repaint();
        SwingUtilities.invokeLater(() -> {
            if (!Objects.equals(renderedConversation, selectedId)) return;
            if (toEnd) scrollToEnd();
            else messageScroll.getVerticalScrollBar().setValue(oldPosition);
        });
    }

    /** Các hàng cùng căn trái trong BoxLayout; nội dung tự căn bên trong hàng rộng toàn khung. */
    private JPanel fullWidthMessageRow(Component child) {
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        row.add(child, BorderLayout.CENTER);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private JPanel buildMessage(ThreadMessage message) {
        boolean own = message.senderId() == viewerId;
        ConversationItem selected = selectedItem();
        boolean incomingGroup = !own && selected != null && selected.type() == ConversationType.GROUP;
        int available = messageScroll.getViewport().getWidth();
        int width = Math.max(160, Math.min(own ? 316 : 302, Math.max(available, 300) - 64));
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setBorder(BorderFactory.createEmptyBorder(0, incomingGroup ? 8 : 32, 0, 16));
        JPanel column = ChatStyles.panel(new BorderLayout(0, 5), ChatStyles.CANVAS);
        if (!own && selected != null && selected.type() == ConversationType.GROUP) column.add(ChatStyles.label(message.senderName(), 11, true, ChatStyles.MUTED), BorderLayout.NORTH);
        ChatStyles.RoundedPanel bubble = new ChatStyles.RoundedPanel(new BorderLayout(),
                message.recalled() ? ChatStyles.SOFT : own ? ChatStyles.PEACH : ChatStyles.WHITE, !own);
        bubble.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JTextArea text = ChatStyles.text(message.content(), message.recalled() ? ChatStyles.MUTED : ChatStyles.TEXT);
        if (message.recalled()) text.setFont(AppFont.italic(13));
        text.setFocusable(true);
        JPopupMenu messageMenu = new JPopupMenu();
        JMenuItem copy = new JMenuItem("Sao chép");
        copy.setEnabled(!message.recalled());
        copy.addActionListener(event -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(message.content()), null));
        messageMenu.add(copy);
        if (own) {
            JMenuItem info = new JMenuItem("Thông tin tin nhắn");
            info.addActionListener(event -> showReceipts(message));
            messageMenu.add(info);
        }
        text.setComponentPopupMenu(messageMenu);
        bubble.setComponentPopupMenu(messageMenu);
        text.setSize(new Dimension(width - 24, Integer.MAX_VALUE));
        int height = Math.max(20, text.getPreferredSize().height);
        bubble.add(text, BorderLayout.CENTER);
        bubble.setPreferredSize(new Dimension(width, height + 20));
        column.add(bubble, BorderLayout.CENTER);
        JPanel metadata = ChatStyles.panel(new BorderLayout(0, 0), ChatStyles.CANVAS);
        JLabel time = ChatStyles.label(message.createdAt() == null ? "" : TIME.format(message.createdAt()), 10, false, ChatStyles.MUTED);
        time.setHorizontalAlignment(own ? SwingConstants.RIGHT : SwingConstants.LEFT);
        metadata.add(time, BorderLayout.NORTH);
        if (own) {
            JPanel status = ChatStyles.panel(new GridLayout(0, 1), ChatStyles.CANVAS);
            String detailText = selected != null && selected.type() == ConversationType.DIRECT && message.receipts().size() == 1
                    ? statusText(message.receipts().get(0).status()) : "Thông tin gửi/nhận";
            JButton details = ChatStyles.link(detailText);
            details.setBackground(ChatStyles.CANVAS);
            details.setForeground(ChatStyles.MUTED);
            details.setFont(AppFont.regular(10));
            details.setHorizontalAlignment(SwingConstants.RIGHT);
            details.setToolTipText("Xem trạng thái theo từng người nhận");
            details.addActionListener(event -> showReceipts(message));
            status.add(details);
            metadata.add(status, BorderLayout.CENTER);
        }
        column.add(metadata, BorderLayout.SOUTH);
        if (incomingGroup) {
            JPanel incoming = ChatStyles.panel(new BorderLayout(4, 0), ChatStyles.CANVAS);
            JPanel avatar = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
            avatar.setBorder(BorderFactory.createEmptyBorder(18, 0, 0, 0));
            avatar.add(new ChatStyles.Avatar(message.senderName(), 20, false), BorderLayout.NORTH);
            incoming.add(avatar, BorderLayout.WEST);
            incoming.add(column, BorderLayout.CENTER);
            row.add(incoming, BorderLayout.WEST);
        } else {
            row.add(column, own ? BorderLayout.EAST : BorderLayout.WEST);
        }
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private void showReceipts(ThreadMessage message) {
        if (selectedId == null || !chatBUS.canViewConversation(selectedId, viewerId)) return;
        ThreadMessage latest = chatBUS.getThread(selectedId, viewerId).stream()
                .filter(candidate -> candidate.id() == message.id() && candidate.senderId() == viewerId)
                .findFirst().orElse(null);
        if (latest == null) {
            JOptionPane.showMessageDialog(this, "Tin nhắn không còn hiển thị trong cuộc trò chuyện.");
            refresh(true, false);
            return;
        }
        List<ReceiptDetail> receipts = latest.receipts();
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Thông tin tin nhắn", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));
        ChatStyles.RoundedPanel body = new ChatStyles.RoundedPanel(new BorderLayout(0, 12), ChatStyles.WHITE, true);
        body.setBorder(BorderFactory.createEmptyBorder(18, 24, 20, 24));
        JPanel heading = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        heading.add(ChatStyles.label("Thông tin tin nhắn", 20, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton close = ChatStyles.iconButton("close", 22, 22, "Đóng", ChatStyles.WHITE);
        close.addActionListener(event -> dialog.dispose());
        heading.add(close, BorderLayout.EAST);
        body.add(heading, BorderLayout.NORTH);
        JPanel rows = ChatStyles.panel(new BorderLayout(0, 4), ChatStyles.WHITE);
        ChatStyles.RoundedPanel excerpt = new ChatStyles.RoundedPanel(new BorderLayout(), ChatStyles.CANVAS, false);
        excerpt.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JTextArea preview = ChatStyles.text(latest.content(), ChatStyles.TEXT);
        preview.setRows(2);
        excerpt.add(preview, BorderLayout.CENTER);
        rows.add(excerpt, BorderLayout.NORTH);
        JPanel people = ChatStyles.panel(null, ChatStyles.WHITE);
        people.setLayout(new BoxLayout(people, BoxLayout.Y_AXIS));
        for (ReceiptDetail receipt : receipts) {
            JPanel person = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
            person.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, ChatStyles.LINE),
                    BorderFactory.createEmptyBorder(12, 0, 12, 0)));
            person.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
            person.add(new ChatStyles.Avatar(receipt.name(), 34, false), BorderLayout.WEST);
            JPanel texts = ChatStyles.panel(new GridLayout(2, 1, 0, 5), ChatStyles.WHITE);
            texts.add(ChatStyles.label(receipt.name(), 12, true, ChatStyles.TEXT));
            LocalDateTime stamp = receipt.status() == MessageStatus.READ ? receipt.readAt() : receipt.deliveredAt();
            texts.add(ChatStyles.label(statusText(receipt.status()) + (stamp == null ? "" : " · " + DATE.format(stamp) + " " + TIME.format(stamp)),
                    11, false, receipt.status() == MessageStatus.READ ? ChatStyles.GREEN : ChatStyles.MUTED));
            person.add(texts, BorderLayout.CENTER);
            people.add(person);
        }
        if (receipts.isEmpty()) people.add(ChatStyles.label("Chưa có người nhận để hiển thị.", 13, false, ChatStyles.MUTED));
        people.add(Box.createVerticalGlue());
        JScrollPane peopleScroll = new JScrollPane(people);
        peopleScroll.setBorder(null);
        peopleScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        rows.add(peopleScroll, BorderLayout.CENTER);
        body.add(rows, BorderLayout.CENTER);
        dialog.setContentPane(body);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(448, Math.min(540, 150 + Math.max(1, receipts.size()) * 66));
        dialog.setLocationRelativeTo(messageScroll);
        JFrame frame = ownerFrame();
        Component oldGlass = frame == null ? null : frame.getGlassPane();
        boolean oldGlassVisible = oldGlass != null && oldGlass.isVisible();
        if (frame != null) {
            JComponent shade = new JComponent() {
                @Override protected void paintComponent(Graphics graphics) {
                    graphics.setColor(new Color(48, 37, 31, 55));
                    graphics.fillRect(0, 44, getWidth(), getHeight() - 44);
                }
            };
            frame.setGlassPane(shade);
            shade.setVisible(true);
        }
        try {
            dialog.setVisible(true);
        } finally {
            if (frame != null && oldGlass != null) {
                frame.setGlassPane(oldGlass);
                oldGlass.setVisible(oldGlassVisible);
            }
        }
    }

    private void showEmoji() {
        JPopupMenu menu = new JPopupMenu();
        JPanel choices = ChatStyles.panel(new GridLayout(2, 4, 4, 4), ChatStyles.WHITE);
        for (String value : new String[]{"😊", "👍", "❤️", "🎉", "😂", "🙏", "✅", "👋"}) {
            JButton choice = ChatStyles.button(value, false);
            choice.addActionListener(event -> {
                composer.replaceSelection(value);
                menu.setVisible(false);
                composer.requestFocusInWindow();
            });
            choices.add(choice);
        }
        menu.add(choices);
        menu.show(emoji, 0, -choices.getPreferredSize().height - 8);
    }

    private void setNewestVisible(boolean visible) {
        newest.setVisible(visible);
        newestBar.setVisible(visible);
    }

    private boolean isAtEnd() {
        JScrollBar bar = messageScroll.getVerticalScrollBar();
        return bar.getValue() + bar.getVisibleAmount() >= bar.getMaximum() - 24;
    }

    private void scrollToEnd() {
        JScrollBar bar = messageScroll.getVerticalScrollBar();
        bar.setValue(bar.getMaximum());
        setNewestVisible(false);
    }

    private boolean isWindowActive() {
        Window window = SwingUtilities.getWindowAncestor(this);
        return window != null && window.isActive();
    }

    private JFrame ownerFrame() {
        Window window = SwingUtilities.getWindowAncestor(this);
        return window instanceof JFrame frame ? frame : null;
    }

    private static String statusText(MessageStatus status) {
        return switch (status) {
            case SENT -> "Đã gửi";
            case DELIVERED -> "Đã nhận";
            case READ -> "Đã đọc";
        };
    }

    private static String activityTime(LocalDateTime value) {
        if (value == null) return "";
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        if (value.toLocalDate().equals(today)) return TIME.format(value);
        if (value.toLocalDate().equals(today.minusDays(1))) return "H.qua";
        return DateTimeFormatter.ofPattern("dd/MM").format(value);
    }

    private static DocumentListener onChange(Runnable action) {
        return new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { action.run(); }
            public void removeUpdate(DocumentEvent event) { action.run(); }
            public void changedUpdate(DocumentEvent event) { action.run(); }
        };
    }

    @Override public void addNotify() {
        super.addNotify();
        refreshTimer.start();
    }

    @Override public void removeNotify() {
        refreshTimer.stop();
        super.removeNotify();
    }

    /** Theo chiều rộng viewport kể cả khi phóng to; lịch sử chỉ cuộn dọc. */
    private static final class MessageListPanel extends JPanel implements Scrollable {
        MessageListPanel() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(ChatStyles.CANVAS);
        }
        public Dimension getPreferredScrollableViewportSize() { return new Dimension(624, 480); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 20; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(20, visible.height - 20);
        }
    }

    private static final class ConversationRenderer implements ListCellRenderer<ConversationItem> {
        @Override public Component getListCellRendererComponent(JList<? extends ConversationItem> list, ConversationItem item,
                                                               int index, boolean selected, boolean focused) {
            Color background = selected ? ChatStyles.SOFT : ChatStyles.WHITE;
            ChatStyles.RoundedPanel row = new ChatStyles.RoundedPanel(new BorderLayout(12, 0), background, false);
            row.putClientProperty("chat.selected", selected);
            row.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
            JPanel avatar = ChatStyles.panel(new BorderLayout(), background);
            avatar.setBorder(BorderFactory.createEmptyBorder(11, 0, 0, 0));
            avatar.add(new ChatStyles.Avatar(item.title(), 36, item.type() == ConversationType.GROUP), BorderLayout.NORTH);
            row.add(avatar, BorderLayout.WEST);
            JPanel texts = ChatStyles.panel(null, background);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            texts.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
            texts.add(ChatStyles.label(item.title(), 13, true, ChatStyles.TEXT));
            texts.add(Box.createVerticalStrut(5));
            texts.add(ChatStyles.label(item.preview().replace('\n', ' '), 11, false, ChatStyles.MUTED));
            row.add(texts, BorderLayout.CENTER);
            JPanel trailing = ChatStyles.panel(new BorderLayout(), background);
            trailing.add(ChatStyles.label(activityTime(item.lastActivity()), 9, false, ChatStyles.MUTED), BorderLayout.NORTH);
            if (item.unreadCount() > 0) {
                ChatStyles.RoundedPanel badge = new ChatStyles.RoundedPanel(new BorderLayout(), ChatStyles.PEACH, false);
                badge.setPreferredSize(new Dimension(21, 18));
                JLabel count = ChatStyles.label(String.valueOf(item.unreadCount()), 10, true, ChatStyles.TEXT);
                count.setHorizontalAlignment(SwingConstants.CENTER);
                badge.add(count, BorderLayout.CENTER);
                JPanel badgeRow = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), background);
                badgeRow.add(badge);
                trailing.add(badgeRow, BorderLayout.SOUTH);
            }
            row.add(trailing, BorderLayout.EAST);
            JPanel cell = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
            cell.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
            cell.add(row, BorderLayout.CENTER);
            return cell;
        }
    }
}
