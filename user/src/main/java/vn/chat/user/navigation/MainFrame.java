package vn.chat.user.navigation;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.account.ChatMeWindowChrome;
import vn.chat.user.gui.account.ProfilePanel;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.friend.FriendListPanel;
import vn.chat.user.gui.friend.FriendUi;
import vn.chat.user.gui.friend.FriendState;
import vn.chat.user.gui.friend.FriendRequestPanel;
import vn.chat.user.gui.friend.RequestState;
import vn.chat.user.gui.friend.SearchState;
import vn.chat.user.gui.friend.U08State;
import vn.chat.user.gui.friend.UserSearchPanel;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** Khung ChatMe: thanh tiêu đề và điều hướng trò chuyện đồng bộ với các màn hình người dùng. */
public class MainFrame extends JFrame {
    private static final Color PEACH = new Color(0xEDB48C);
    private static final Color NAV = new Color(0xF5CDAA);
    private static final Color ACCENT = new Color(0xA64418);
    private static final Color INK = new Color(0x332821);
    private final User currentUser;
    private final CardLayout navigation = new CardLayout();
    private final JPanel pages = new JPanel(navigation);
    private final Map<String, NavButton> buttons = new LinkedHashMap<>();
    private final java.util.List<JLabel> chatUnreadBadges = new java.util.ArrayList<>();
    private final java.util.List<JLabel> incomingRequestBadges = new java.util.ArrayList<>();
    private final IncomingRequestCounter requestCounter;
    private final Timer requestCountTimer;
    private AutoCloseable requestPacketSubscription;
    public enum Screen { CHAT, FRIENDS, REQUESTS, SEARCH, PROFILE, SETTINGS }
    private JPanel sidebar;
    private Screen currentScreen;
    private final ChatPanel chatPanel;
    private final ProfilePanel profilePanel;
    private AutoCloseable runtimeSubscription;

    public MainFrame(User user) {
        this(user, null, null, null, null);
    }

    public MainFrame(User user, FriendState preview) {
        this(user, preview, null, null, null);
    }

    public MainFrame(User user, RequestState preview) {
        this(user, null, preview, null, null);
    }

    public MainFrame(User user, SearchState preview) {
        this(user, null, null, preview, null);
    }

    public MainFrame(User user, U08State preview) { this(user, null, null, null, preview); }

