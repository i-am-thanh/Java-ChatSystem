package vn.chat.admin.navigation;

import vn.chat.admin.gui.groupmanagement.GroupListPanel;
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
    public static final Color SIDEBAR_CARD_BG = new Color(0xF4CAA9);
    public static final Color SIDEBAR_DIVIDER = new Color(0xE1A780);
    public static final Color LOGOUT_BORDER = new Color(0xEAC9B2);
    public static final Color TEXT_DARK = AdminUi.TEXT;
    public static final Color TEXT_MUTED = new Color(0x7E6C62);
    public static final Color ACCENT_BROWN = AdminUi.ACCENT;
    public static final Color CARD_HOVER = new Color(255, 255, 255, 70);

    private static final int SIDEBAR_WIDTH = 223;
    private static final String LOGO_RESOURCE = "/vn/chat/admin/chatme-admin-logo.png";

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pnlCards = new JPanel(cardLayout);
    private final List<SidebarMenuItem> menuItems = new ArrayList<>();
    private String currentCardName = "SPAM"; // Mặc định mở màn hình Báo cáo spam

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

        // 1. Sidebar bên trái
        add(buildSidebar(), BorderLayout.WEST);

        // 2. Nội dung bên phải (CardLayout chứa 9 màn hình)
        pnlCards.setBackground(AdminUi.BG);
        pnlCards.add(new UserManagementPanel(), "USER");
        pnlCards.add(new LoginHistoryPanel(), "LOGIN");
        pnlCards.add(new GroupListPanel(), "GROUP");
        pnlCards.add(new SpamReportPanel(), "SPAM");
        pnlCards.add(new NewRegistrationPanel(), "REG");
        pnlCards.add(new RegistrationChartPanel(), "REG_CHART");
        pnlCards.add(new FriendStatsPanel(), "FRIEND_STATS");
        pnlCards.add(new ActivityStatsPanel(), "ACT_STATS");
        pnlCards.add(new ActivityChartPanel(), "ACT_CHART");
        add(pnlCards, BorderLayout.CENTER);

        // Vùng nội dung đúng bằng khung Figma (1024 x 720, trừ thanh tiêu đề 44px)
        ((JComponent) getContentPane()).setPreferredSize(new Dimension(1024, 676));
        pack();
        setMinimumSize(new Dimension(960, 620));
        setLocationRelativeTo(null);

        selectMenu(currentCardName);
    }

    // ===================== Sidebar =====================

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 0));
        sidebar.setBackground(SIDEBAR_BG);
        sidebar.setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));

        sidebar.add(new BrandHeader(), BorderLayout.NORTH);

        // 9 mục menu: cao 40px, cách nhau 4px, lề trái/phải 12px
        JPanel pnlNav = new JPanel();
        pnlNav.setLayout(new BoxLayout(pnlNav, BoxLayout.Y_AXIS));
        pnlNav.setOpaque(false);
        pnlNav.setBorder(new EmptyBorder(0, 12, 8, 12));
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
        container.add(Box.createVerticalStrut(4));
    }

    /** Thẻ quản trị viên (192 x 58) và nút Đăng xuất (194 x 42), cách đáy 15px. */
    private JPanel buildSidebarFooter() {
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(8, 15, 15, 15));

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
        footer.add(Box.createVerticalStrut(15));
        footer.add(btnLogout);
        return footer;
    }

    public void selectMenu(String cardName) {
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
        List<Image> icons = new ArrayList<>();
        for (int size : new int[]{16, 20, 24, 32, 48, 64}) {
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            float s = size / 16f;
            g2.scale(s, s);
            g2.setColor(TEXT_DARK);
            g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D bubble = new Path2D.Float();
            bubble.moveTo(3.5f, 2.5f);
            bubble.lineTo(12.5f, 2.5f);
            bubble.quadTo(14f, 2.5f, 14f, 4f);
            bubble.lineTo(14f, 10f);
            bubble.quadTo(14f, 11.5f, 12.5f, 11.5f);
            bubble.lineTo(6.5f, 11.5f);
            bubble.lineTo(3.5f, 14f);
            bubble.lineTo(3.5f, 11.5f);
            bubble.quadTo(2f, 11.5f, 2f, 10f);
            bubble.lineTo(2f, 4f);
            bubble.quadTo(2f, 2.5f, 3.5f, 2.5f);
            bubble.closePath();
            g2.draw(bubble);
            g2.dispose();
            icons.add(img);
        }
        return icons;
    }

    // ===================== Thành phần sidebar =====================

    /** Logo chibi (53 x 56 tại 20, 28), chữ "ChatMe" / "QUẢN TRỊ" và đường kẻ ngang tại y = 100. */
    private static final class BrandHeader extends JComponent {
        private final BufferedImage logo = loadLogo();

        BrandHeader() {
            setPreferredSize(new Dimension(SIDEBAR_WIDTH, 119));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            if (logo != null) {
                g2.drawImage(logo, 20, 28, 53, 56, null);
            }
            g2.setColor(TEXT_DARK);
            g2.setFont(AdminUi.bold(22));
            g2.drawString("ChatMe", 88, 54);
            g2.setColor(ACCENT_BROWN);
            g2.setFont(AdminUi.bold(10));
            g2.drawString("QUẢN TRỊ", 89, 74);
            g2.setColor(SIDEBAR_DIVIDER);
            g2.fillRect(16, 100, getWidth() - 32, 1);
            g2.dispose();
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
            this.cardName = cardName;
            this.activeIcon = new LineIcon(iconKind, ACCENT_BROWN, 16);
            this.normalIcon = new LineIcon(iconKind, ACCENT_BROWN, 16);
            setMaximumSize(new Dimension(Short.MAX_VALUE, 40));
            setPreferredSize(new Dimension(SIDEBAR_WIDTH - 24, 40));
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
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 20, 20));
            } else if (hovered) {
                g2.setColor(CARD_HOVER);
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 20, 20));
            }
            (active ? activeIcon : normalIcon).paintIcon(this, g2, 14, (h - 16) / 2);
            g2.setFont(active ? AdminUi.bold(12) : AdminUi.font(12));
            g2.setColor(active ? ACCENT_BROWN : TEXT_DARK);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(title, 41, (h - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /** Thẻ "Quản trị viên / @admin" với avatar tròn "QT". */
    private static final class AdminCard extends JComponent {
        AdminCard() {
            Dimension d = new Dimension(SIDEBAR_WIDTH - 31, 58);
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
            g2.setColor(AdminUi.AVATAR_BG);
            g2.fill(new Ellipse2D.Float(12, cy - 16, 32, 32));
            g2.setColor(ACCENT_BROWN);
            g2.setFont(AdminUi.bold(11));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString("QT", 28 - fm.stringWidth("QT") / 2, cy - fm.getHeight() / 2 + fm.getAscent());
            g2.setColor(TEXT_DARK);
            g2.setFont(AdminUi.bold(12));
            g2.drawString("Quản trị viên", 54, 25);
            g2.setColor(TEXT_MUTED);
            g2.setFont(AdminUi.font(11));
            g2.drawString("@admin", 54, 42);
            g2.dispose();
        }
    }

    /** Nút Đăng xuất: nền trắng viền nhạt, icon bên trái, chữ căn giữa. */
    private static final class LogoutButton extends JButton {
        private final LineIcon icon = new LineIcon(LineIcon.Kind.LOGOUT, ACCENT_BROWN, 16);
        private boolean over;

        LogoutButton() {
            super("Đăng xuất");
            Dimension d = new Dimension(SIDEBAR_WIDTH - 29, 42);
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
