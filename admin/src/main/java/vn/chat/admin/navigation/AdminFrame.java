package vn.chat.admin.navigation;

import vn.chat.admin.gui.groupmanagement.GroupListPanel;
import vn.chat.admin.gui.loginhistory.LoginHistoryPanel;
import vn.chat.admin.gui.spam.SpamReportPanel;
import vn.chat.admin.gui.statistics.*;
import vn.chat.admin.gui.usermanagement.UserManagementPanel;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Dashboard Quản Trị Viên (AdminFrame).
 * Sử dụng CardLayout để chuyển đổi giữa các module của TV1, TV2, TV3.
 */
public class AdminFrame extends JFrame {

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel pnlCards = new JPanel(cardLayout);

    public AdminFrame() {
        super("ChatSystem - Bảng Điều Khiển Quản Trị Viên (V1 Skeleton)");
        initUI();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1080, 720);
        setLocationRelativeTo(null);
        getContentPane().setBackground(AppTheme.BACKGROUND);
        setLayout(new BorderLayout());

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(AppTheme.PRIMARY);
        header.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

        JLabel lblTitle = new JLabel("🛡️ ChatSystem - Trung Tâm Quản Trị");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(Color.WHITE);

        JLabel lblAdmin = new JLabel("Admin: admin (Quản trị viên tối cao)  ");
        lblAdmin.setFont(AppFont.bodyBold());
        lblAdmin.setForeground(Color.WHITE);

        header.add(lblTitle, BorderLayout.WEST);
        header.add(lblAdmin, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // Sidebar Navigation
        JPanel sidebar = new JPanel(new GridLayout(8, 1, 0, 6));
        sidebar.setPreferredSize(new Dimension(240, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        sidebar.setBackground(AppTheme.SURFACE);

        addNavButton(sidebar, "👥 Quản lý User [TV1]", "USER");
        addNavButton(sidebar, "🕒 Lịch sử Login [TV1]", "LOGIN");
        addNavButton(sidebar, "💬 Quản lý Nhóm [TV2]", "GROUP");
        addNavButton(sidebar, "🚨 Báo cáo Spam [TV3]", "SPAM");
        addNavButton(sidebar, "📊 Đăng ký mới [TV3]", "REG");
        addNavButton(sidebar, "📈 Biểu đồ ĐK [TV3]", "REG_CHART");
        addNavButton(sidebar, "🕸️ Thống kê Bạn bè [TV3]", "FRIEND_STATS");
        addNavButton(sidebar, "⚡ Hoạt động giờ [TV3]", "ACT_CHART");

        add(sidebar, BorderLayout.WEST);

        // Center Content Cards
        pnlCards.add(new UserManagementPanel(), "USER");
        pnlCards.add(new LoginHistoryPanel(), "LOGIN");
        pnlCards.add(new GroupListPanel(), "GROUP");
        pnlCards.add(new SpamReportPanel(), "SPAM");
        pnlCards.add(new NewRegistrationPanel(), "REG");
        pnlCards.add(new RegistrationChartPanel(), "REG_CHART");
        pnlCards.add(new FriendStatsPanel(), "FRIEND_STATS");
        pnlCards.add(new ActivityChartPanel(), "ACT_CHART");

        add(pnlCards, BorderLayout.CENTER);
    }

    private void addNavButton(JPanel container, String text, String cardName) {
        JButton btn = new JButton(text);
        btn.setFont(AppFont.body());
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.addActionListener(e -> cardLayout.show(pnlCards, cardName));
        container.add(btn);
    }
}
