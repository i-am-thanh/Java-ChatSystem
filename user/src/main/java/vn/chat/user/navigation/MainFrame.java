package vn.chat.user.navigation;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;
import vn.chat.user.gui.account.ProfilePanel;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.friend.FriendListPanel;
import vn.chat.user.gui.friend.FriendRequestPanel;
import vn.chat.user.gui.friend.UserSearchPanel;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** Khung ChatMe theo U09: thanh tiêu đề 44px, sidebar 80px, giữ nguyên các panel hiện có. */
public class MainFrame extends JFrame {
    private static final Color PEACH = new Color(0xEDB48C);
    private static final Color NAV = new Color(0xF4CAA9);
    private static final Color INK = new Color(0x30251F);
    private static final Color ACCENT = new Color(0x93451F);
    private final User currentUser;
    private final CardLayout navigation = new CardLayout();
    private final JPanel pages = new JPanel(navigation);
    private final Map<String, NavButton> buttons = new LinkedHashMap<>();

    public MainFrame(User user) {
        super("ChatMe");
        currentUser = user;
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1024, 720);
        setMinimumSize(new Dimension(960, 640));
        setLocationRelativeTo(null);
        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(Color.WHITE);
        shell.setBorder(BorderFactory.createLineBorder(new Color(0xE7DED8)));
        setContentPane(shell);
        shell.add(buildTitleBar(), BorderLayout.NORTH);
        JPanel workspace = new JPanel(new BorderLayout());
        workspace.add(buildSidebar(), BorderLayout.WEST);
        pages.add(new ChatPanel(currentUser), "CHAT");
        pages.add(new FriendListPanel(currentUser), "FRIENDS");
        pages.add(new FriendRequestPanel(currentUser), "REQUESTS");
        pages.add(new UserSearchPanel(currentUser), "SEARCH");
        pages.add(new ProfilePanel(currentUser), "PROFILE");
        workspace.add(pages, BorderLayout.CENTER);
        shell.add(workspace, BorderLayout.CENTER);
        selectPage("CHAT");
        installResizeGrip();
    }

    private JPanel buildTitleBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Color.WHITE);
        bar.setPreferredSize(new Dimension(0, 43));
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xE7DED8)));
        JLabel brand = new JLabel("ChatMe", UserDesignAssets.icon("brand-chat"), SwingConstants.LEFT);
        brand.setFont(AppFont.bold(14));
        brand.setForeground(INK);
        brand.setIconTextGap(8);
        brand.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
        bar.add(brand, BorderLayout.CENTER);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        controls.setOpaque(false);
        JButton minimize = windowButton("minimize", "Thu nhỏ");
        minimize.addActionListener(event -> setExtendedState(getExtendedState() | JFrame.ICONIFIED));
        JButton maximize = windowButton("maximize", "Phóng to / khôi phục");
        maximize.addActionListener(event -> toggleMaximized());
        JButton close = windowButton("close", "Đóng");
        close.addActionListener(event -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        controls.add(minimize); controls.add(maximize); controls.add(close);
        bar.add(controls, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point anchor;
            @Override public void mousePressed(MouseEvent event) { anchor = event.getPoint(); }
            @Override public void mouseDragged(MouseEvent event) {
                if ((getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0 && anchor != null) {
                    Point location = event.getLocationOnScreen();
                    setLocation(location.x - anchor.x, location.y - anchor.y);
                }
            }
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) toggleMaximized();
            }
        };
        brand.addMouseListener(drag); brand.addMouseMotionListener(drag);
        return bar;
    }

    private JButton windowButton(String asset, String tooltip) {
        JButton button = new JButton(UserDesignAssets.icon(asset));
        button.setPreferredSize(new Dimension(44, 43));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        return button;
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(79, 0));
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
        button.addActionListener(event -> selectPage(page));
        buttons.put(page, button);
        container.add(button);
        container.add(Box.createVerticalStrut(16));
    }

    private void selectPage(String page) {
        navigation.show(pages, page);
        buttons.forEach((key, button) -> {
            button.active = key.equals(page);
            button.repaint();
        });
    }

    private void toggleMaximized() {
        boolean maximized = (getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0;
        if (!maximized) setMaximizedBounds(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds());
        setExtendedState(maximized ? JFrame.NORMAL : JFrame.MAXIMIZED_BOTH);
    }

    private void installResizeGrip() {
        JLabel grip = new JLabel();
        grip.setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
        MouseAdapter resize = new MouseAdapter() {
            private Point anchor;
            private Dimension size;
            @Override public void mousePressed(MouseEvent event) { anchor = event.getLocationOnScreen(); size = getSize(); }
            @Override public void mouseDragged(MouseEvent event) {
                if (anchor == null || (getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0) return;
                Point point = event.getLocationOnScreen();
                setSize(Math.max(getMinimumSize().width, size.width + point.x - anchor.x),
                        Math.max(getMinimumSize().height, size.height + point.y - anchor.y));
            }
        };
        grip.addMouseListener(resize); grip.addMouseMotionListener(resize);
        getLayeredPane().add(grip, JLayeredPane.DRAG_LAYER);
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) { grip.setBounds(getWidth() - 14, getHeight() - 14, 13, 13); }
        });
        grip.setBounds(getWidth() - 14, getHeight() - 14, 13, 13);
    }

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
