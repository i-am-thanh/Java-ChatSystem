package vn.chat.user.gui.chat;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.enums.MessageStatus;
import vn.chat.common.model.User;
import vn.chat.common.model.GroupEvent;
import vn.chat.user.bus.GroupBUS;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.bus.ChatBUS.ConversationItem;
import vn.chat.user.bus.ChatBUS.Participant;
import vn.chat.user.bus.ChatBUS.ReceiptDetail;
import vn.chat.user.bus.ChatBUS.SendPermission;
import vn.chat.user.bus.ChatBUS.ThreadMessage;
import vn.chat.user.bus.ChatBUS.DirectState;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashSet;
import java.util.Set;

/** Khung U09/U11: GUI gọi ChatBUS/GroupBUS, không đọc/ghi mock hoặc gọi DAO. */
public class ChatPanel extends JPanel {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final User currentUser;
    private final long viewerId;
    private final ChatBUS chatBUS = new ChatBUS();
    private final GroupBUS groupBUS = new GroupBUS();
    private GroupDialog.Page groupPage;
    private List<GroupEvent> displayedEvents = List.of();
    private final Map<Long, String> drafts = new HashMap<>();
    private final DefaultListModel<ConversationItem> conversationModel = new DefaultListModel<>();
    private final JList<ConversationItem> conversationList = new JList<>(conversationModel) {
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
    };
    private final JTextField conversationSearch = new JTextField();
    private final JLabel listEmpty = ChatStyles.label("Chưa có cuộc trò chuyện", 13, false, ChatStyles.MUTED);
    private final JPanel listCards = ChatStyles.panel(new CardLayout(), ChatStyles.WHITE);
    private final JPanel content = ChatStyles.panel(new CardLayout(), ChatStyles.CANVAS);
    private JPanel conversationPane;
    private JPanel conversationTabs;
    private JPanel searchDock;
    private JSplitPane conversationSplit,searchSplit;
    private JButton searchButton;
    private final MessageSearchDeletePanel searchUI;
    private final GlobalChatSearchPanel globalSearch;
    private final JPanel threadFooter = ChatStyles.panel(new CardLayout(), ChatStyles.WHITE);
    private boolean selectingMessages;
    private final Set<Long> selectedMessageIds = new LinkedHashSet<>();
    private final JPanel header = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
    private final JPanel messages = new MessageListPanel();
    private final JScrollPane messageScroll = new JScrollPane(messages);
    private final EmojiTextPane composer = new EmojiTextPane();
    private final JPanel composerCards = ChatStyles.panel(new CardLayout(), ChatStyles.WHITE);
    private final JLabel restrictedHint = ChatStyles.label("", 12, false, ChatStyles.MUTED);
    private final JButton socialAction = ChatStyles.button("Kết bạn", true);
    private final JLabel lockedMessage=ChatStyles.label("",13,false,ChatStyles.MUTED);
    private final JButton unblockAction=ChatStyles.button("Bỏ chặn",false);
    private ChatStyles.RoundedPanel composerEditor;
    private JLabel headerState;
    private final JButton send = ChatStyles.iconButton("send", 50, 50, "Gửi tin nhắn", ChatStyles.PEACH);
    private final JButton emoji = ChatStyles.iconButton("emoji", 30, 30, "Chọn biểu cảm", ChatStyles.WHITE);
    private JPanel formattingBar;
    private final JButton newest = ChatStyles.button("Có tin mới · Xuống cuối", false);
    private final JPanel newestBar = ChatStyles.panel(new FlowLayout(FlowLayout.CENTER, 0, 4), ChatStyles.CANVAS);
    private final JTextArea notice = ChatStyles.text("", ChatStyles.MUTED);
    private final JButton[] filterButtons = new JButton[3];
    // Reconcile snapshots in V2 as well as events; never mark read for another user.
    private final Timer refreshTimer = new Timer(1500, event -> {
        if (isShowing() && isWindowActive() && (!this.remote||!this.sending)) refresh(false, false);
    });
    private List<ConversationItem> allItems = List.of();
    private int unreadConversationCount;

    /** Số hội thoại có tin chưa đọc, không phải tổng số tin chưa đọc. */
    public int getUnreadConversationCount() { return unreadConversationCount; }
    private ConversationItem temporaryConversation;
    private List<ThreadMessage> displayedMessages = List.of();
    private record PendingSend(long conversation,ThreadMessage message,String state){}
    private final Map<Long,PendingSend> pendingSends=new HashMap<>();
    private final Map<Long,List<ThreadMessage>> deferredOwnEvents=new HashMap<>();
    private long nextPending=-1,liveGeneration;
    private boolean metadataLoading,metadataAgain;
    private long previewRevision;
    private Timer liveSearchRefresh;
    private final Set<Long> liveSeen=new HashSet<>();
    private final Set<Long> liveReceiptRequests=new HashSet<>();
    private ConversationItem renderedHeader;
    private ConversationType filterType;
    private Long selectedId;
    private boolean selecting;
    private boolean refreshing;
    private boolean conversationListLoaded,threadLoading;
    private Long inlineReceiptId;
    private final Set<Long> receiptsLoaded=new HashSet<>();
    private final Set<Long> receiptErrors=new HashSet<>();
    private LoadingSkeleton pageSkeleton;
    private long remoteRequest;
    private boolean selectionRefresh;
    private String sendError = "";
    private final boolean remote = chatBUS.isRemote();
    private final Object runtimeSession = vn.chat.user.net.ClientRuntime.sessionToken();
    private final JLabel serverError = ChatStyles.label("",12,false,ChatStyles.ERROR);
    private final JButton older = ChatStyles.button("Tải tin cũ hơn",false);
    private AutoCloseable packetSubscription, stateSubscription;
    private int lifecycle;
    private boolean refreshAgain, sending, loadingOlder;
    private Long contextFocus,highlightedMessage;
    private String highlightedKeyword="";
    private String contextAfter;
    private boolean scrollToFocus;
    private final JButton newer=ChatStyles.button("Tin mới hơn",false);
    private long jumpRequest;
    private long contentRevision;
    private int reloadCount=20;
    private boolean historyStarted;
    private String historyCursor;
    private final Map<Long,ThreadMessage> history = new HashMap<>();
    private final Set<Long> reading = new HashSet<>(), readConfirmed = new HashSet<>();

    public ChatPanel(User user) {
        currentUser = user;
        viewerId = user == null || user.getId() == null ? -1 : user.getId();
        searchUI = new MessageSearchDeletePanel(user);
        searchUI.bind(chatBUS,viewerId,()->selectedId,this::jumpToResult);
        globalSearch=new GlobalChatSearchPanel(chatBUS,viewerId,this::selectConversation,this::openGlobalMatches);
        initUI();
        if(remote){refreshTimer.setDelay(30000);refreshTimer.setInitialDelay(30000);}
        if (!remote) refresh(true, false);
    }

