package vn.chat.user.navigation;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.account.ProfilePanel;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.friend.FriendListPanel;
import vn.chat.user.gui.friend.FriendRequestPanel;
import vn.chat.user.gui.friend.UserSearchPanel;

import javax.swing.*;
import java.awt.*;

/**
 * Khung giao diện chính của UserApp.
 * Chứa tab navigation chuyển đổi giữa các module của TV1, TV2, TV3.
 */
public class MainFrame extends JFrame {

    private final User currentUser;

    public MainFrame(User user) {
        super("ChatSystem - Ứng dụng Người Dùng (V1 Skeleton)");
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(960, 680);
        setLocationRelativeTo(null);
        getContentPane().setBackground(AppTheme.BACKGROUND);
        setLayout(new BorderLayout());

        // Header Bar
        JPanel headerBar = new JPanel(new BorderLayout());
        headerBar.setBackground(AppTheme.PRIMARY);
        headerBar.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JLabel lblBrand = new JLabel("💬 ChatSystem V1");
        lblBrand.setFont(AppFont.h2());
        lblBrand.setForeground(Color.WHITE);

        JLabel lblUser = new JLabel("Xin chào, " + (currentUser != null ? currentUser.getFullName() : "Khách") + "  ");
        lblUser.setFont(AppFont.bodyBold());
        lblUser.setForeground(Color.WHITE);

        headerBar.add(lblBrand, BorderLayout.WEST);
        headerBar.add(lblUser, BorderLayout.EAST);
        add(headerBar, BorderLayout.NORTH);

        // Tabbed Pane
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(AppFont.bodyBold());

        // Tab 1: Chat (TV2)
        tabbedPane.addTab("💬 Trò chuyện [TV2]", new ChatPanel(currentUser));

        // Tab 2: Bạn bè (TV1)
        tabbedPane.addTab("👥 Bạn bè [TV1]", new FriendListPanel(currentUser));

        // Tab 3: Lời mời kết bạn (TV1)
        tabbedPane.addTab("📩 Lời mời [TV1]", new FriendRequestPanel(currentUser));

        // Tab 4: Tìm kiếm (TV1)
        tabbedPane.addTab("🔍 Tìm người [TV1]", new UserSearchPanel(currentUser));

        // Tab 5: Hồ sơ (TV1)
        tabbedPane.addTab("👤 Cá nhân [TV1]", new ProfilePanel(currentUser));

        add(tabbedPane, BorderLayout.CENTER);
    }
}
