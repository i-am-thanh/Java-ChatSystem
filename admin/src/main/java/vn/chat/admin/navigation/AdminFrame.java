package vn.chat.admin.navigation;

import vn.chat.admin.gui.groupmanagement.GroupListPanel;
import vn.chat.admin.gui.AdminWindowChrome;
import vn.chat.admin.gui.loginhistory.LoginHistoryPanel;
import vn.chat.admin.gui.spam.SpamReportPanel;
import vn.chat.admin.gui.statistics.*;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.admin.gui.usermanagement.UserManagementPanel;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Khung chính của ứng dụng Quản trị, dựng theo Figma ChatMe Quản trị (khung 1024 x 720).
 * Sidebar: logo chibi + "ChatMe / QUẢN TRỊ", đường kẻ, 9 mục menu, thẻ quản trị viên và nút Đăng xuất.
 * Vùng nội dung bên phải là CardLayout chứa 9 màn hình A01 - A09.
 * Mọi khoảng cách trong sidebar đo trực tiếp từ bản Figma (sidebar rộng 223px).
 */
public class AdminFrame extends JFrame {

    // Màu sắc lấy từ bản thiết kế Figma
    public static final Color SIDEBAR_BG = new Color(0xEDB48C);
    public static final Color SIDEBAR_CARD_BG = new Color(0xFADDC7);
    public static final Color SIDEBAR_DIVIDER = new Color(0xE1A780);
    public static final Color LOGOUT_BORDER = new Color(0xEAC9B2);
    public static final Color TEXT_DARK = AdminUi.TEXT;
    public static final Color TEXT_MUTED = new Color(0x826F65);
    public static final Color ACCENT_BROWN = AdminUi.ACCENT;
    public static final Color CARD_HOVER = new Color(255, 255, 255, 70);

    private static final int SIDEBAR_WIDTH = 272;
    private static final String LOGO_RESOURCE = "/vn/chat/admin/chatme-login-chibi.png";

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pnlCards = new JPanel(cardLayout);
    private final List<SidebarMenuItem> menuItems = new ArrayList<>();
    private final Map<String, java.util.function.Supplier<JPanel>> panelFactories = new java.util.LinkedHashMap<>();
    private final java.util.Set<String> loadedCards = new java.util.HashSet<>();
    private String currentCardName = "USER"; // Mặc định mở màn hình Quản lý người dùng

    public AdminFrame() {
        super("ChatMe · Quản trị");
        initUI();
    }

    public String getCurrentCardName() {
        return currentCardName;
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setIconImages(windowIcons());
        getContentPane().setBackground(AdminUi.BG);
        setLayout(new BorderLayout());
        AdminWindowChrome.install(this);

        // 1. Sidebar bên trái
        add(buildSidebar(), BorderLayout.WEST);

        // 2. Nội dung bên phải (CardLayout chứa 9 màn hình)
        pnlCards.setBackground(AdminUi.BG);
        panelFactories.put("USER", UserManagementPanel::new);
        panelFactories.put("LOGIN", LoginHistoryPanel::new);
        panelFactories.put("GROUP", GroupListPanel::new);
        panelFactories.put("SPAM", SpamReportPanel::new);
        panelFactories.put("REG", NewRegistrationPanel::new);
        panelFactories.put("REG_CHART", RegistrationChartPanel::new);
        panelFactories.put("FRIEND_STATS", FriendStatsPanel::new);
        panelFactories.put("ACT_STATS", ActivityStatsPanel::new);
        panelFactories.put("ACT_CHART", ActivityChartPanel::new);
        add(pnlCards, BorderLayout.CENTER);

        // Cùng kích thước mặc định và giới hạn tối thiểu với User MainFrame.
        setSize(1280, 800);
        setMinimumSize(new Dimension(960, 640));
        AdminWindowChrome.fitToWorkArea(this);

        selectMenu(currentCardName);
    }