    private void initUI() {
        setLayout(new BorderLayout());
        setBackground(ChatStyles.WHITE);
        conversationPane = buildConversationList();
        content.add(buildEmptyThread(), "EMPTY");
        content.add(buildThread(), "THREAD");
        conversationPane.setMinimumSize(new Dimension(260,0));content.setMinimumSize(new Dimension(340,0));
        JSplitPane split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,conversationPane,content);conversationSplit=split;split.setName("chatConversationSplit");split.setBorder(null);split.setDividerSize(6);split.setContinuousLayout(true);split.setResizeWeight(0);split.setDividerLocation(320);add(split,BorderLayout.CENTER);
        serverError.setVisible(false); add(serverError, BorderLayout.NORTH);
        setName("U09Content"); composer.setName("chatComposer"); send.setName("chatSend");
        older.setName("chatOlder"); older.addActionListener(e->loadOlder());
        messageScroll.getViewport().addChangeListener(e->ackVisible());
        addHierarchyListener(event -> {
            if(remote&&(event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0&&!isShowing())dismissTemporaryConversation();
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && (!remote||!refreshing)) {
                if (remote && !allItems.isEmpty()) { refreshMetadata(); ackVisible(); }
                else refresh(true, false);
            }
        });
    }

    private JPanel buildConversationList() {
        JPanel left = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        left.setPreferredSize(new Dimension(320, 0));
        left.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, ChatStyles.LINE));
        JPanel controls = ChatStyles.panel(null, ChatStyles.WHITE);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.setBorder(BorderFactory.createEmptyBorder(36, 16, 0, 16));
        JPanel title = ChatStyles.panel(new BorderLayout(8, 0), ChatStyles.WHITE);
        title.setBorder(BorderFactory.createEmptyBorder(0, 24, 0, 0));
        title.setPreferredSize(new Dimension(288, 40));
        title.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        title.add(ChatStyles.label("Trò chuyện", 28, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton open = ChatStyles.iconButton("new-chat", 34, 34, "Mở cuộc trò chuyện", ChatStyles.SOFT);
        open.addActionListener(event -> showNewChatMenu(open));
        open.setEnabled(viewerId > 0);
        title.add(open, BorderLayout.EAST);
        controls.add(title);
        controls.add(Box.createVerticalStrut(22));
        conversationSearch.setFont(AppFont.regular(12));
        conversationSearch.setPreferredSize(new Dimension(288, 38));
        conversationSearch.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        conversationSearch.setName("conversationSearch");
        conversationSearch.putClientProperty("JTextField.placeholderText", "Tìm người, nhóm, tin nhắn");
        conversationSearch.putClientProperty("JTextField.showClearButton", true);
        ChatStyles.styleSearchField(conversationSearch);
        conversationSearch.getAccessibleContext().setAccessibleName("Tìm người, nhóm, tin nhắn trong các hội thoại của bạn");
        conversationSearch.getDocument().addDocumentListener(onChange(this::filterConversations));
        controls.add(conversationSearch);
        controls.add(Box.createVerticalStrut(8));
        JPanel tabs = ChatStyles.panel(new GridLayout(1, 3, 6, 0), ChatStyles.WHITE);
        conversationTabs=tabs;
        tabs.setBorder(BorderFactory.createEmptyBorder(0,0,10,0));
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        tabs.setPreferredSize(new Dimension(288, 40));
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
        ColorEmoji.whenReady(conversationList::repaint);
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
        JPanel listLoading=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE); listLoading.setBorder(BorderFactory.createEmptyBorder(0,16,0,16)); listLoading.add(new LoadingSkeleton(LoadingSkeleton.Kind.LIST,5),BorderLayout.NORTH); listCards.add(listLoading,"LOADING");
        listCards.add(globalSearch,"SEARCH");
        left.add(listCards, BorderLayout.CENTER);
        if(remote)((CardLayout)listCards.getLayout()).show(listCards,"LOADING");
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
        JLabel hint = ChatStyles.label("Tin nhắn và lịch sử sẽ xuất hiện tại đây.", 13, false, ChatStyles.MUTED);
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
        if(remote){JPanel pager=ChatStyles.panel(new FlowLayout(FlowLayout.LEFT),ChatStyles.CANVAS);pager.add(older);pager.add(newer);newer.setName("chatNewer");newer.setVisible(false);newer.addActionListener(e->loadContextSide(true));center.add(pager,BorderLayout.NORTH);older.setVisible(false);}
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
        threadFooter.add(buildComposer(), "COMPOSER");
        JPanel locked=ChatStyles.panel(new BorderLayout(0,14),ChatStyles.WHITE);locked.setName("chatLockedNotice");locked.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,ChatStyles.LINE),BorderFactory.createEmptyBorder(18,24,20,24)));
        lockedMessage.putClientProperty("html.disable",Boolean.FALSE);lockedMessage.setHorizontalAlignment(SwingConstants.CENTER);lockedMessage.setName("chatLockedMessage");locked.add(lockedMessage);
        unblockAction.setName("chatUnblock");unblockAction.setPreferredSize(new Dimension(100,44));unblockAction.addActionListener(e->{if(selectedId!=null)relationshipAction(selectedId,"BLOCK");});locked.add(unblockAction,BorderLayout.SOUTH);threadFooter.add(locked,"LOCKED_NOTICE");
        thread.add(threadFooter, BorderLayout.SOUTH);
        return thread;
    }

    private JPanel buildComposer() {
        JPanel footer = ChatStyles.panel(new BorderLayout(0, 7), ChatStyles.WHITE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(0, 16, 29, 16)));
        JPanel tools = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
        tools.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        // U12: mở trợ lý AI lấy bản nháp hiện tại ở composer và chèn gợi ý lại khi người dùng đồng ý.
        JButton ai = ChatStyles.link("Gợi ý AI");
        ai.setIcon(UserDesignAssets.icon("ai"));
        ai.setIconTextGap(2);
        ai.setFont(AppFont.bold(10));
        ai.setBackground(ChatStyles.WHITE);
        ai.addActionListener(event -> openLlmAssist());
        tools.add(ai);
        footer.add(tools, BorderLayout.NORTH);
        JPanel input = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
        ChatStyles.RoundedPanel editor = new ChatStyles.RoundedPanel(new BorderLayout(8, 0), ChatStyles.WHITE, true);
        composerEditor = editor;
        editor.setBorder(BorderFactory.createEmptyBorder(12, 12, 10, 8));
        composer.setFont(AppFont.body());
        composer.setForeground(ChatStyles.TEXT);
        composer.putClientProperty("JTextArea.placeholderText", "Tin nhắn");
        composer.getAccessibleContext().setAccessibleName("Soạn tin nhắn. Enter để gửi, Shift Enter để xuống dòng.");
        JScrollPane editorScroll = new JScrollPane(composer);
        editorScroll.getViewport().setBackground(ChatStyles.WHITE);
        editorScroll.setBackground(ChatStyles.WHITE);
        editorScroll.setBorder(null);
        editorScroll.setPreferredSize(new Dimension(100, 26));
        composerCards.add(editorScroll, "EDIT");
        JPanel restricted = ChatStyles.panel(new BorderLayout(10, 0), new Color(0xF7F4F1));
        restricted.add(restrictedHint, BorderLayout.CENTER);
        socialAction.setEnabled(false);
        socialAction.setToolTipText("Chức năng chưa sẵn sàng.");
        socialAction.putClientProperty("chat.disabledFill", ChatStyles.PEACH);
        socialAction.setPreferredSize(new Dimension(108, 30));
        restricted.add(socialAction, BorderLayout.EAST);
        composerCards.add(restricted, "LOCKED");
        editor.add(composerCards, BorderLayout.CENTER);
        emoji.setFont(AppFont.regular(22));
        emoji.setToolTipText("Chọn biểu cảm");
        emoji.addActionListener(event -> showEmoji());
        editor.add(emoji, BorderLayout.EAST);
        input.add(editor, BorderLayout.CENTER);
        send.setPreferredSize(new Dimension(50, 50));
        send.addActionListener(event -> sendDraft());
        input.add(send, BorderLayout.EAST);
        composer.getDocument().addDocumentListener(onChange(() -> {
            if (selectedId != null) drafts.put(selectedId, composer.wireText());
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
        formattingBar=ChatStyles.panel(new FlowLayout(FlowLayout.LEFT,10,2),ChatStyles.WHITE);
        for(String[] option:new String[][]{{"B","B","In đậm"},{"I","I","In nghiêng"},{"U","U","Gạch dưới"}}){JButton format=ChatStyles.link(option[0]);format.setFont(option[1].equals("B")?AppFont.bold(13):option[1].equals("I")?AppFont.italic(13):AppFont.regular(13));format.setToolTipText(option[2]);format.addActionListener(e->composer.formatSelection(option[1].charAt(0)));formattingBar.add(format);}
        JPanel below=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);below.add(formattingBar,BorderLayout.NORTH);below.add(notice,BorderLayout.SOUTH);
        notice.setRows(2);
        notice.setVisible(false);
        notice.setFont(AppFont.small());
        footer.add(below, BorderLayout.SOUTH);
        return footer;
    }

    private void showNewChatMenu(JButton source) {
        JPopupMenu menu = ChatStyles.groupPopup();
        menu.putClientProperty("chat.menuWidth", 208);
        ChatStyles.groupMenuItem(menu, "Trò chuyện mới", "nav-chat", false, this::showDirectPicker);
        ChatStyles.groupMenuItem(menu, "Tạo nhóm", "u11-members", false, () -> {
            if (currentUser != null) openGroupCreation();
        });
        ChatStyles.showGroupPopup(menu, source);
    }

    private JMenuItem unavailableItem(JPopupMenu menu, String title, String asset, boolean danger) {
        JMenuItem item = ChatStyles.groupMenuItem(menu, title, asset, danger, () -> {});
        item.setEnabled(false);
        item.setToolTipText("Chức năng chưa sẵn sàng.");
        return item;
    }

    /** U12: mở trợ lý AI với bản nháp hiện tại; chỉ chèn vào ô soạn tin, không tự gửi. */
    private void openLlmAssist() {
        ConversationItem selected = selectedItem();
        if(remote&&selected!=null&&selected.encrypted()){
            JOptionPane.showMessageDialog(this,"Không gửi bản nháp nhóm mã hóa tới LLM.","Nhóm mã hóa",JOptionPane.WARNING_MESSAGE);return;
        }
        String recipient = selected == null ? "" : selected.title();
        new LlmAssistDialog(ownerFrame(), recipient, composer.getText(), suggestion -> {
            if (!composer.isEnabled()) return;
            composer.setText(suggestion);
            composer.requestFocusInWindow();
            composer.setCaretPosition(suggestion.length());
        }).setVisible(true);
    }

    /** U12: mở form báo cáo spam và gửi lệnh SPAM_REPORT_CREATE lên server (không tự động khóa tài khoản). */
    private void openSpamForm(ThreadMessage message) {
        ConversationItem selected = selectedItem();
        if(remote&&selected!=null&&selected.encrypted()){
            JOptionPane.showMessageDialog(this,"Chưa hỗ trợ tiết lộ bằng chứng nội dung nhóm mã hóa để báo spam.","Nhóm mã hóa",JOptionPane.WARNING_MESSAGE);return;
        }
        if (selected == null && message == null) return;
        Long reportedUserId = message != null
                ? message.senderId()
                : (selected != null ? chatBUS.getDirectPeerId(selected.id(), viewerId) : null);
        if (reportedUserId == null || viewerId <= 0 || reportedUserId == viewerId) return;
        String name = message == null ? selected.title() : message.senderName();
        String time = message == null || message.createdAt() == null ? ""
                : TIME.format(message.createdAt());
        Long messageId = message == null ? null : message.id();
        String content = message == null ? null : message.content();
        new ReportSpamDialog(ownerFrame(), viewerId, reportedUserId, name, "", messageId, content, time,
                report -> new SpamReportSuccessDialog(ownerFrame(), name).setVisible(true))
                .setVisible(true);
    }

    /** Chỉ thay cách đặt giao diện U10, không tìm hoặc chọn lại hội thoại. */
    private void openSearchPanel() {
        openSearchPanel("");
    }
    private void openSearchPanel(String keyword) {

        if (searchDock != null || selectedId==null) return;
        clearMessageSelection();
        searchDock = searchUI.createPanel(this::closeSearchPanel,keyword);
        conversationPane.setVisible(true);
        if (searchButton != null) searchButton.setBackground(ChatStyles.SOFT);
        searchDock.setMinimumSize(new Dimension(260,0));searchSplit=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,content,searchDock);searchSplit.setName("chatSearchSplit");searchSplit.setBorder(null);searchSplit.setDividerSize(6);searchSplit.setContinuousLayout(true);searchSplit.setResizeWeight(1);conversationSplit.setRightComponent(searchSplit);searchSplit.setDividerLocation(Math.max(340,conversationSplit.getWidth()-conversationSplit.getDividerLocation()-326));
        revalidate(); repaint();
    }

    private void closeSearchPanel() {
        searchUI.closePopover();
        if (searchDock != null) {conversationSplit.setRightComponent(content);searchSplit=null;}
        searchDock = null;
        conversationPane.setVisible(true);
        if (searchButton != null) searchButton.setBackground(ChatStyles.WHITE);
        revalidate(); repaint();
    }

    /** Selection nằm riêng ở GUI; không đánh dấu hay thay đổi Message. */
    private void beginMessageSelection(long messageId) {
        closeSearchPanel();
        selectingMessages = true;
        selectedMessageIds.add(messageId);
        showSelectionToolbar();
        renderMessages(displayedMessages, false);
    }

    private void clearMessageSelection() {
        boolean wasSelecting = selectingMessages;
        selectingMessages = false; selectedMessageIds.clear();
        ((CardLayout) threadFooter.getLayout()).show(threadFooter, "COMPOSER");
        if (wasSelecting) {renderMessages(displayedMessages, false);updateSendPermission();}
    }

    private void showSelectionToolbar() {
        for (Component component : threadFooter.getComponents())
            if (Boolean.TRUE.equals(((JComponent) component).getClientProperty("u10.selection"))) threadFooter.remove(component);
        boolean allOwn = canRecallSelection();
        JPanel toolbar = searchUI.createSelectionToolbar(selectedMessageIds.size(), allOwn,
                this::clearMessageSelection,
                () -> showMessageConfirmation(MessageSearchDeletePanel.Confirmation.DELETE_FOR_ME),
                () -> showMessageConfirmation(MessageSearchDeletePanel.Confirmation.RECALL));
        toolbar.putClientProperty("u10.selection", true);
        threadFooter.add(toolbar, "SELECTION");
        ((CardLayout) threadFooter.getLayout()).show(threadFooter, "SELECTION");
        threadFooter.revalidate(); threadFooter.repaint();
    }

    private void showMessageConfirmation(MessageSearchDeletePanel.Confirmation kind) {
        if(kind==MessageSearchDeletePanel.Confirmation.RECALL&&!canRecallSelection())return;
        ConversationItem selected = selectedItem();
        String excerpt = displayedMessages.stream().filter(message -> selectedMessageIds.contains(message.id()))
                .map(message -> (message.senderId() == viewerId ? "Bạn: " : message.senderName() + ": ") + message.content())
                .collect(java.util.stream.Collectors.joining("\n"));
        doLayout();
        if(remote){
            if(selectedId==null)return;long id=selectedId;var ids=List.copyOf(selectedMessageIds);
            String command=kind==MessageSearchDeletePanel.Confirmation.CLEAR_HISTORY?"CONVERSATION_CLEAR_HISTORY":kind==MessageSearchDeletePanel.Confirmation.RECALL?"MESSAGE_RECALL":"MESSAGE_DELETE_FOR_ME";
            searchUI.showConfirmation(content,kind,selected==null?"":selected.title(),excerpt,
                    ()->java.util.concurrent.CompletableFuture.supplyAsync(()->chatBUS.mutate(command,id,viewerId,ids)),this::invalidateContent);
        }else searchUI.showConfirmation(content, kind, selected == null ? "" : selected.title(), excerpt);
    }

    private boolean canRecallSelection() {
        var selected=displayedMessages.stream().filter(message->selectedMessageIds.contains(message.id())).toList();
        return !selected.isEmpty()&&selected.size()==selectedMessageIds.size()
                &&selected.stream().allMatch(message->message.senderId()==viewerId&&!message.recalled());
    }

    private void showDirectPicker() {
        SendPermission account = chatBUS.getAccountPermission(viewerId);
        if (!account.allowed()) {
            JOptionPane.showMessageDialog(this, account.reason(), "Không thể mở chat", JOptionPane.WARNING_MESSAGE);
            return;
        }
        new DirectChatDialog(SwingUtilities.getWindowAncestor(this),chatBUS,viewerId,id->{
            filterType=ConversationType.DIRECT;conversationSearch.setText("");
            if(!remote)refresh(true,false);
            selectConversation(id);
        }).setVisible(true);
    }
    /** Điểm tích hợp U05; BUS hiện có vẫn kiểm tra quyền mở hội thoại. */
    public void openDirectChat(long targetId) {
        if(remote){int epoch=lifecycle;ChatTasks.run(()->chatBUS.openDirectConversation(viewerId,targetId).getId(),id->{if(epoch!=lifecycle)return;filterType=ConversationType.DIRECT;conversationSearch.setText("");selectConversation(id);},this::serverFailure);return;}
        long id = chatBUS.openDirectConversation(viewerId, targetId).getId();
        filterType = ConversationType.DIRECT;
        conversationSearch.setText("");
        refresh(true, false);
        selectConversation(id);
    }

    public void openGroupCreation() {
        filterType = ConversationType.GROUP;
        conversationSearch.setText("");
        filterConversations();
        showGroupPage(GroupDialog.createPage(currentUser, this::backFromGroup, id -> {
            closeGroupPage();
            selectConversation(id);
            openGroupManagement(id);
            if (groupPage != null) groupPage.showStatus("Nhóm đã được tạo thành công.");
        }));
    }

    private void openGroupManagement(long id) {
        if (!remote && !chatBUS.canViewConversation(id, viewerId)) return;
        filterType = ConversationType.GROUP;
        conversationSearch.setText("");
        filterConversations();
        showGroupPage(GroupDialog.managePage(currentUser, id, this::backFromGroup, () -> refresh(true, false)));
    }

    private void showGroupPage(GroupDialog.Page page) {
        dismissTemporaryConversation();
        closeSearchPanel(); clearMessageSelection();
        if (selectedId != null) drafts.put(selectedId, composer.wireText());
        receiptsLoaded.clear();receiptErrors.clear();
        closeGroupPage();
        groupPage = page;
        content.add(page, "GROUP");
        ((CardLayout) content.getLayout()).show(content, "GROUP");
    }

    private void closeGroupPage() {
        if (groupPage != null) content.remove(groupPage);
        groupPage = null;
    }

    private void backFromGroup() {
        closeGroupPage();
        refresh(true, false);
    }

    private void selectConversation(long id) {
        if (!Objects.equals(selectedId, id)) {
            closeSearchPanel(); clearMessageSelection();
        }
        boolean wasGroupPage = groupPage != null;
        closeGroupPage();
        if (Objects.equals(selectedId, id)) {
            if (wasGroupPage) refresh(true, true);
            return;
        }
        if (selectedId != null) drafts.put(selectedId, composer.wireText());
        selectedId = id;
        temporaryConversation=remote&&allItems.stream().noneMatch(c->c.id()==id)?chatBUS.openedDirectItem(id):null;
        contextFocus=null;highlightedMessage=null;contextAfter=null;newer.setVisible(false);jumpRequest++;
        contentRevision++;reloadCount=20;loadingOlder=false;history.clear(); historyStarted=false; historyCursor=null; older.setVisible(false);
        sendError = "";
        displayedMessages = List.of();
        displayedEvents = List.of();
        setNewestVisible(false);
        composer.setWireText(drafts.getOrDefault(id, ""));
        if(remote)showThreadLoading();
        if(remote){remoteRequest++;refreshing=false;refreshAgain=false;selectionRefresh=true;}
        refresh(true, true);
        composer.requestFocusInWindow();
    }

    private void refresh(boolean force, boolean toEnd) {
        if(remote){refreshRemote(force,toEnd);return;}
        if (refreshing) return;
        refreshing = true;
        try {
            boolean atEnd = isAtEnd();
            if (isShowing() && isWindowActive()) {
                for (var conversation : chatBUS.getConversations(viewerId)) chatBUS.markAsDelivered(conversation.getId(), viewerId);
                if (groupPage == null && selectedId != null && (toEnd || atEnd)) chatBUS.markAsRead(selectedId, viewerId);
            }
            List<ConversationItem> updated = chatBUS.getConversationItems(viewerId);
            if (force || !updated.equals(allItems)) {
                allItems = updated;
                filterConversations();
            }
            if (groupPage != null) {
                if (!groupPage.isCreating() && !chatBUS.canViewConversation(groupPage.getGroupId(), viewerId)) {
                    closeGroupPage();
                } else {
                    groupPage.refreshIfChanged();
                    ((CardLayout) content.getLayout()).show(content, "GROUP");
                    return;
                }
            }
            ConversationItem selected = selectedItem();
            if (selected == null) {
                if (selectedId != null) drafts.put(selectedId, composer.wireText());
                selectedId = null;
                renderedHeader = null;
                displayedMessages = List.of();
                displayedEvents = List.of();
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
            List<GroupEvent> events = groupBUS.getGroupEvents(selected.id(), viewerId);
            if (force || !thread.equals(displayedMessages) || !events.equals(displayedEvents)) {
                long previousLastId = displayedMessages.isEmpty() ? -1 : displayedMessages.get(displayedMessages.size() - 1).id();
                if (!atEnd && !toEnd && !thread.isEmpty() && thread.get(thread.size() - 1).id() != previousLastId) setNewestVisible(true);
                displayedMessages = thread;
                displayedEvents = events;
                renderMessages(thread, toEnd || atEnd);
            }
        } finally {
            refreshing = false;
        }
    }

    private record JumpView(List<ConversationItem> items,vn.chat.user.net.RemoteChatData.ContextPage page,List<GroupEvent> events) {}
    private void showThreadLoading(){
        threadLoading=true;inlineReceiptId=null;messages.removeAll();messages.add(new LoadingSkeleton(LoadingSkeleton.Kind.MESSAGES,4));messages.revalidate();messages.repaint();
        ConversationItem item=selectedItem();if(item!=null){renderHeader(item);renderedHeader=item;}
        else{header.removeAll();header.add(new LoadingSkeleton(LoadingSkeleton.Kind.LINE,1));renderedHeader=null;}
        if(groupPage==null)((CardLayout)content.getLayout()).show(content,"THREAD");composer.setEnabled(false);send.setEnabled(false);
    }
    private void showPageLoading(){
        pageSkeleton=new LoadingSkeleton(LoadingSkeleton.Kind.MESSAGES,2);messages.add(pageSkeleton,0);messages.revalidate();messages.repaint();
    }
    private void clearPageLoading(){if(pageSkeleton!=null){messages.remove(pageSkeleton);pageSkeleton=null;messages.revalidate();messages.repaint();}}
    private void openGlobalMatches(long conversation,String keyword){
        closeSearchPanel();selectConversation(conversation);openSearchPanel(keyword);
    }
    private void jumpToResult(com.google.gson.JsonObject hit,java.util.function.Consumer<Throwable> failure){
        long version=searchUI.version();
        jumpToResult(hit,failure,()->searchDock!=null&&version==searchUI.version());
    }
    private void jumpToResult(com.google.gson.JsonObject hit,java.util.function.Consumer<Throwable> failure,java.util.function.BooleanSupplier active){
        long conversation=hit.get("conversationId").getAsLong(),message=hit.get("id").getAsLong();
        long request=++jumpRequest,revision=contentRevision;int epoch=lifecycle;
        showThreadLoading();
        var cachedItems=List.copyOf(allItems);
        ChatTasks.run(()->{
            var items=cachedItems.stream().anyMatch(c->c.id()==conversation)?cachedItems:chatBUS.getConversationItems(viewerId);var page=chatBUS.context(conversation,viewerId,message,null,null,20);
            var item=items.stream().filter(c->c.id()==conversation).findFirst().orElseThrow();
            return new JumpView(items,page,List.of());
        },view->{
            if(epoch!=lifecycle||request!=jumpRequest||!active.getAsBoolean())return;
            if(revision!=contentRevision){failure.accept(new IllegalStateException("Tin đã thay đổi; tìm lại."));return;}
            if(selectedId!=null)drafts.put(selectedId,composer.wireText());closeGroupPage();clearMessageSelection();
            selectedId=conversation;composer.setWireText(drafts.getOrDefault(conversation,""));contextFocus=message;highlightedMessage=message;highlightedKeyword=searchDock==null?"":searchUI.searchKeyword();scrollToFocus=true;
            contentRevision++;allItems=view.items();filterConversations();history.clear();view.page().messages().forEach(m->history.put(m.id(),m));
            historyCursor=view.page().beforeCursor();contextAfter=view.page().afterCursor();older.setVisible(historyCursor!=null);newer.setVisible(contextAfter!=null);
            displayedMessages=sortedHistory();displayedEvents=view.events();renderHeader(selectedItem());renderedHeader=selectedItem();updateSendPermission();
            historyStarted=true;threadLoading=false;((CardLayout)content.getLayout()).show(content,"THREAD");renderMessages(displayedMessages,false);
            remoteRequest++;refreshing=false;refreshAgain=false;
            loadThreadDetails(conversation,selectedItem()!=null&&selectedItem().type()==ConversationType.GROUP,remoteRequest,contentRevision);
        },error->{if(epoch==lifecycle&&request==jumpRequest&&active.getAsBoolean()){if(!historyStarted&&displayedMessages.isEmpty())serverFailure(error);else{threadLoading=false;renderMessages(displayedMessages,false);updateSendPermission();}failure.accept(error);if(java.util.Objects.equals(highlightedMessage,message)){contextFocus=null;highlightedMessage=null;contextAfter=null;newer.setVisible(false);invalidateContent();}}});
    }
    private void loadContextSide(boolean after){
        if(loadingOlder||selectedId==null||contextFocus==null)return;String cursor=after?contextAfter:historyCursor;if(cursor==null)return;
        long conversation=selectedId,focus=contextFocus,revision=contentRevision;int epoch=lifecycle;loadingOlder=true;
        showPageLoading();
        ChatTasks.run(()->chatBUS.context(conversation,viewerId,focus,after?null:cursor,after?cursor:null,20),page->{
            if(epoch!=lifecycle||revision!=contentRevision)return;loadingOlder=false;
            page.messages().forEach(m->history.put(m.id(),m));if(after)contextAfter=page.afterCursor();else historyCursor=page.beforeCursor();
            contentRevision++;reloadCount=Math.max(reloadCount,history.size());displayedMessages=sortedHistory();older.setVisible(historyCursor!=null);newer.setVisible(contextAfter!=null);renderMessages(displayedMessages,false);
            loadThreadDetails(conversation,selectedItem()!=null&&selectedItem().type()==ConversationType.GROUP,remoteRequest,contentRevision);
        },error->{if(epoch==lifecycle&&revision==contentRevision){loadingOlder=false;clearPageLoading();serverFailure(error);if(searchDock!=null)searchUI.refresh();}});
    }

    private void invalidateContent(){
        liveGeneration++;
        receiptsLoaded.clear();receiptErrors.clear();conversationListLoaded=false;
        globalSearch.refresh();
        contentRevision++;reloadCount=Math.max(reloadCount,history.size());history.clear();historyStarted=false;historyCursor=null;
        displayedMessages=List.of();displayedEvents=List.of();loadingOlder=false;allItems=List.of();filterConversations();
        if(searchDock!=null)searchUI.refresh();clearMessageSelection();showThreadLoading();
        for(Window window:Window.getWindows())if(window instanceof JDialog dialog&&(Boolean.TRUE.equals(dialog.getRootPane().getClientProperty("u10.mutation"))||Boolean.TRUE.equals(dialog.getRootPane().getClientProperty("u09.receipt"))))dialog.dispose();
        refresh(true,false);
    }

    private record RemoteView(List<ConversationItem> items,
                              vn.chat.user.net.RemoteChatData.HistoryPage page,
                              List<GroupEvent> events,String afterCursor) {}

    private void refreshRemote(boolean force, boolean toEnd) {
        if (!isDisplayable()) return;
        if (refreshing) { refreshAgain = true; return; }
        refreshing = true;
        long request=++remoteRequest;
        int epoch = lifecycle;
        Long id = selectedId;
        boolean atEnd = isAtEnd();
        long revision=contentRevision;
        int count=Math.max(reloadCount,Math.max(20,history.size()));
        Long focus=contextFocus;
        var cachedItems=List.copyOf(allItems);
        boolean useCached=selectionRefresh&&cachedItems.stream().anyMatch(c->Objects.equals(c.id(),id));
        var temporary=temporaryConversation;
        selectionRefresh=false;
        ChatTasks.run(() -> {
            var items = useCached?cachedItems:chatBUS.getConversationItems(viewerId);
            var chosen = items.stream().filter(c -> Objects.equals(c.id(), id)).findFirst().orElse(temporary!=null&&Objects.equals(temporary.id(),id)?temporary:null);
            vn.chat.user.net.RemoteChatData.ContextPage context=chosen!=null&&focus!=null?chatBUS.contextWindow(id,viewerId,focus,count):null;
            var page = chosen == null ? null : context==null?chatBUS.reloadWindow(id, viewerId, count):new vn.chat.user.net.RemoteChatData.HistoryPage(context.messages(),context.beforeCursor());
            var events = List.<GroupEvent>of();
            return new RemoteView(items, page, events,context==null?null:context.afterCursor());
        }, view -> {
            if (epoch != lifecycle || request!=remoteRequest) return;
            refreshing = false;
            if(revision!=contentRevision){refreshAgain=true;finishRefresh();return;}
            serverError.setText("");
            serverError.setVisible(false);
            allItems = view.items();
            if(temporaryConversation!=null&&allItems.stream().anyMatch(c->c.id()==temporaryConversation.id()))temporaryConversation=null;
            conversationListLoaded=true;
            filterConversations();
            Object startupSession=vn.chat.user.net.ClientRuntime.sessionToken();
            SwingUtilities.invokeLater(()->vn.chat.user.net.ClientRuntime.conversationsDisplayed(startupSession));
            if (groupPage != null) {
                if (!groupPage.isCreating() && allItems.stream().noneMatch(c -> c.id() == groupPage.getGroupId())) {
                    closeGroupPage();
                } else {
                    groupPage.refreshIfChanged();
                    finishRefresh();
                    return;
                }
            }
            if (!Objects.equals(id, selectedId)) { finishRefresh(); return; }
            ConversationItem selected = selectedItem();
            if (selected == null) {
                selectedId = null;
                displayedMessages = List.of();
                displayedEvents = List.of();
                history.clear();
                ((CardLayout) content.getLayout()).show(content, "EMPTY");
                finishRefresh();
                return;
            }
            ((CardLayout) content.getLayout()).show(content, "THREAD");
            if (!selected.equals(renderedHeader)) { renderHeader(selected); renderedHeader = selected; }
            history.clear();historyCursor=view.page().nextCursor();historyStarted=true;reloadCount=20;contextAfter=view.afterCursor();newer.setVisible(contextAfter!=null);
            for (var message : view.page().messages()) history.put(message.id(), message);
            var receipts = vn.chat.user.net.ClientRuntime.chatReceipts();
            history.replaceAll((key, message) -> message.senderId() == viewerId
                    ? vn.chat.user.net.RemoteChatData.withLiveReceipts(message, receipts) : message);
            var thread = sortedHistory();
            older.setVisible(historyCursor != null);
            older.setEnabled(!loadingOlder);
            updateSendPermission();
            if (force || threadLoading || !thread.equals(displayedMessages) || !view.events().equals(displayedEvents)) {
                if (!atEnd && !toEnd && thread.size() > displayedMessages.size()) setNewestVisible(true);
                displayedMessages = thread;
                displayedEvents = view.events();
                threadLoading=false;
                renderMessages(thread, toEnd || atEnd);
            } else ackVisible();
            loadThreadDetails(id,selected.type()==ConversationType.GROUP,request,revision);
            finishRefresh();
        }, error -> {
            if (epoch != lifecycle || request!=remoteRequest) return;
            refreshing = false;
            if(revision!=contentRevision){refreshAgain=true;finishRefresh();return;}
            refreshAgain = false;
            if(contextFocus!=null&&error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure changed&&changed.code().equals("NOT_FOUND")){
                contextFocus=null;highlightedMessage=null;contextAfter=null;newer.setVisible(false);history.clear();refreshAgain=true;
                if(searchDock!=null)searchUI.refreshUnavailable();finishRefresh();return;
            }
            if (error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure failure
                    && (failure.code().equals("FORBIDDEN") || failure.code().equals("NOT_FOUND"))) {
                closeGroupPage();
                selectedId = null;
                displayedMessages = List.of();
                displayedEvents = List.of();
                history.clear();
                ((CardLayout) content.getLayout()).show(content, "EMPTY");
            }
            serverFailure(error);
        });
    }

    /** Content is already visible. Receipt pages are batched; group events never gate first paint. */
    private void loadThreadDetails(long id,boolean group,long request,long revision){
        int epoch=lifecycle;var messages=sortedHistory().stream().filter(message->message.id()>0&&Objects.equals(inlineReceiptId,message.id())).toList();
        if(!messages.isEmpty())ChatTasks.run(()->chatBUS.loadReceipts(id,viewerId,messages),rows->{
            if(epoch!=lifecycle||request!=remoteRequest||revision!=contentRevision||!Objects.equals(selectedId,id))return;
            var live=vn.chat.user.net.ClientRuntime.chatReceipts();
            for(var row:rows)if(history.containsKey(row.id())){history.put(row.id(),vn.chat.user.net.RemoteChatData.withLiveReceipts(row,live));receiptsLoaded.add(row.id());receiptErrors.remove(row.id());}
            displayedMessages=sortedHistory();renderMessages(displayedMessages,false);
        },error->{if(epoch==lifecycle&&request==remoteRequest&&revision==contentRevision){messages.forEach(message->receiptErrors.add(message.id()));renderMessages(sortedHistory(),false);}});
        if(group)ChatTasks.run(()->groupBUS.getGroupEvents(id,viewerId),events->{
            if(epoch!=lifecycle||request!=remoteRequest||revision!=contentRevision||!Objects.equals(selectedId,id))return;
            displayedEvents=events;renderMessages(sortedHistory(),false);
        },error->{if(epoch==lifecycle&&request==remoteRequest&&revision==contentRevision){serverError.setText("Không tải được sự kiện nhóm: "+ChatTasks.message(error));serverError.setVisible(true);}});
    }

    private List<ThreadMessage> sortedHistory() {
        return java.util.stream.Stream.concat(history.values().stream(),pendingSends.values().stream().filter(p->Objects.equals(p.conversation(),selectedId)&&!p.state().startsWith("Chưa")).map(PendingSend::message)).sorted(Comparator.comparing(ThreadMessage::createdAt)
                .thenComparingLong(ThreadMessage::id)).toList();
    }
    private void updateLivePreview(long conversation,ThreadMessage message){
        previewRevision++;
        if(liveSearchRefresh==null){liveSearchRefresh=new Timer(350,e->{globalSearch.refresh();if(searchDock!=null)searchUI.refresh();});liveSearchRefresh.setRepeats(false);}liveSearchRefresh.restart();
        ConversationItem old=allItems.stream().filter(c->c.id()==conversation).findFirst().orElse(temporaryConversation!=null&&temporaryConversation.id()==conversation?temporaryConversation:null);
        if(old==null){refreshMetadata();return;}
        var rows=new ArrayList<>(allItems);rows.removeIf(c->c.id()==conversation);
        boolean fresh=liveSeen.add(message.id())&&!history.containsKey(message.id());
        if(old.lastActivity()!=null&&message.createdAt().isBefore(old.lastActivity())){rows.add(old);}else rows.add(new ConversationItem(old.id(),old.type(),old.title(),old.online(),old.encrypted(),old.memberCount(),old.encrypted()?"Tin nhắn mã hóa":message.content(),message.createdAt(),old.unreadCount()+(fresh&&message.senderId()!=viewerId?1:0)));
        rows.sort(Comparator.comparing(ConversationItem::lastActivity,Comparator.nullsFirst(Comparator.naturalOrder())).reversed().thenComparing(Comparator.comparingLong(ConversationItem::id).reversed()));allItems=List.copyOf(rows);if(temporaryConversation!=null&&temporaryConversation.id()==conversation)temporaryConversation=null;filterConversations();
        if(Objects.equals(selectedId,conversation)&&message.senderId()==viewerId&&old.type()==ConversationType.GROUP)loadLiveReceiptSnapshot(conversation,message);
    }
    private void loadLiveReceiptSnapshot(long conversation,ThreadMessage message){
        if(!liveReceiptRequests.add(message.id()))return;int epoch=lifecycle;long version=liveGeneration;
        ChatTasks.run(()->chatBUS.loadReceipts(conversation,viewerId,List.of(message)),loaded->{if(epoch!=lifecycle||version!=liveGeneration||!Objects.equals(selectedId,conversation))return;ThreadMessage current=history.get(message.id());if(current==null)return;var snapshot=loaded.get(0);history.put(current.id(),vn.chat.user.net.RemoteChatData.withLiveReceipts(new ThreadMessage(current.id(),current.senderId(),current.senderName(),current.content(),current.recalled(),current.createdAt(),snapshot.receipts()),vn.chat.user.net.ClientRuntime.chatReceipts()));receiptsLoaded.add(current.id());displayedMessages=sortedHistory();renderMessages(displayedMessages,false);},ignored->{liveReceiptRequests.remove(message.id());});
    }
    private boolean realtimeEvent(vn.chat.common.net.ServerConnection.Event event){
        if(event.name().equals("USER_STATUS_CHANGED")){refreshMetadata();return true;}
        if(event.name().equals("RECEIPT_UPDATED")){
            Set<Long> affected=new HashSet<>();for(var value:event.payload().getAsJsonArray("receipts"))affected.add(value.getAsJsonObject().get("messageId").getAsLong());if(affected.stream().noneMatch(history::containsKey))return true;
            var updates=vn.chat.user.net.ClientRuntime.chatReceipts().stream().filter(r->affected.contains(r.get("messageId").getAsLong())).toList();history.replaceAll((id,m)->affected.contains(id)?vn.chat.user.net.RemoteChatData.withLiveReceipts(m,updates):m);displayedMessages=sortedHistory();renderMessages(displayedMessages,false);return true;
        }
        if(!event.name().equals("NEW_MESSAGE")||!event.payload().has("message"))return false;
        var raw=event.payload().getAsJsonObject("message");long conversation=raw.get("conversationId").getAsLong(),version=liveGeneration;int epoch=lifecycle;
        ChatTasks.run(()->chatBUS.decodeLive(raw),message->{if(epoch!=lifecycle||version!=liveGeneration)return;
            if(message.senderId()==viewerId){var pending=pendingSends.entrySet().stream().filter(e->e.getValue().conversation()==conversation&&e.getValue().state().equals("Đang gửi…")&&e.getValue().message().content().equals(message.content())).findFirst();if(pending.isPresent()){deferredOwnEvents.computeIfAbsent(pending.get().getKey(),key->new ArrayList<>()).add(message);return;}}
            updateLivePreview(conversation,message);if(Objects.equals(selectedId,conversation)){
            contentRevision++;if(contextFocus!=null){setNewestVisible(true);return;}
            boolean end=isAtEnd();history.putIfAbsent(message.id(),message);if(message.senderId()==viewerId)receiptsLoaded.add(message.id());displayedMessages=sortedHistory();threadLoading=false;historyStarted=true;renderMessages(displayedMessages,end);if(!end)setNewestVisible(true);
        }},error->{if(epoch==lifecycle){sendError=ChatTasks.message(error);notice.setText(sendError);notice.setVisible(true);}});return true;
    }
    private void refreshMetadata(){
        if(metadataLoading){metadataAgain=true;return;}metadataLoading=true;long version=previewRevision;int epoch=lifecycle;
        ChatTasks.run(()->chatBUS.getConversationItems(viewerId),items->{metadataLoading=false;if(epoch!=lifecycle)return;if(version!=previewRevision){metadataAgain=false;refreshMetadata();return;}allItems=items;filterConversations();var item=selectedItem();if(item!=null){renderHeader(item);renderedHeader=item;updateSendPermission();}if(metadataAgain){metadataAgain=false;refreshMetadata();}},error->{metadataLoading=false;metadataAgain=false;});
    }

    private void finishRefresh() {
        if (refreshAgain) { refreshAgain = false; refresh(true, false); }
    }

    private void serverFailure(Throwable error) {
        if(!conversationListLoaded){listEmpty.setText("Không tải được danh sách trò chuyện.");((CardLayout)listCards.getLayout()).show(listCards,"EMPTY");}
        if(threadLoading){messages.removeAll();messages.add(ChatStyles.label("Không tải được tin nhắn.",13,false,ChatStyles.ERROR));messages.revalidate();messages.repaint();threadLoading=false;}
        if(renderedHeader==null){header.removeAll();header.add(ChatStyles.label("Không tải được hội thoại.",13,false,ChatStyles.ERROR));header.revalidate();header.repaint();}
        serverError.setText(ChatTasks.message(error));
        serverError.setVisible(true);
        sendError = ChatTasks.message(error);
        send.setEnabled(false);
        composer.setEnabled(false);
        revalidate();
    }

    private void sendRemote() {
        if (sending || selectedId == null || composer.getText().isBlank()) return;
        long id = selectedId;
        String text = composer.wireText();
        if(pendingSends.values().stream().anyMatch(p->p.conversation()==id&&p.message().content().equals(text)&&!p.state().startsWith("Không"))){sendError="Tin này đang chờ xác nhận. Không gửi lại để tránh trùng.";notice.setText(sendError);notice.setVisible(true);return;}
        pendingSends.values().removeIf(p->p.conversation()==id&&p.message().content().equals(text)&&p.state().startsWith("Không"));long mutationVersion=liveGeneration;drafts.remove(id);long temporary=nextPending--;var optimistic=new ThreadMessage(temporary,viewerId,currentUser.getFullName(),text,false,LocalDateTime.now(),List.of());pendingSends.put(temporary,new PendingSend(id,optimistic,"Đang gửi…"));composer.setWireText("");displayedMessages=sortedHistory();renderMessages(displayedMessages,true);
        int epoch = lifecycle;
        sending = true;
        updateSendPermission();
        ChatTasks.run(() -> chatBUS.sendRemoteMessage(id, viewerId, text), sent -> {
            if (epoch != lifecycle) return;
            sending = false;
            sendError = "";
            pendingSends.remove(temporary);var deferred=deferredOwnEvents.remove(temporary);if(mutationVersion!=liveGeneration){refresh(true,false);updateSendPermission();return;}contentRevision++;if(Objects.equals(selectedId,id)){history.put(sent.id(),vn.chat.user.net.RemoteChatData.withLiveReceipts(sent,vn.chat.user.net.ClientRuntime.chatReceipts()));receiptsLoaded.add(sent.id());if(deferred!=null)for(var other:deferred)if(other.id()!=sent.id())history.putIfAbsent(other.id(),other);displayedMessages=sortedHistory();renderMessages(displayedMessages,true);}updateLivePreview(id,sent);if(deferred!=null)for(var other:deferred)if(other.id()!=sent.id())updateLivePreview(id,other);updateSendPermission();

        }, error -> {
            if (epoch != lifecycle) return;
            sending = false;
            sendError = ChatTasks.message(error);
            if(Objects.equals(selectedId,id)){if(composer.getText().isEmpty())composer.setWireText(text);}else drafts.compute(id,(key,old)->old==null||old.isEmpty()?text:old);
            var deferred=deferredOwnEvents.remove(temporary);pendingSends.put(temporary,new PendingSend(id,optimistic,error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure?"Không gửi được":"Chưa xác nhận — không tự gửi lại"));if(deferred!=null)for(var other:deferred){if(Objects.equals(selectedId,id))history.putIfAbsent(other.id(),other);updateLivePreview(id,other);}if(Objects.equals(selectedId,id)){displayedMessages=sortedHistory();renderMessages(displayedMessages,false);}
            if (!(error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure))
                sendError += " Kiểm tra lịch sử trước khi gửi lại vì server có thể đã lưu tin.";
            notice.setText(sendError);
            notice.setVisible(true);
            updateSendPermission();
            if(!(error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure)){
                ChatTasks.run(()->chatBUS.reloadWindow(id,viewerId,20),page->{if(epoch==lifecycle&&Objects.equals(selectedId,id)&&contextFocus==null){page.messages().forEach(m->history.put(m.id(),m));displayedMessages=sortedHistory();renderMessages(displayedMessages,false);}},ignored->{});
            }
        });
    }

    private void loadOlder() {
        if(contextFocus!=null){loadContextSide(false);return;}
        if (loadingOlder || selectedId == null || historyCursor == null) return;
        long id = selectedId;
        String cursor = historyCursor;
        long revision=contentRevision;
        int epoch = lifecycle;
        loadingOlder = true;
        showPageLoading();
        older.setEnabled(false);
        ChatTasks.run(() -> chatBUS.getHistoryPage(id, viewerId, cursor), page -> {
            if (epoch != lifecycle) return;
            if(revision!=contentRevision)return;
            loadingOlder = false;
            if (!Objects.equals(id, selectedId)) return;
            historyCursor = page.nextCursor();
            for (var message : page.messages()) history.put(message.id(), message);
            contentRevision++;reloadCount=Math.max(reloadCount,history.size());
            displayedMessages = sortedHistory();
            older.setVisible(historyCursor != null);
            older.setEnabled(true);
            renderMessages(displayedMessages, false);
            loadThreadDetails(id,selectedItem()!=null&&selectedItem().type()==ConversationType.GROUP,remoteRequest,contentRevision);
        }, error -> {
            if (epoch != lifecycle) return;
            if(revision!=contentRevision)return;
            loadingOlder = false;
            older.setEnabled(true);
            clearPageLoading();
            // Cursor scope/expiry is a server error, never a reason to use local mock data.
            if (error instanceof vn.chat.user.net.ClientRuntime.RemoteFailure failure
                    && failure.code().equals("CONFLICT")) historyStarted = false;
            serverFailure(error);
        });
    }

    private void ackVisible() {
        if (!remote || selectedId == null || groupPage != null || !isShowing() || !isWindowActive()) return;
        var visible = messageScroll.getViewport().getViewRect();
        long conversation = selectedId;
        int epoch = lifecycle;
        for (Component component : messages.getComponents()) {
            if (!(component instanceof JComponent row)
                    || !(row.getClientProperty("messageId") instanceof Long id)
                    || !row.getBounds().intersects(visible)) continue;
            var message = displayedMessages.stream().filter(m -> m.id() == id && m.senderId() != viewerId)
                    .findFirst().orElse(null);
            if (message == null || message.content().startsWith("[E2EE: ") || readConfirmed.contains(id) || !reading.add(id)) continue;
            vn.chat.user.net.ClientRuntime.markMessagesReadForSession(runtimeSession, conversation, List.of(id))
                    .whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
                        if (epoch != lifecycle) return;
                        reading.remove(id);
                        if (error == null) {
                            readConfirmed.add(id);previewRevision++;
                            allItems=allItems.stream().map(c->c.id()==conversation?new ConversationItem(c.id(),c.type(),c.title(),c.online(),c.encrypted(),c.memberCount(),c.preview(),c.lastActivity(),Math.max(0,c.unreadCount()-1)):c).toList();filterConversations();
                            return;
                        }
                        Throwable cause = error;
                        while (cause.getCause() != null) cause = cause.getCause();
                        if (cause instanceof vn.chat.user.net.ClientRuntime.RemoteFailure failure
                                && (failure.code().equals("FORBIDDEN") || failure.code().equals("NOT_FOUND"))) {
                            // Historical messages from before joining may have no receipt for this user.
                            readConfirmed.add(id);
                            refresh(true, false);
                        } else {notice.setText("Chưa cập nhật được trạng thái đã đọc; sẽ thử lại sau.");notice.setVisible(true);}
                    }));
        }
    }

    private void filterConversations() {
        int previous = unreadConversationCount;
        unreadConversationCount = (int) allItems.stream()
                .filter(item -> item.unreadCount() > 0)
                .map(ConversationItem::id).distinct().count();
        firePropertyChange("unreadConversationCount", previous, unreadConversationCount);
        selecting = true;
        try {
            conversationModel.clear();
            String query = conversationSearch.getText().trim().toLowerCase(Locale.ROOT);
            conversationTabs.setVisible(query.isEmpty());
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
                    filterButtons[index].setEnabled(query.isEmpty());
                    filterButtons[index].setBackground(active ? ChatStyles.SOFT : ChatStyles.WHITE);
                    filterButtons[index].setForeground(active ? ChatStyles.ACCENT : ChatStyles.MUTED);
                    filterButtons[index].setFont(active ? AppFont.bold(11) : AppFont.regular(11));
                }
            }
            listEmpty.setText(viewerId <= 0 ? "Vui lòng đăng nhập để trò chuyện."
                    : !chatBUS.getAccountPermission(viewerId).allowed() ? "Tài khoản không khả dụng."
                    : allItems.isEmpty() ? "Chưa có cuộc trò chuyện" : "Không tìm thấy hội thoại");
            if(remote&&!conversationListLoaded){((CardLayout)listCards.getLayout()).show(listCards,"LOADING");}
            else if(remote&&!query.isEmpty()){
                globalSearch.query(conversationSearch.getText(),allItems);
                ((CardLayout)listCards.getLayout()).show(listCards,"SEARCH");
            }else{
                globalSearch.clearQuery();
                ((CardLayout) listCards.getLayout()).show(listCards, conversationModel.isEmpty() ? "EMPTY" : "LIST");
            }
        } finally {
            selecting = false;
        }
    }

    private ConversationItem selectedItem() {
        return selectedId == null ? null : allItems.stream().filter(item -> item.id() == selectedId).findFirst().orElse(temporaryConversation!=null&&temporaryConversation.id()==selectedId?temporaryConversation:null);
    }
    private void dismissTemporaryConversation(){
        if(temporaryConversation==null||!Objects.equals(selectedId,temporaryConversation.id()))return;
        drafts.put(selectedId,composer.wireText());selectedId=null;temporaryConversation=null;
        remoteRequest++;jumpRequest++;contentRevision++;refreshing=false;refreshAgain=false;threadLoading=false;
        displayedMessages=List.of();displayedEvents=List.of();history.clear();historyStarted=false;
        ((CardLayout)content.getLayout()).show(content,"EMPTY");
    }

    private void renderHeader(ConversationItem item) {
        header.removeAll();
        header.add(new ChatStyles.Avatar(item.title(), 40, item.type() == ConversationType.GROUP,item.online()), BorderLayout.WEST);
        JPanel texts = ChatStyles.panel(new GridLayout(2, 1, 0, 6), ChatStyles.WHITE);
        texts.add(ChatStyles.label(item.title(), 17, true, ChatStyles.TEXT));
        String detail = item.type() == ConversationType.DIRECT ? item.online() ? "Đang online" : "Offline"
                : item.memberCount() + " thành viên";
        headerState = ChatStyles.label(detail, 11, false, item.online() ? ChatStyles.GREEN : ChatStyles.MUTED);
        texts.add(headerState);
        header.add(texts, BorderLayout.CENTER);
        JPanel actions = ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), ChatStyles.WHITE);
        actions.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        JButton search = ChatStyles.iconButton("header-search", 34, 30, "Tìm tin nhắn", ChatStyles.WHITE);

        searchButton = search;
        search.setBackground(searchDock != null ? ChatStyles.SOFT : ChatStyles.WHITE);
        search.addActionListener(event -> openSearchPanel());
        JButton more = ChatStyles.iconButton("more", 30, 30, "Tùy chọn hội thoại", ChatStyles.WHITE);
        more.setName("chatConversationMore");
        more.addActionListener(event -> {
            if (item.type() == ConversationType.GROUP) {
                JPopupMenu groupMenu = ChatStyles.groupPopup();
                ChatStyles.groupMenuItem(groupMenu, "Quản lý nhóm", "u11-members", false,
                        () -> openGroupManagement(item.id()));
                ChatStyles.groupMenuItem(groupMenu,"Xóa lịch sử phía tôi","u09-clear",false,()->showMessageConfirmation(MessageSearchDeletePanel.Confirmation.CLEAR_HISTORY));
                ChatStyles.groupMenuItem(groupMenu, "Làm mới", null, false, () -> refresh(true, false));
                ChatStyles.showGroupPopup(groupMenu, more);
                return;
            }
            more.setEnabled(false);int menuGeneration=lifecycle;
            ChatTasks.run(()->{
                Long peer=chatBUS.getDirectPeerId(item.id(),viewerId);
                if(peer==null){chatBUS.getConversationItems(viewerId);peer=chatBUS.getDirectPeerId(item.id(),viewerId);}
                if(peer==null)throw new IllegalStateException("Không xác định được người trong hội thoại. Vui lòng mở lại.");
                return new DirectMenuState(peer,relationshipBus.load(viewerId));
            },state->{
            more.setEnabled(true);if(menuGeneration!=lifecycle||!more.isShowing()||!Objects.equals(selectedId,item.id()))return;
            JPopupMenu menu = ChatStyles.groupPopup();menu.setName("directChatMenu");
            ChatStyles.groupMenuItem(menu, "Tìm tin nhắn", "u09-menu-search", false,
                    this::openSearchPanel);
            ChatStyles.groupMenuItem(menu, "Xóa lịch sử phía tôi", "u09-clear", false,
                    () -> {
                        closeSearchPanel(); doLayout();
                        showMessageConfirmation(MessageSearchDeletePanel.Confirmation.CLEAR_HISTORY);
                    });
            ChatStyles.groupMenuItem(menu,"Hủy kết bạn","u09-person",false,()->relationshipAction(item.id(),"FRIEND_REMOVE")).setEnabled(state.snapshot().friends().stream().anyMatch(p->p.id()==state.peer()));
            ChatStyles.groupMenuItem(menu,state.snapshot().blocked().stream().anyMatch(p->p.id()==state.peer())?"Bỏ chặn":"Chặn","u09-block",false,()->relationshipAction(item.id(),"BLOCK"));
            ChatStyles.groupMenuItem(menu, "Báo spam", "u09-spam", true, () -> openSpamForm(null));
            ChatStyles.showGroupPopup(menu, more);
            },error->{more.setEnabled(true);if(menuGeneration==lifecycle&&more.isShowing())JOptionPane.showMessageDialog(this,ChatTasks.message(error),"Không tải được trạng thái",JOptionPane.ERROR_MESSAGE);});
        });
        actions.add(search);
        if (item.type() == ConversationType.GROUP) {
            JButton members = ChatStyles.iconButton("u11-members", 34, 30, "Thành viên nhóm", ChatStyles.WHITE);
            members.addActionListener(event -> {
                openGroupManagement(item.id());
                if (groupPage != null) groupPage.showMembers();
            });
            actions.add(members);
        }
        actions.add(more);
        header.add(actions, BorderLayout.EAST);
        header.revalidate();
        header.repaint();
    }

    private void updateSendPermission() {
        if(remote&&!serverError.getText().isEmpty()){send.setEnabled(false);composer.setEnabled(false);return;}
        if (selectedId == null) {
            send.setEnabled(false);
            return;
        }
        SendPermission permission = chatBUS.getSendPermission(selectedId, viewerId);
        ConversationItem item = selectedItem();
        DirectState state = item != null && item.type() == ConversationType.DIRECT
                ? chatBUS.getDirectState(selectedId, viewerId) : DirectState.READY;
        if (headerState != null && item != null && item.type() == ConversationType.DIRECT) {
            headerState.setText(switch (state) {
                case BLOCKED -> "Đã chặn";
                case BLOCKED_BY_PEER -> "Không thể nhắn tin";
                case NOT_FRIENDS -> "Chưa kết bạn";
                case UNAVAILABLE -> "Tài khoản không khả dụng";
                case READY -> item.online() ? "Đang online" : "Offline";
            });
            headerState.setForeground(state == DirectState.READY && item.online() ? ChatStyles.GREEN : ChatStyles.MUTED);
        }
        composer.setEnabled(permission.allowed());
        emoji.setEnabled(permission.allowed()&&!emojiLoading);
        send.setEnabled(permission.allowed() && !sending && !composer.getText().isBlank());
        boolean locked = !permission.allowed();
        String peerName=item==null?"người này":item.title();peerName=peerName.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
        String lockedTitle=switch(state){case BLOCKED->"Bạn đã chặn "+peerName;case BLOCKED_BY_PEER->"Hiện không thể nhắn tin với "+peerName;case NOT_FRIENDS->"Bạn và "+peerName+" chưa là bạn bè";default->"Hiện không thể nhắn tin trong cuộc trò chuyện này";};
        String lockedDetail=switch(state){case BLOCKED->"Hai bạn không thể gửi tin nhắn cho nhau trong cuộc trò chuyện này.<br>Bỏ chặn không tự khôi phục quan hệ bạn bè.";case NOT_FRIENDS->"Hãy kết bạn để tiếp tục gửi tin nhắn. Lịch sử trò chuyện vẫn được giữ.";default->"Bạn vẫn có thể xem lại lịch sử trò chuyện.";};
        lockedMessage.setText("<html><center><b>"+lockedTitle+"</b><br>"+lockedDetail+"</center></html>");unblockAction.setVisible(locked&&state==DirectState.BLOCKED);unblockAction.setEnabled(!relationshipBusy);
        if(!selectingMessages)((CardLayout)threadFooter.getLayout()).show(threadFooter,locked?"LOCKED_NOTICE":"COMPOSER");
        ((CardLayout) composerCards.getLayout()).show(composerCards, locked ? "LOCKED" : "EDIT");
        composerEditor.setFill(locked ? new Color(0xF7F4F1) : ChatStyles.WHITE);
        restrictedHint.setText(switch (state) {
            case BLOCKED -> "Bỏ chặn và kết bạn để nhắn tin.";
            case BLOCKED_BY_PEER -> "Hiện không thể nhắn tin với người này.";
            case NOT_FRIENDS -> "Kết bạn để tiếp tục trò chuyện.";
            default -> "Hiện không thể gửi tin nhắn.";
        });
        restrictedHint.setToolTipText(permission.reason());
        socialAction.setText(state == DirectState.BLOCKED ? "Bỏ chặn" : "Kết bạn");
        socialAction.setVisible(locked && (state == DirectState.BLOCKED || state == DirectState.NOT_FRIENDS));
        boolean inlineReason = state == DirectState.BLOCKED || state == DirectState.BLOCKED_BY_PEER || state == DirectState.NOT_FRIENDS;
        String text = locked ? inlineReason ? "" : permission.reason() : sendError;
        notice.setForeground(permission.allowed() && sendError.isEmpty() ? ChatStyles.MUTED : ChatStyles.ERROR);
        notice.setText(text);
        notice.setVisible(!text.isEmpty());
        notice.getParent().revalidate();
    }

    private void sendDraft() {
        if(remote){sendRemote();return;}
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

    private record TimelineEntry(LocalDateTime time, long id, ThreadMessage message, GroupEvent event) {}

    private long messageRender;
    private void renderMessages(List<ThreadMessage> thread, boolean toEnd) {
        if(remote&&(threadLoading||!historyStarted))return; // Only an authoritative history result may render an empty state.
        long renderToken=++messageRender;
        pageSkeleton=null;inlineReceiptId=null;
        if((!remote||contextFocus==null||contextAfter==null)&&!thread.isEmpty()){
            var last=thread.stream().max(Comparator.comparing(ThreadMessage::createdAt,Comparator.nullsFirst(Comparator.naturalOrder())).thenComparingLong(ThreadMessage::id)).orElseThrow();
            if(last.senderId()==viewerId)inlineReceiptId=last.id();
        }
        if(selectingMessages)showSelectionToolbar();
        Long renderedConversation = selectedId;
        long renderRevision=contentRevision;
        int oldPosition = messageScroll.getVerticalScrollBar().getValue();
        messages.removeAll();
        List<TimelineEntry> timeline = new ArrayList<>();
        for (ThreadMessage message : thread) timeline.add(new TimelineEntry(message.createdAt(), message.id(), message, null));
        for (GroupEvent event : displayedEvents) timeline.add(new TimelineEntry(event.getCreatedAt(), event.getId(), null, event));
        timeline.sort(Comparator.comparing(TimelineEntry::time, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(TimelineEntry::id).thenComparing(entry -> entry.event() == null ? 1 : 0));
        if (timeline.isEmpty()) {
            JLabel empty = ChatStyles.label("Chưa có tin nhắn. Hãy bắt đầu cuộc trò chuyện!", 13, false, ChatStyles.MUTED);
            empty.setHorizontalAlignment(SwingConstants.CENTER);
            messages.add(Box.createVerticalStrut(60));
            messages.add(fullWidthMessageRow(empty));
        } else {
            LocalDate lastDate = null;
            for (TimelineEntry entry : timeline) {
                LocalDate date = entry.time() == null ? null : entry.time().toLocalDate();
                if (!Objects.equals(date, lastDate)) {
                    String dayText = date == null ? "" : (date.equals(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))
                            ? "Hôm nay · " : "") + DATE.format(date);
                    JLabel day = ChatStyles.label(dayText, 11, false, ChatStyles.MUTED);
                    day.setHorizontalAlignment(SwingConstants.CENTER);
                    day.setBorder(BorderFactory.createEmptyBorder(12, 0, 16, 0));
                    messages.add(fullWidthMessageRow(day));
                    lastDate = date;
                }
                if (entry.event() != null) {
                    messages.add(buildGroupEvent(entry.event()));
                    messages.add(Box.createVerticalStrut(12));
                } else {
                    JPanel row=buildMessage(entry.message());
                    if(java.util.Objects.equals(highlightedMessage,entry.message().id())){row.setName("focusedMessage_"+entry.message().id());highlightMessageContainers(row);row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,5,0,0,ChatStyles.ACCENT),row.getBorder()));}
                    messages.add(row);
                    messages.add(Box.createVerticalStrut(entry.message().senderId() == viewerId ? 6 : 16));
                }
            }
        }
        messages.add(Box.createVerticalGlue());
        messages.revalidate();
        messageScroll.validate();messages.doLayout();
        if(scrollToFocus)revealHighlightedMessage();
        messages.repaint();
        SwingUtilities.invokeLater(() -> {
            if (renderToken!=messageRender||threadLoading||renderRevision!=contentRevision||!Objects.equals(renderedConversation, selectedId)) return;
            messageScroll.validate();messages.doLayout();
            if(scrollToFocus&&highlightedMessage!=null){if(revealHighlightedMessage())scrollToFocus=false;}
            else if (toEnd) scrollToEnd();
            else messageScroll.getVerticalScrollBar().setValue(oldPosition);
            ackVisible();
        });
    }

    private void highlightMessageContainers(Component component){
        if(component instanceof ChatStyles.RoundedPanel)return; // Keep the bubble's own highlight.
        if(component instanceof JPanel panel){panel.setBackground(new Color(0xFFF1C7));panel.setOpaque(true);}
        if(component instanceof Container container)for(Component child:container.getComponents())highlightMessageContainers(child);
    }

    private boolean revealHighlightedMessage(){
        for(Component row:messages.getComponents())if(row instanceof JComponent c&&Objects.equals(c.getClientProperty("messageId"),highlightedMessage)&&row.getWidth()>0&&row.getHeight()>0){
            messages.scrollRectToVisible(row.getBounds());return true;
        }
        return false;
    }
    private JPanel buildGroupEvent(GroupEvent event) {
        JPanel row = ChatStyles.panel(new BorderLayout(0, 10), ChatStyles.CANVAS);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setBorder(BorderFactory.createEmptyBorder(4, 26, 4, 26));
        JPanel eventRow = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.CANVAS);
        eventRow.add(eventRule(), BorderLayout.WEST);
        eventRow.add(eventRule(), BorderLayout.EAST);
        ChatStyles.RoundedPanel pill = new ChatStyles.RoundedPanel(new BorderLayout(), new Color(0xF4F1EF), false, 34);
        pill.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JTextPane text = new JTextPane();
        text.setText(switch(event.getContent()){
            case "New encrypted group" -> "Nhóm mã hóa đã được tạo";
            case "Member added; key rotated" -> "Đã thêm thành viên và đổi khóa nhóm";
            case "Member removed; key rotated" -> "Đã xóa thành viên và đổi khóa nhóm";
            case "Admin transferred on approved leave" -> "Đã chuyển quyền quản trị khi rời nhóm";
            case "Member left; remaining device rotated key" -> "Thành viên đã rời nhóm và khóa nhóm đã đổi";
            default -> event.getContent();
        });
        text.setFont(AppFont.regular(11)); text.setForeground(ChatStyles.MUTED);
        text.setEditable(false); text.setOpaque(false); text.setBorder(null);
        javax.swing.text.SimpleAttributeSet attributes = new javax.swing.text.SimpleAttributeSet();
        javax.swing.text.StyleConstants.setAlignment(attributes, javax.swing.text.StyleConstants.ALIGN_CENTER);
        text.getStyledDocument().setParagraphAttributes(0, text.getDocument().getLength(), attributes, false);
        int width = Math.max(120, messageScroll.getViewport().getWidth() - 156);
        text.setSize(new Dimension(width, Integer.MAX_VALUE));
        text.setPreferredSize(new Dimension(width, Math.max(18, text.getPreferredSize().height)));
        pill.add(text, BorderLayout.CENTER);
        eventRow.add(pill, BorderLayout.CENTER);
        row.add(eventRow, BorderLayout.CENTER);
        JLabel time = ChatStyles.label(TIME.format(event.getCreatedAt()), 10, false, ChatStyles.MUTED);
        time.setHorizontalAlignment(SwingConstants.CENTER);
        row.add(time, BorderLayout.SOUTH);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private JPanel eventRule() {
        JPanel slot = ChatStyles.panel(new GridBagLayout(), ChatStyles.CANVAS);
        JPanel line = ChatStyles.panel(null, ChatStyles.LINE);
        line.setPreferredSize(new Dimension(30, 1)); slot.add(line);
        return slot;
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
        int presentationWidth = selectingMessages ? 304 : searchDock != null ? 340 : own ? 316 : 302;
        int width = Math.max(160, Math.min(presentationWidth, Math.max(available, 300) - 64));
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        row.putClientProperty("messageId",message.id());
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setBorder(BorderFactory.createEmptyBorder(0, incomingGroup ? 8 : 32, 0, 16));
        JPanel column = ChatStyles.panel(new BorderLayout(0, 5), ChatStyles.CANVAS);
        if (!own && selected != null && selected.type() == ConversationType.GROUP) column.add(ChatStyles.label(message.senderName(), 11, true, ChatStyles.MUTED), BorderLayout.NORTH);
        ChatStyles.RoundedPanel bubble = new ChatStyles.RoundedPanel(new BorderLayout(),
                Objects.equals(highlightedMessage,message.id())?new Color(0xFFE7B2):message.recalled() ? ChatStyles.SOFT : own ? ChatStyles.PEACH : ChatStyles.WHITE, !own);
        bubble.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        if(Objects.equals(highlightedMessage,message.id()))bubble.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ChatStyles.ACCENT,2,true),bubble.getBorder()));
        JTextPane text = EmojiTextPane.message(message.content(), message.recalled() ? ChatStyles.MUTED : ChatStyles.TEXT,Objects.equals(highlightedMessage,message.id())?highlightedKeyword:"");
        if (message.recalled()) text.setFont(AppFont.italic(13));
        text.setFocusable(true);
        JPopupMenu messageMenu = ChatStyles.groupPopup();
        if (own) ChatStyles.groupMenuItem(messageMenu, "Thông tin tin nhắn", "u09-message-info", false,
                () -> showReceipts(message));
        ChatStyles.groupMenuItem(messageMenu, "Chọn tin nhắn", "u09-select", false, () -> beginMessageSelection(message.id()));
        ChatStyles.groupMenuItem(messageMenu, "Xóa phía tôi", "u09-delete", true, () -> {
            beginMessageSelection(message.id()); showMessageConfirmation(MessageSearchDeletePanel.Confirmation.DELETE_FOR_ME);
        });
        if (own && !message.recalled()) ChatStyles.groupMenuItem(messageMenu, "Thu hồi", "u09-recall", true, () -> {
            beginMessageSelection(message.id()); showMessageConfirmation(MessageSearchDeletePanel.Confirmation.RECALL);
        });
        if (!own) ChatStyles.groupMenuItem(messageMenu, "Báo spam", "u09-spam", true, () -> openSpamForm(message));
        JMenuItem copy = ChatStyles.groupMenuItem(messageMenu, "Sao chép", null, false,
                () -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(message.content()), null));
        copy.setEnabled(!message.recalled());
        if(remote)for(Component c:messageMenu.getComponents())if(c instanceof JMenuItem i && !java.util.Set.of("Thông tin tin nhắn","Sao chép","Chọn tin nhắn","Xóa phía tôi","Thu hồi","Báo spam").contains(i.getText()))i.setEnabled(false);
        if(message.id()<0)for(Component action:messageMenu.getComponents())if(action instanceof JMenuItem menuItem&&!menuItem.getText().equals("Sao chép"))menuItem.setEnabled(false);
        text.setComponentPopupMenu(messageMenu);
        bubble.setComponentPopupMenu(messageMenu);
        text.setSize(new Dimension(width - 24, Integer.MAX_VALUE));
        int height = Math.max(20, text.getPreferredSize().height);
        bubble.add(text, BorderLayout.CENTER);
        bubble.setPreferredSize(new Dimension(width, height + 20));
        JPanel bubbleRow = ChatStyles.panel(new BorderLayout(6, 0), ChatStyles.CANVAS);
        JButton more = ChatStyles.iconButton("u11-more", 24, 28, "Tùy chọn tin nhắn", ChatStyles.SOFT);
        JPanel moreSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
        moreSlot.setPreferredSize(new Dimension(24, 28));
        moreSlot.add(more, BorderLayout.NORTH);
        more.setVisible(false);
        more.addActionListener(event -> ChatStyles.showGroupPopup(messageMenu, more));
        bubbleRow.add(bubble, BorderLayout.CENTER);
        bubbleRow.add(moreSlot, own ? BorderLayout.WEST : BorderLayout.EAST);
        MouseAdapter hover = new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) { more.setVisible(!selectingMessages); }
            @Override public void mouseExited(MouseEvent event) {
                SwingUtilities.invokeLater(() -> {
                    if (!messageMenu.isVisible() && bubbleRow.getMousePosition(true) == null) more.setVisible(false);
                });
            }
        };
        for (Component target : new Component[]{bubbleRow, bubble, text, more, moreSlot}) target.addMouseListener(hover);
        messageMenu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent event) { more.setVisible(true); }
            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent event) {
                more.setVisible(bubbleRow.getMousePosition(true) != null);
            }
            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent event) { popupMenuWillBecomeInvisible(event); }
        });
        column.add(bubbleRow, BorderLayout.CENTER);
        JPanel metadata = ChatStyles.panel(new BorderLayout(0, 0), ChatStyles.CANVAS);
        JLabel time = ChatStyles.label(message.createdAt() == null ? "" : TIME.format(message.createdAt()), 10, false, ChatStyles.MUTED);
        time.setHorizontalAlignment(own ? SwingConstants.RIGHT : SwingConstants.LEFT);
        metadata.add(time, BorderLayout.NORTH);
        if (own && (Objects.equals(inlineReceiptId,message.id())||pendingSends.containsKey(message.id()))) {
            JPanel status = ChatStyles.panel(new GridLayout(0, 1), ChatStyles.CANVAS);
            status.setName("inlineReceipt_"+message.id());
            if(receiptErrors.contains(message.id())){JLabel error=ChatStyles.label("Chưa tải được trạng thái",10,false,ChatStyles.MUTED);error.setHorizontalAlignment(SwingConstants.RIGHT);status.add(error);}
            else if(pendingSends.containsKey(message.id())){JLabel pending=ChatStyles.label(pendingSends.get(message.id()).state(),10,false,ChatStyles.MUTED);pending.setHorizontalAlignment(SwingConstants.RIGHT);status.add(pending);}
            else if(remote&&!receiptsLoaded.contains(message.id())){var skeleton=new LoadingSkeleton(LoadingSkeleton.Kind.LINE,1);skeleton.setPreferredSize(new Dimension(82,20));JPanel slot=ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT,0,0),ChatStyles.CANVAS);slot.add(skeleton);status.add(slot);}
            else{JLabel details=ChatStyles.label(inlineStatus(message.receipts()),10,false,ChatStyles.MUTED);details.setHorizontalAlignment(SwingConstants.RIGHT);status.add(details);}
            metadata.add(status, BorderLayout.CENTER);
        }
        column.add(metadata, BorderLayout.SOUTH);
        if (selectingMessages && message.id()>0) {
            JCheckBox selection = searchUI.createSelectionBox();
            selection.setSelected(selectedMessageIds.contains(message.id()));
            if (selection.isSelected()) bubble.setBorder(BorderFactory.createCompoundBorder(
                    searchUI.selectionOutline(), bubble.getBorder()));
            selection.addActionListener(event -> {
                if (selection.isSelected()) selectedMessageIds.add(message.id()); else selectedMessageIds.remove(message.id());
                showSelectionToolbar(); renderMessages(displayedMessages, false);
            });
            row.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 16));
            JPanel checkSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
            checkSlot.setPreferredSize(new Dimension(48, 20)); checkSlot.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
            checkSlot.add(selection, BorderLayout.NORTH); row.add(checkSlot, BorderLayout.WEST);
            JPanel selectedRow = ChatStyles.panel(new BorderLayout(), ChatStyles.CANVAS);
            selectedRow.add(column, own ? BorderLayout.EAST : BorderLayout.WEST);
            row.add(selectedRow, BorderLayout.CENTER);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
            return row;
        }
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
        if(message.id()<0)return;
        if (selectedId == null || !chatBUS.canViewConversation(selectedId, viewerId)) return;
        ThreadMessage latest = (remote ? displayedMessages : chatBUS.getThread(selectedId, viewerId)).stream()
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
        people.setName("receiptPeople");
        people.setLayout(new BoxLayout(people, BoxLayout.Y_AXIS));
        if(remote&&receipts.isEmpty())people.add(new LoadingSkeleton(LoadingSkeleton.Kind.LIST,2));else fillReceiptPeople(people,receipts);
        JScrollPane peopleScroll = new JScrollPane(people);
        peopleScroll.setBorder(null);
        peopleScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        rows.add(peopleScroll, BorderLayout.CENTER);
        body.add(rows, BorderLayout.CENTER);
        dialog.setContentPane(body);
        dialog.getRootPane().putClientProperty("u09.receipt",true);
        dialog.getRootPane().putClientProperty("u09.receiptOwner",this);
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
        if(remote){
            long conversation=selectedId;int epoch=lifecycle;
            ChatTasks.run(()->chatBUS.loadReceipts(conversation,viewerId,List.of(latest)),loaded->{
                if(epoch!=lifecycle||!dialog.isDisplayable()||!Objects.equals(selectedId,conversation))return;
                var current=displayedMessages.stream().filter(m->m.id()==latest.id()).findFirst();
                if(current.isEmpty()){dialog.dispose();return;}
                var row=vn.chat.user.net.RemoteChatData.withLiveReceipts(loaded.get(0),vn.chat.user.net.ClientRuntime.chatReceipts());
                receiptsLoaded.add(row.id());receiptErrors.remove(row.id());if(history.containsKey(row.id()))history.put(row.id(),row);
                fillReceiptPeople(people,row.receipts());
                dialog.setSize(448,Math.min(540,150+Math.max(1,row.receipts().size())*66));
                displayedMessages=sortedHistory();renderMessages(displayedMessages,false);
            },error->{if(epoch==lifecycle&&dialog.isDisplayable()){if(receipts.isEmpty())people.removeAll();else fillReceiptPeople(people,receipts);people.add(ChatStyles.text("Chưa cập nhật được trạng thái: "+ChatTasks.message(error),ChatStyles.ERROR));people.revalidate();people.repaint();}});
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

    private void fillReceiptPeople(JPanel people,List<ReceiptDetail> receipts){
        people.removeAll();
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
        people.revalidate();people.repaint();
    }
    private static String inlineStatus(List<ReceiptDetail> receipts){
        if(receipts.size()==1)return statusText(receipts.get(0).status());
        long read=receipts.stream().filter(r->r.status()==MessageStatus.READ).count();
        long delivered=receipts.stream().filter(r->r.status()!=MessageStatus.SENT).count();
        return read>0?"Đã đọc "+read+"/"+receipts.size():delivered>0?"Đã nhận "+delivered+"/"+receipts.size():"Đã gửi";
    }
    private void showEmoji() {
        if(emojiLoading||!composer.isEnabled())return;
        emojiLoading=true;emoji.setEnabled(false);Long conversation=selectedId;int generation=lifecycle;
        ChatTasks.run(EmojiPicker::catalogueSize,count->{emojiLoading=false;if(generation!=lifecycle)return;updateSendPermission();if(isShowing()&&Objects.equals(selectedId,conversation)&&composer.isEnabled())EmojiPicker.show(emoji,value->{composer.replaceSelection(value);composer.requestFocusInWindow();});},error->{emojiLoading=false;if(generation==lifecycle){updateSendPermission();JOptionPane.showMessageDialog(this,"Không tải được bảng emoji.");}});
    }

    private boolean emojiLoading;
    private boolean relationshipBusy;
    private record DirectMenuState(long peer,vn.chat.user.bus.FriendBUS.Snapshot snapshot){}
    private final vn.chat.user.bus.FriendBUS relationshipBus=new vn.chat.user.bus.FriendBUS();
    private void relationshipAction(long conversation,String requested){
        if(relationshipBusy)return;
        Long peer=chatBUS.getDirectPeerId(conversation,viewerId);if(peer==null)return;
        relationshipBusy=true;int generation=lifecycle;
        ChatTasks.run(()->relationshipBus.load(viewerId),snapshot->{
            relationshipBusy=false;if(generation!=lifecycle||!isShowing()||!Objects.equals(selectedId,conversation))return;
            boolean blocked=snapshot.blocked().stream().anyMatch(p->p.id()==peer);
            String command=requested.equals("BLOCK")?(blocked?"USER_UNBLOCK":"USER_BLOCK"):requested;
            if(command.equals("FRIEND_REMOVE")&&snapshot.friends().stream().noneMatch(p->p.id()==peer)){
                JOptionPane.showMessageDialog(this,"Hai bạn hiện không còn là bạn bè.");refresh(true,false);return;
            }
            String title=command.equals("FRIEND_REMOVE")?"Hủy kết bạn":command.equals("USER_BLOCK")?"Chặn":"Bỏ chặn";
            String detail=command.equals("USER_BLOCK")?"Chặn sẽ đồng thời hủy kết bạn. Lịch sử vẫn được giữ.":command.equals("USER_UNBLOCK")?"Bỏ chặn không tự khôi phục quan hệ bạn bè.":"Lịch sử vẫn được giữ. Hai bạn cần kết bạn lại để gửi tin.";
            if(JOptionPane.showConfirmDialog(this,detail,title,JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            relationshipBusy=true;
            ChatTasks.run(()->{if(command.equals("USER_UNBLOCK"))relationshipBus.unblock(viewerId,peer);else relationshipBus.unfriendOrBlock(viewerId,peer,command.equals("USER_BLOCK"));return true;},ok->{relationshipBusy=false;if(generation==lifecycle){refresh(true,false);JOptionPane.showMessageDialog(this,"Đã "+title.toLowerCase(java.util.Locale.ROOT)+".");}},error->{relationshipBusy=false;if(generation==lifecycle){refresh(true,false);JOptionPane.showMessageDialog(this,ChatTasks.message(error),title,JOptionPane.ERROR_MESSAGE);}});
        },error->{relationshipBusy=false;if(generation==lifecycle)JOptionPane.showMessageDialog(this,ChatTasks.message(error),"Không tải được trạng thái",JOptionPane.ERROR_MESSAGE);});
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
            public void changedUpdate(DocumentEvent event) { /* Emoji styling does not change the draft text. */ }
        };
    }

    @Override public void addNotify() {
        super.addNotify();
        if(searchDock!=null)searchUI.resume();
        refreshTimer.start();
        if(remote && packetSubscription==null){packetSubscription=vn.chat.user.net.ClientRuntime.listenPackets(event->{if(realtimeEvent(event))return;if(java.util.Set.of("MESSAGE_RECALLED","MESSAGES_DELETED","HISTORY_CLEARED").contains(event.name())){chatBUS.observeMutation(event.payload());invalidateContent();return;}if(event.name().equals("E2EE_KEYS_ERROR")){serverError.setText("Thiết bị này chưa sẵn sàng cho tin nhắn mã hóa.");serverError.setVisible(true);return;}if(event.name().equals("CHAT_SYNC_ERROR")){notice.setText(event.payload().get("message").getAsString());notice.setVisible(true);return;}if(java.util.Set.of("NEW_MESSAGE","RECEIPT_UPDATED","GROUP_UPDATED","E2EE_GROUP_UPDATED","E2EE_LEAVE_REQUESTED","E2EE_KEYS_UNLOCKED","FRIEND_UPDATED","USER_UPDATED","USER_STATUS_CHANGED").contains(event.name())){if(java.util.Set.of("NEW_MESSAGE","GROUP_UPDATED","E2EE_GROUP_UPDATED","E2EE_LEAVE_REQUESTED","E2EE_KEYS_UNLOCKED","FRIEND_UPDATED","USER_UPDATED").contains(event.name()))globalSearch.refresh();refresh(true,false);}});stateSubscription=vn.chat.user.net.ClientRuntime.listen(name->{if(name.equals("CONNECTION_LOST")||name.equals("ACCOUNT_LOCKED"))serverFailure(new IllegalStateException("Mất kết nối hoặc phiên đăng nhập không còn hiệu lực. Vui lòng đăng nhập lại."));});refresh(true,false);}
    }

    @Override public void removeNotify() {
        if(liveSearchRefresh!=null)liveSearchRefresh.stop();
        deferredOwnEvents.clear();
        if(sending){pendingSends.replaceAll((id,p)->p.state().equals("Đang gửi…")?new PendingSend(p.conversation(),p.message(),"Chưa xác nhận — màn hình đã đóng"):p);sending=false;}
        metadataLoading=false;metadataAgain=false;
        refreshTimer.stop();
        for(Window window:Window.getWindows())if(window instanceof JDialog dialog&&dialog.getRootPane().getClientProperty("u09.receiptOwner")==this)dialog.dispose();
        globalSearch.close();
        searchUI.closePopover();jumpRequest++;
        lifecycle++; refreshing=false;refreshAgain=false;sending=false;loadingOlder=false;reading.clear();
        for(AutoCloseable listener:new AutoCloseable[]{packetSubscription,stateSubscription})if(listener!=null)try{listener.close();}catch(Exception ignored){}
        packetSubscription=null;stateSubscription=null;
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
            avatar.add(new ChatStyles.Avatar(item.title(), 36, item.type() == ConversationType.GROUP,item.online()), BorderLayout.NORTH);
            row.add(avatar, BorderLayout.WEST);
            JPanel texts = ChatStyles.panel(null, background);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            texts.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
            JLabel title=ChatStyles.label(item.title(),13,true,ChatStyles.TEXT);title.setAlignmentX(Component.LEFT_ALIGNMENT);title.setMinimumSize(new Dimension(0,title.getPreferredSize().height));title.setMaximumSize(new Dimension(Integer.MAX_VALUE,title.getPreferredSize().height));texts.setMinimumSize(new Dimension(0,0));texts.add(title);
            texts.add(Box.createVerticalStrut(5));
            texts.add(new SingleLinePreview(item.preview()));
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
