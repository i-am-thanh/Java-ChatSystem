package vn.chat.user.navigation;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;
import vn.chat.user.gui.account.ChatMeWindowChrome;
import vn.chat.user.gui.account.ProfilePanel;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.friend.FriendListPanel;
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

/** Khung ChatMe theo U09: thanh tiêu đề 44px, sidebar 80px, giữ nguyên các panel hiện có. */
public class MainFrame extends JFrame {
    private static final Color PEACH = new Color(0xEDB48C);
    private static final Color NAV = new Color(0xF4CAA9);
    private static final Color ACCENT = new Color(0x93451F);
    private final User currentUser;
    private final CardLayout navigation = new CardLayout();
    private final JPanel pages = new JPanel(navigation);
    private final Map<String, NavButton> buttons = new LinkedHashMap<>();
    public enum Screen { CHAT, FRIENDS, REQUESTS, SEARCH, PROFILE }
    private JPanel sidebar;
    private Screen currentScreen;
    private final ChatPanel chatPanel;
    private final ProfilePanel profilePanel;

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
        setSize(1024, 720);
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
        workspace.add(pages, BorderLayout.CENTER);
        shell.add(workspace, BorderLayout.CENTER);
        selectPage(searchPreview != null ? "SEARCH" : requestPreview != null ? "REQUESTS" : friendPreview != null || u08Preview != null ? "FRIENDS" : "CHAT");
        ChatMeWindowChrome.fitToWorkArea(this);
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(80, 0));
        sidebar.setBackground(PEACH);
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(Box.createVerticalStrut(32));
        JLabel logo = new JLabel(UserDesignAssets.logo());
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);
        top.add(logo);
        top.add(Box.createVerticalStrut(40));
        addNavigation(top, "CHAT", "nav-chat", "Trò chuyện");
        addNavigation(top, "FRIENDS", "nav-friends", "Bạn bè");
        addNavigation(top, "REQUESTS", "nav-mail", "Lời mời kết bạn");
        addNavigation(top, "SEARCH", "nav-add", "Tìm người");
        sidebar.add(top, BorderLayout.NORTH);
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 0, 38, 0));
        JButton profile = new JButton() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Color.WHITE); g.fillOval(0, 0, 38, 38);
                String name = currentUser == null ? "?" : currentUser.getFullName();
                String[] words = name == null ? new String[]{"?"} : name.trim().split("\\s+");
                String text = words[words.length - 1].toUpperCase(java.util.Locale.ROOT);
                text = text.substring(0, Math.min(2, text.length()));
                g.setFont(AppFont.bold(12)); g.setColor(ACCENT);
                FontMetrics metrics = g.getFontMetrics();
                g.drawString(text, (38 - metrics.stringWidth(text)) / 2, 24);
                if (currentUser != null && currentUser.isOnline()) {
                    g.setColor(new Color(0x24704D)); g.fillOval(28, 28, 10, 10);
                    g.setColor(PEACH); g.drawOval(28, 28, 10, 10);
                }
                g.dispose();
            }
        };
        profile.setPreferredSize(new Dimension(38, 38));
        profile.setName("openPROFILE");
        profile.setContentAreaFilled(false); profile.setBorderPainted(false);
        profile.setToolTipText("Hồ sơ cá nhân");
        profile.getAccessibleContext().setAccessibleName("Hồ sơ cá nhân");
        profile.addActionListener(event -> selectPage("PROFILE"));
        footer.add(profile);
        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addNavigation(JPanel container, String page, String asset, String title) {
        NavButton button = new NavButton(asset, title);
        button.setName("open" + page);
        button.addActionListener(event -> selectPage(page));
        buttons.put(page, button);
        container.add(button);
        container.add(Box.createVerticalStrut(16));
    }

    private void selectPage(String page) {
        currentScreen = Screen.valueOf(page);
        boolean fullPage = currentScreen == Screen.PROFILE || currentScreen == Screen.FRIENDS || currentScreen == Screen.REQUESTS || currentScreen == Screen.SEARCH;
        sidebar.setVisible(!fullPage);
        Rectangle available = ChatMeWindowChrome.workArea(this);
        setMinimumSize(new Dimension(Math.min(fullPage ? 860 : 960, available.width - 24), Math.min(fullPage ? 480 : 640, available.height - 24)));
        navigation.show(pages, page);
        buttons.forEach((key, button) -> {
            button.active = key.equals(page);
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
        NavButton(String asset, String title) {
            super(UserDesignAssets.icon(asset));
            Dimension size = new Dimension(52, 48);
            setPreferredSize(size); setMinimumSize(size); setMaximumSize(size);
            setAlignmentX(Component.CENTER_ALIGNMENT);
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(title);
            getAccessibleContext().setAccessibleName(title);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(active ? Color.WHITE : NAV);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 24, 24);
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
