package vn.chat.admin.gui.loginhistory;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Lịch sử đăng nhập toàn hệ thống (A02).
 * Phân công: [TV1] Phụ trách chính
 */
public class LoginHistoryPanel extends JPanel {

    public LoginHistoryPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("🕒 Lịch Sử Đăng Nhập (A02) - [TV1]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV1] Hoàn thiện bảng lịch sử đăng nhập (A02)</b><br>Lọc theo username và khoảng ngày; Hiển thị IP, thời gian đăng nhập và trạng thái</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
