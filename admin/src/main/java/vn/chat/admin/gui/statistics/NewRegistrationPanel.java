package vn.chat.admin.gui.statistics;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Danh sách người dùng đăng ký mới theo thời gian (A05).
 * Phân công: [TV3] Phụ trách chính
 */
public class NewRegistrationPanel extends JPanel {

    public NewRegistrationPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("📊 Danh Sách Đăng Ký Mới (A05) - [TV3]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV3] Hoàn thiện bảng đăng ký mới (A05)</b><br>Lọc theo khoảng ngày đăng ký, hiển thị thông tin và xuất danh sách</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
