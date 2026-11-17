package vn.chat.admin.navigation;

import vn.chat.admin.gui.groupmanagement.GroupListPanel;
import vn.chat.admin.gui.loginhistory.LoginHistoryPanel;
import vn.chat.admin.gui.spam.SpamReportPanel;
import vn.chat.admin.gui.statistics.*;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.admin.gui.usermanagement.UserManagementPanel;
import vn.chat.common.ui.AppFont;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Dashboard Quản Trị Viên (AdminFrame) chuẩn hóa 100% theo bản thiết kế Figma ChatMe Quản trị.
 * Sidebar màu cam đào ấm, có logo ChatMe, card quản trị viên, nút đăng xuất, và chuyển đổi mượt mà 9 màn hình.
 */
public class AdminFrame extends JFrame {

    // Màu sắc trích xuất trực tiếp từ bản thiết kế Figma
    public static final Color SIDEBAR_BG = new Color(0xEDB48C);       // Màu cam đào ấm đặc trưng Figma
    public static final Color SIDEBAR_CARD_BG = new Color(0xF3CBB0);  // Nền card admin góc dưới
    public static final Color TEXT_DARK = new Color(0x30251F);        // Màu chữ đậm
    public static final Color TEXT_MUTED = new Color(0x6D4327);       // Màu chữ phụ sidebar
    public static final Color ACCENT_BROWN = new Color(0x93451F);     // Màu điểm nhấn
    public static final Color CARD_HOVER = new Color(255, 255, 255, 70);

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pnlCards = new JPanel(cardLayout);
    private final List<SidebarMenuItem> menuItems = new ArrayList<>();
    private String currentCardName = "SPAM"; // Mặc định mở ngay màn hình Báo cáo spam như hình Figma

    public AdminFrame() {
        super("ChatMe · Quản trị");
        initUI();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1220, 800);
        setMinimumSize(new Dimension(1080, 700));
        setLocationRelativeTo(null);
        getContentPane().setBackground(AdminUi.BG);
        setLayout(new BorderLayout());

        // 1. Sidebar bên trái (màu cam đào chuẩn Figma)
        JPanel sidebar = buildSidebar();
        add(sidebar, BorderLayout.WEST);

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

        // Mở sẵn màn hình Báo cáo spam để khớp với ảnh Figma
        selectMenu("SPAM");
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(SIDEBAR_BG);
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        sidebar.setPreferredSize(new Dimension(245, 0));
        sidebar.setBorder(new EmptyBorder(20, 16, 20, 16));
        sidebar.setOpaque(false);

        // --- Phần trên: Logo ChatMe QUẢN TRỊ ---
        JPanel pnlBrand = buildBrandHeader();
        sidebar.add(pnlBrand, BorderLayout.NORTH);

        // --- Phần giữa: 9 mục Menu điều hướng ---
        JPanel pnlNav = new JPanel();
        pnlNav.setLayout(new BoxLayout(pnlNav, BoxLayout.Y_AXIS));
        pnlNav.setOpaque(false);
        pnlNav.setBorder(new EmptyBorder(16, 0, 16, 0));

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
        sidebar.add(navScroll, BorderLayout.CENTER);

        // --- Phần dưới: Thẻ Quản trị viên & Nút Đăng xuất ---
        JPanel pnlFooter = buildSidebarFooter();
        sidebar.add(pnlFooter, BorderLayout.SOUTH);