    // ===================== Sidebar =====================

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 0));
        sidebar.setBackground(SIDEBAR_BG);
        sidebar.setName("adminModuleNavigation");
        sidebar.setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));

        sidebar.add(new BrandHeader(), BorderLayout.NORTH);

        // 9 mục menu: cao 40px, cách nhau 4px, lề trái/phải 12px
        JPanel pnlNav = new JPanel();
        pnlNav.setLayout(new BoxLayout(pnlNav, BoxLayout.Y_AXIS));
        pnlNav.setOpaque(false);
        pnlNav.setBorder(new EmptyBorder(0, 20, 8, 20));
        addMenuItem(pnlNav, "Quản lý người dùng", LineIcon.Kind.USERS, "USER");
        addMenuItem(pnlNav, "Nhật ký đăng nhập", LineIcon.Kind.CALENDAR, "LOGIN");
        addMenuItem(pnlNav, "Quản lý nhóm", LineIcon.Kind.USERS, "GROUP");
        addMenuItem(pnlNav, "Báo cáo spam", LineIcon.Kind.WARNING, "SPAM");
        addMenuItem(pnlNav, "Đăng ký mới", LineIcon.Kind.USER_PLUS, "REG");
        addMenuItem(pnlNav, "Biểu đồ đăng ký", LineIcon.Kind.CHART, "REG_CHART");
        addMenuItem(pnlNav, "Thống kê bạn bè", LineIcon.Kind.USERS, "FRIEND_STATS");
        addMenuItem(pnlNav, "Thống kê hoạt động", LineIcon.Kind.CHART, "ACT_STATS");
        addMenuItem(pnlNav, "Biểu đồ hoạt động", LineIcon.Kind.CHART, "ACT_CHART");

        JScrollPane navScroll = new JScrollPane(pnlNav);
        navScroll.setOpaque(false);
        navScroll.getViewport().setOpaque(false);
        navScroll.setBorder(null);
        navScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        navScroll.getVerticalScrollBar().setUnitIncrement(16);
        sidebar.add(navScroll, BorderLayout.CENTER);

        sidebar.add(buildSidebarFooter(), BorderLayout.SOUTH);
        return sidebar;
    }

    private void addMenuItem(JPanel container, String title, LineIcon.Kind iconKind, String cardName) {
        SidebarMenuItem item = new SidebarMenuItem(title, iconKind, cardName);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        menuItems.add(item);
        container.add(item);
        container.add(Box.createVerticalStrut(12));
    }

    /** Thẻ quản trị viên (192 x 58) và nút Đăng xuất (194 x 42), cách đáy 15px. */
    private JPanel buildSidebarFooter() {
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(8, 20, 36, 20));

        AdminCard card = new AdminCard();
        card.setAlignmentX(Component.CENTER_ALIGNMENT);
        LogoutButton btnLogout = new LogoutButton();
        btnLogout.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnLogout.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                    this, "Bạn có muốn đăng xuất khỏi Bảng Quản trị?",
                    "Xác nhận đăng xuất", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE
            );
            if (confirm == JOptionPane.YES_OPTION) {
                dispose();
            }
        });

        footer.add(card);
        footer.add(Box.createVerticalStrut(12));
        footer.add(btnLogout);
        return footer;
    }

    public void selectMenu(String cardName) {
        if (!loadedCards.contains(cardName) && panelFactories.containsKey(cardName)) {
            pnlCards.add(panelFactories.get(cardName).get(), cardName);
            loadedCards.add(cardName);
        }
        this.currentCardName = cardName;
        cardLayout.show(pnlCards, cardName);
        for (SidebarMenuItem item : menuItems) {
            item.setActive(item.getCardName().equals(cardName));
        }
        repaint();
    }

    // ===================== Tiện ích vẽ =====================

    /** Bật khử răng cưa cho hình và chữ giống cách Swing vẽ chữ trên hệ điều hành. */
    private static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        Object hints = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
        if (hints instanceof Map<?, ?> map) {
            g2.addRenderingHints(map);
        } else {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        }
        return g2;
    }

    private static BufferedImage loadLogo() {
        try (InputStream in = AdminFrame.class.getResourceAsStream(LOGO_RESOURCE)) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception ex) {
            return null;
        }
    }

    /** Icon cửa sổ dùng chung cho màn đăng nhập Admin. */
    public static List<Image> windowIconImages() {
        return windowIcons();
    }

    /** Icon cửa sổ hình bong bóng chat như thanh tiêu đề trong Figma. */
    private static List<Image> windowIcons() {
        return vn.chat.common.ui.ChatMeWindowIcon.images();
    }

    // ===================== Thành phần sidebar =====================

    /** Logo chibi (53 x 56 tại 20, 28), chữ "ChatMe" / "QUẢN TRỊ" và đường kẻ ngang tại y = 100. */
    private static final class BrandHeader extends JComponent {
        private final BufferedImage logo = loadLogo();
        BrandHeader() {
            setName("adminBrandHeader");
            setPreferredSize(new Dimension(SIDEBAR_WIDTH, 158));
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = smooth(graphics);
            g.setColor(Color.WHITE);
            g.fillRoundRect(20, 36, 232, 70, 30, 30);
            AdminWindowChrome.chatIcon(22, ACCENT_BROWN).paintIcon(this, g, 34, 60);
            g.setColor(TEXT_DARK);
            g.setFont(AdminUi.bold(22));
            FontMetrics font = g.getFontMetrics();
            g.drawString("ChatMe", 66, 71 - font.getHeight() / 2 + font.getAscent());
            if (logo != null) {
                double scale = Math.min(60.0 / logo.getWidth(), 56.0 / logo.getHeight());
                int w = (int) Math.round(logo.getWidth() * scale);
                int h = (int) Math.round(logo.getHeight() * scale);
                g.drawImage(logo, 184 + (60 - w) / 2, 43 + (56 - h) / 2, w, h, null);
            }
            g.setColor(ACCENT_BROWN);
            g.setFont(AdminUi.bold(10));
            g.drawString("KHÔNG GIAN QUẢN TRỊ", 20, 141);
            g.dispose();
        }
    }
    /** Mục menu: nền trắng bo góc khi đang chọn, chữ và icon màu nâu. */
    private class SidebarMenuItem extends JComponent {
        private final String title;
        private final LineIcon activeIcon;
        private final LineIcon normalIcon;
        private final String cardName;
        private boolean active;
        private boolean hovered;

        SidebarMenuItem(String title, LineIcon.Kind iconKind, String cardName) {
            this.title = title;
            setName("adminNav" + cardName);
            this.cardName = cardName;
            this.activeIcon = new LineIcon(iconKind, ACCENT_BROWN, 18);
            this.normalIcon = new LineIcon(iconKind, ACCENT_BROWN, 18);
            setMaximumSize(new Dimension(SIDEBAR_WIDTH - 40, 46));
            setPreferredSize(new Dimension(SIDEBAR_WIDTH - 40, 46));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(title);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    selectMenu(cardName);
                }
            });
        }

        String getCardName() {
            return cardName;
        }

        void setActive(boolean active) {
            this.active = active;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight();
            if (active) {
                g2.setColor(Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 16, 16));
            } else {
                g2.setColor(hovered ? new Color(0xFADDC7) : new Color(0xF5CDAA));
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 16, 16));
            }
            (active ? activeIcon : normalIcon).paintIcon(this, g2, 16, (h - 18) / 2);
            g2.setFont(active ? AdminUi.bold(12) : AdminUi.font(12));
            g2.setColor(active ? ACCENT_BROWN : TEXT_DARK);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(title, 46, (h - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /** Thẻ "Quản trị viên / @admin" với avatar tròn "QT". */
    private static final class AdminCard extends JComponent {
        AdminCard() {
            Dimension d = new Dimension(SIDEBAR_WIDTH - 40, 64);
            setPreferredSize(d);
            setMaximumSize(d);
            setMinimumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setColor(SIDEBAR_CARD_BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 20, 20));
            int cy = getHeight() / 2;
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Float(12, cy - 18, 36, 36));
            g2.setColor(ACCENT_BROWN);
            g2.setFont(AdminUi.bold(11));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString("QT", 30 - fm.stringWidth("QT") / 2, cy - fm.getHeight() / 2 + fm.getAscent());
            g2.setColor(TEXT_DARK);
            g2.setFont(AdminUi.bold(12));
            g2.drawString("Quản trị viên", 60, 26);
            g2.setColor(TEXT_MUTED);
            g2.setFont(AdminUi.font(11));
            g2.drawString("@admin", 60, 44);
            g2.dispose();
        }
    }

    /** Nút Đăng xuất: nền trắng viền nhạt, icon bên trái, chữ căn giữa. */
    private static final class LogoutButton extends JButton {
        private final LineIcon icon = new LineIcon(LineIcon.Kind.LOGOUT, ACCENT_BROWN, 18);
        private boolean over;

        LogoutButton() {
            super("Đăng xuất");
            Dimension d = new Dimension(SIDEBAR_WIDTH - 40, 46);
            setPreferredSize(d);
            setMaximumSize(d);
            setMinimumSize(d);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setColor(over ? AdminUi.HEADER_BG : Color.WHITE);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1f, getHeight() - 1f, 20, 20));
            g2.setColor(LOGOUT_BORDER);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2f, getHeight() - 2f, 20, 20));
            icon.paintIcon(this, g2, 15, (getHeight() - 16) / 2);
            g2.setColor(TEXT_DARK);
            g2.setFont(AdminUi.bold(12));
            FontMetrics fm = g2.getFontMetrics();
            String text = getText();
            // Như Figma: chữ lệch phải 7px so với tâm nút để cách icon rộng hơn
            g2.drawString(text, (getWidth() - fm.stringWidth(text)) / 2 + 7,
                    (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }
}