    private MainFrame(User user, FriendState friendPreview, RequestState requestPreview, SearchState searchPreview, U08State u08Preview) {
        super("ChatMe");
        currentUser = user;
        setName("ChatMeMain");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1280, 800);
        setMinimumSize(new Dimension(960, 640));
        setLocationRelativeTo(null);
        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(Color.WHITE);
        setContentPane(shell);
        ChatMeWindowChrome.install(this);
        JPanel workspace = new JPanel(new BorderLayout());
        sidebar = buildSidebar(); sidebar.setName("moduleNavigation");
        workspace.add(sidebar, BorderLayout.WEST);
        chatPanel = new ChatPanel(currentUser); profilePanel = new ProfilePanel(currentUser);
        pages.add(chatPanel, "CHAT");
        pages.add(u08Preview != null ? new FriendListPanel(currentUser, u08Preview) : friendPreview == null ? new FriendListPanel(currentUser) : new FriendListPanel(currentUser, friendPreview), "FRIENDS");
        pages.add(requestPreview == null ? new FriendRequestPanel(currentUser) : new FriendRequestPanel(currentUser, requestPreview), "REQUESTS");
        pages.add(searchPreview == null ? new UserSearchPanel(currentUser) : new UserSearchPanel(currentUser, searchPreview), "SEARCH");
        pages.add(profilePanel, "PROFILE");
        pages.add(new vn.chat.user.gui.group.SecuritySettingsPanel(),"SETTINGS");
        workspace.add(pages, BorderLayout.CENTER);
        shell.add(workspace, BorderLayout.CENTER);
        installChatUnreadBadges(shell);
        chatPanel.addPropertyChangeListener("unreadConversationCount",
                event -> updateChatUnreadBadges((Integer) event.getNewValue()));
        updateChatUnreadBadges(chatPanel.getUnreadConversationCount());
        vn.chat.user.bus.FriendBUS requestBus = new vn.chat.user.bus.FriendBUS();
        requestCounter = new IncomingRequestCounter(
                () -> requestBus.loadRequests(currentUser.getId()).received().size(),
                count -> updateBadges(incomingRequestBadges, count, "lời mời kết bạn đang chờ"));
        requestCountTimer = new Timer(15000, event -> requestCounter.refresh());
        if (vn.chat.user.net.ClientRuntime.enabled()) requestPacketSubscription =
                vn.chat.user.net.ClientRuntime.listenPackets(event -> {
                    if (java.util.Set.of("FRIEND_REQUEST_RECEIVED", "FRIEND_UPDATED").contains(event.name()))
                        requestCounter.refresh();
                });
        selectPage(searchPreview != null ? "SEARCH" : requestPreview != null ? "REQUESTS" : friendPreview != null || u08Preview != null ? "FRIENDS" : "CHAT");
        ChatMeWindowChrome.fitToWorkArea(this);
        if(vn.chat.user.net.ClientRuntime.enabled())runtimeSubscription=vn.chat.user.net.ClientRuntime.listen(event->{
            if(isDisplayable()&&(event.equals("CONNECTION_LOST")||event.equals("ACCOUNT_LOCKED"))){
                JOptionPane.showMessageDialog(this,"Kết nối hoặc phiên đăng nhập đã kết thúc. Vui lòng đăng nhập lại.","Kết nối",JOptionPane.INFORMATION_MESSAGE);
                Navigator.navigateToLogin(this);
            }
        });
        addWindowListener(new java.awt.event.WindowAdapter(){
            @Override public void windowClosing(java.awt.event.WindowEvent event){vn.chat.user.net.ClientRuntime.logout();}
            @Override public void windowOpened(java.awt.event.WindowEvent event){requestCountTimer.start();}
            @Override public void windowClosed(java.awt.event.WindowEvent event){
                requestCountTimer.stop(); requestCounter.close();
                if(requestPacketSubscription!=null)try{requestPacketSubscription.close();}catch(Exception ignored){}
                if(runtimeSubscription!=null)try{runtimeSubscription.close();}catch(Exception ignored){}
            }
        });
        if(vn.chat.user.net.ClientRuntime.e2eeGuiEnabled())SwingUtilities.invokeLater(()->{if(isDisplayable())vn.chat.user.net.ClientRuntime.announceGroupKeyStatus();});
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(272, 0));
        sidebar.setBackground(PEACH);
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(BorderFactory.createEmptyBorder(36, 20, 0, 20));
        JPanel brand = new RoundedSurface(Color.WHITE, 30);
        brand.setLayout(new BorderLayout(8, 0));
        brand.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 8));
        JLabel brandName = new JLabel("ChatMe", FriendUi.icon(FriendUi.Kind.CHAT, 22, ACCENT), SwingConstants.LEFT);
        brandName.setFont(AppFont.bold(22));
        brandName.setForeground(INK);
        brandName.setIconTextGap(10);
        brand.add(brandName, BorderLayout.CENTER);
        brand.add(new JLabel(FriendUi.chibi()), BorderLayout.EAST);
        brand.setPreferredSize(new Dimension(232, 70));
        brand.setMinimumSize(new Dimension(232, 70));
        brand.setMaximumSize(new Dimension(232, 70));
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(brand);
        top.add(Box.createVerticalStrut(22));
        JLabel caption = new JLabel("KHÔNG GIAN CỦA BẠN");
        caption.setFont(AppFont.bold(10));
        caption.setForeground(ACCENT);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        caption.setPreferredSize(new Dimension(232, 18));
        caption.setMaximumSize(new Dimension(232, 18));
        top.add(caption);
        top.add(Box.createVerticalStrut(12));
        addNavigation(top, "CHAT", FriendUi.Kind.CHAT, "Trò chuyện");
        addNavigation(top, "FRIENDS", FriendUi.Kind.USERS, "Bạn bè");
        addNavigation(top, "REQUESTS", FriendUi.Kind.MAIL, "Lời mời kết bạn");
        addNavigation(top, "SEARCH", FriendUi.Kind.ADD, "Tìm bạn mới");
        sidebar.add(top, BorderLayout.NORTH);
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 20, 36, 20));
        JButton profile = new JButton() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(0xFADDC7));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 24, 24);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        profile.setPreferredSize(new Dimension(232, 64));
        profile.setLayout(new BorderLayout(12, 0));
        profile.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        String fullName = currentUser == null || currentUser.getFullName() == null
                || currentUser.getFullName().isBlank() ? "Tài khoản" : currentUser.getFullName();
        String[] words = fullName.trim().split("\\s+");
        String initials = words[words.length - 1].substring(0, 1)
                + (words.length > 1 ? words[0].substring(0, 1) : "");
        JPanel avatar = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Color.WHITE);
                g.fillOval(0, 0, getWidth(), getHeight());
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        avatar.setOpaque(false);
        avatar.setPreferredSize(new Dimension(36, 36));
        JLabel initialsLabel = new JLabel(initials.toUpperCase(java.util.Locale.ROOT));
        initialsLabel.setFont(AppFont.bold(11));
        initialsLabel.setForeground(ACCENT);
        avatar.add(initialsLabel);
        JPanel portrait = new JPanel(new GridBagLayout()) {
            @Override protected void paintChildren(Graphics graphics) {
                super.paintChildren(graphics);
                if (currentUser != null && currentUser.isOnline()) {
                    graphics.setColor(new Color(0x24704D));
                    graphics.fillOval(27, (getHeight() + 36) / 2 - 9, 9, 9);
                }
            }
        };
        portrait.setOpaque(false);
        portrait.setPreferredSize(new Dimension(36, 36));
        portrait.add(avatar);
        profile.add(portrait, BorderLayout.WEST);
        JPanel accountText = new JPanel();
        accountText.setOpaque(false);
        accountText.setLayout(new BoxLayout(accountText, BoxLayout.Y_AXIS));
        JLabel accountName = new JLabel(fullName);
        accountName.setFont(AppFont.bold(12));
        accountName.setForeground(INK);
        accountName.setAlignmentX(Component.LEFT_ALIGNMENT);
        accountName.setPreferredSize(new Dimension(1, 22));
        accountName.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        JLabel username = new JLabel(currentUser == null ? "" : "@" + currentUser.getUsername());
        username.setFont(AppFont.regular(11));
        username.setForeground(new Color(0x826F65));
        username.setAlignmentX(Component.LEFT_ALIGNMENT);
        username.setPreferredSize(new Dimension(1, 18));
        username.setMaximumSize(new Dimension(Integer.MAX_VALUE, 18));
        accountText.add(accountName);
        accountText.add(username);
        profile.add(accountText, BorderLayout.CENTER);
        profile.add(new JLabel(FriendUi.icon(FriendUi.Kind.DOWN, 16, ACCENT)), BorderLayout.EAST);
        profile.setName("openPROFILE");
        profile.setContentAreaFilled(false); profile.setBorderPainted(false);
        profile.setFocusPainted(false);
        profile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        profile.setToolTipText("Hồ sơ cá nhân");
        profile.getAccessibleContext().setAccessibleName("Hồ sơ cá nhân");
        profile.addActionListener(event -> selectPage("PROFILE"));
        footer.add(profile, BorderLayout.CENTER);

        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addNavigation(JPanel container, String page, FriendUi.Kind icon, String title) {
        NavButton button = new NavButton(icon, title);
        button.setName("open" + page);
        button.addActionListener(event -> selectPage(page));
        buttons.put(page, button);
        container.add(button);
        container.add(Box.createVerticalStrut(12));
    }

    private void installChatUnreadBadges(Container parent) {
        for (Component component : parent.getComponents()) {
            if (component instanceof JButton button && button.getName() != null && java.util.Set.of(
                    "openCHAT", "friendNavCHAT", "requestNavCHAT", "searchNavCHAT",
                    "openREQUESTS", "friendNavREQUESTS", "requestNavREQUESTS", "searchNavREQUESTS").contains(button.getName())) {
                boolean requestBadge = button.getName().endsWith("REQUESTS");
                if (requestBadge && button.getParent().getLayout() instanceof BorderLayout layout) {
                    Component previous = layout.getLayoutComponent(BorderLayout.EAST);
                    if (previous != null) button.getParent().remove(previous);
                }
                JLabel badge = new JLabel("", SwingConstants.CENTER) {
                    @Override protected void paintComponent(Graphics graphics) {
                        Graphics2D g = (Graphics2D) graphics.create();
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g.setColor(Color.WHITE);
                        int height = 22;
                        g.fillRoundRect(0, (getHeight() - height) / 2, getWidth(), height, height, height);
                        g.dispose();
                        super.paintComponent(graphics);
                    }
                };
                badge.setName((requestBadge ? "incomingRequests_" : "unreadConversations_") + button.getName());
                badge.setFont(AppFont.bold(11));
                badge.setForeground(ACCENT);
                badge.setVisible(false);
                button.setLayout(new BorderLayout());
                button.add(badge, BorderLayout.EAST);
                (requestBadge ? incomingRequestBadges : chatUnreadBadges).add(badge);
            } else if (component instanceof Container container) {
                installChatUnreadBadges(container);
            }
        }
    }

    private void updateChatUnreadBadges(int count) {
        updateBadges(chatUnreadBadges, count, "hội thoại chưa đọc");
    }

    private void updateBadges(java.util.List<JLabel> badges, int count, String caption) {
        for (JLabel badge : badges) {
            badge.setText(Integer.toString(count));
            badge.setPreferredSize(new Dimension(Math.max(22,
                    badge.getFontMetrics(badge.getFont()).stringWidth(badge.getText()) + 12), 22));
            String description = count + " " + caption;
            if (badge.getParent() instanceof JButton button)
                button.setToolTipText(count > 0 ? button.getText() + " · " + description : button.getText());
            badge.getAccessibleContext().setAccessibleName(description);
            badge.setVisible(count > 0);
        }
        revalidate();
        repaint();
    }

    private void selectPage(String page) {
        requestCounter.refresh();
        currentScreen = Screen.valueOf(page);
        boolean fullPage = currentScreen == Screen.PROFILE || currentScreen == Screen.FRIENDS || currentScreen == Screen.REQUESTS || currentScreen == Screen.SEARCH;
        sidebar.setVisible(!fullPage);
        Rectangle available = ChatMeWindowChrome.workArea(this);
        setMinimumSize(new Dimension(Math.min(960, available.width - 24), Math.min(640, available.height - 24)));
        navigation.show(pages, page);
        buttons.forEach((key, button) -> {
            button.active = key.equals(page);
            button.setForeground(button.active ? ACCENT : INK);
            button.setFont(button.active ? AppFont.bold(12) : AppFont.regular(12));
            button.repaint();
        });
        revalidate(); repaint();
    }

    public void showScreen(Screen screen) {
        selectPage(java.util.Objects.requireNonNull(screen).name());
    }

    public Screen getCurrentScreen() { return currentScreen; }

    public void openFriendChat(long targetId) { chatPanel.openDirectChat(targetId); showScreen(Screen.CHAT); }
    public void openFriendGroup() { showScreen(Screen.CHAT); chatPanel.openGroupCreation(); }
    public void confirmLogout() { showScreen(Screen.PROFILE); profilePanel.requestLogout(); }

    private static final class NavButton extends JButton {
        private boolean active;
        NavButton(FriendUi.Kind icon, String title) {
            super(title, FriendUi.icon(icon, 18, ACCENT));
            Dimension size = new Dimension(232, 46);
            setPreferredSize(size); setMinimumSize(size); setMaximumSize(size);
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setHorizontalAlignment(SwingConstants.LEFT);
            setIconTextGap(12);
            setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 10));
            setFont(AppFont.regular(12));
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(title);
            getAccessibleContext().setAccessibleName(title);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(active ? Color.WHITE : NAV);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class RoundedSurface extends JPanel {
        private final Color color;
        private final int arc;
        RoundedSurface(Color color, int arc) { this.color = color; this.arc = arc; setOpaque(false); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