        return sidebar;
    }

    private JPanel buildBrandHeader() {
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        header.setOpaque(false);

        // Logo tròn chibi hình vẽ
        JLabel lblLogoIcon = new JLabel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                // Vòng tròn avatar nền trắng
                g2.setColor(Color.WHITE);
                g2.fill(new Ellipse2D.Float(0, 0, 44, 44));

                // Vẽ chibi icon cách điệu dễ thương
                g2.setColor(new Color(0x30251F));
                g2.fill(new Ellipse2D.Float(10, 12, 10, 10)); // Mắt/tóc trái
                g2.fill(new Ellipse2D.Float(24, 12, 10, 10)); // Mắt/tóc phải
                g2.setColor(new Color(0xEDB48C));
                g2.fill(new Ellipse2D.Float(12, 18, 20, 18)); // Mặt
                g2.setColor(new Color(0x30251F));
                g2.fillOval(17, 23, 3, 3); // Mắt trái
                g2.fillOval(25, 23, 3, 3); // Mắt phải
                g2.setColor(new Color(0xDC2626));
                g2.fillOval(20, 27, 4, 3); // Miệng cười
                g2.dispose();
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(44, 44);
            }
        };

        // Text thương hiệu
        JPanel pnlText = new JPanel();
        pnlText.setLayout(new BoxLayout(pnlText, BoxLayout.Y_AXIS));
        pnlText.setOpaque(false);

        JLabel lblBrand = new JLabel("ChatMe");
        lblBrand.setFont(new Font("Segoe UI", Font.BOLD, 20));
        lblBrand.setForeground(TEXT_DARK);

        JLabel lblSub = new JLabel("QUẢN TRỊ");
        lblSub.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lblSub.setForeground(new Color(0x76665D));

        pnlText.add(lblBrand);
        pnlText.add(Box.createVerticalStrut(2));
        pnlText.add(lblSub);

        header.add(lblLogoIcon);
        header.add(pnlText);
        return header;
    }

    private void addMenuItem(JPanel container, String title, LineIcon.Kind iconKind, String cardName) {
        SidebarMenuItem item = new SidebarMenuItem(title, iconKind, cardName);
        menuItems.add(item);
        container.add(item);
        container.add(Box.createVerticalStrut(4));
    }

    private JPanel buildSidebarFooter() {
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setOpaque(false);

        // 1. Card thông tin Quản trị viên
        JPanel pnlAdminCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(SIDEBAR_CARD_BG);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        pnlAdminCard.setOpaque(false);
        pnlAdminCard.setMaximumSize(new Dimension(Short.MAX_VALUE, 54));

        // Avatar tròn QT
        JLabel lblAvatar = new JLabel("QT", SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0xFDE6D8));
                g2.fill(new Ellipse2D.Float(0, 0, 34, 34));
                g2.dispose();
                super.paintComponent(g);
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(34, 34);
            }
        };
        lblAvatar.setFont(AppFont.smallBold());
        lblAvatar.setForeground(TEXT_DARK);

        JPanel pnlAdminText = new JPanel();
        pnlAdminText.setLayout(new BoxLayout(pnlAdminText, BoxLayout.Y_AXIS));
        pnlAdminText.setOpaque(false);

        JLabel lblRole = new JLabel("Quản trị viên");
        lblRole.setFont(AppFont.bodyBold());
        lblRole.setForeground(TEXT_DARK);

        JLabel lblHandle = new JLabel("@admin");
        lblHandle.setFont(AppFont.small());
        lblHandle.setForeground(new Color(0x76665D));

        pnlAdminText.add(lblRole);
        pnlAdminText.add(lblHandle);

        pnlAdminCard.add(lblAvatar);
        pnlAdminCard.add(pnlAdminText);

        // 2. Nút Đăng xuất dạng pill màu trắng
        JButton btnLogout = new JButton("Đăng xuất") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                // Vẽ icon mũi tên đăng xuất [->
                g2.setColor(new Color(0x76665D));
                g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int cx = 24, cy = getHeight() / 2;
                g2.drawRect(cx - 7, cy - 6, 7, 12);
                g2.drawLine(cx - 3, cy, cx + 5, cy);
                g2.drawLine(cx + 2, cy - 3, cx + 5, cy);
                g2.drawLine(cx + 2, cy + 3, cx + 5, cy);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btnLogout.setFont(AppFont.bodyBold());
        btnLogout.setForeground(TEXT_DARK);
        btnLogout.setOpaque(false);
        btnLogout.setContentAreaFilled(false);
        btnLogout.setBorderPainted(false);
        btnLogout.setFocusPainted(false);
        btnLogout.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnLogout.setMaximumSize(new Dimension(Short.MAX_VALUE, 40));
        btnLogout.setPreferredSize(new Dimension(200, 40));
        btnLogout.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                    this, "Bạn có muốn đăng xuất khỏi Bảng Quản trị?",
                    "Xác nhận đăng xuất", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE
            );
            if (confirm == JOptionPane.YES_OPTION) {
                dispose();
            }
        });

        footer.add(pnlAdminCard);
        footer.add(Box.createVerticalStrut(10));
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

    // Component mục menu sidebar có bo góc tròn và thẻ trắng nổi bật khi chọn
    private class SidebarMenuItem extends JPanel {
        private final String title;
        private final LineIcon.Kind iconKind;
        private final String cardName;
        private boolean active;
        private boolean hovered;

        public SidebarMenuItem(String title, LineIcon.Kind iconKind, String cardName) {
            this.title = title;
            this.iconKind = iconKind;
            this.cardName = cardName;
            setLayout(new BorderLayout());
            setOpaque(false);
            setMaximumSize(new Dimension(Short.MAX_VALUE, 40));
            setPreferredSize(new Dimension(210, 40));
            setCursor(new Cursor(Cursor.HAND_CURSOR));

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

        public String getCardName() {
            return cardName;
        }

        public void setActive(boolean active) {
            this.active = active;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            if (active) {
                // Thẻ trắng bo góc tròn nổi bật chuẩn Figma khi đang active
                g2.setColor(Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 12, 12));
            } else if (hovered) {
                // Hiệu ứng hover nhẹ nhàng
                g2.setColor(CARD_HOVER);
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 12, 12));
            }

            // Vẽ icon
            Color iconColor = active ? ACCENT_BROWN : TEXT_MUTED;
            LineIcon icon = new LineIcon(iconKind, iconColor, 16);
            icon.paintIcon(this, g2, 14, (h - 16) / 2);

            // Vẽ Text tiêu đề
            g2.setFont(active ? AppFont.bodyBold() : AppFont.body());
            g2.setColor(active ? TEXT_DARK : TEXT_DARK);
            FontMetrics fm = g2.getFontMetrics();
            int ty = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(title, 38, ty);

            g2.dispose();
        }
    }
}
