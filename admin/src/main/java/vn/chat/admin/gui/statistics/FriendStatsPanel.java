package vn.chat.admin.gui.statistics;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Thống kê bạn bè của người dùng (A07).
 * Phân công: [TV3] Phụ trách chính
 */
public class FriendStatsPanel extends JPanel {

    public FriendStatsPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("🕸️ Thống Kê Quan Hệ Bạn Bè (A07) - [TV3]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV3] Thuật toán đồ thị bạn bè 2-step (A07)</b><br>Thống kê số bạn bè trực tiếp (Bậc 1) và bạn của bạn bè (Bậc 2) theo từng user</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
