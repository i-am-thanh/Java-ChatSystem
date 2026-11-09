package vn.chat.admin.gui.spam;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Quản lý báo cáo vi phạm / spam (A04).
 * Phân công: [TV3] Phụ trách chính
 */
public class SpamReportPanel extends JPanel {

    public SpamReportPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("🚨 Báo Cáo Vi Phạm & Spam (A04) - [TV3]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV3] Hoàn thiện bảng báo cáo vi phạm (A04)</b><br>Hiển thị người báo cáo, người bị báo cáo, lý do, thời gian; Chức năng Khóa Spammer hoặc Bỏ qua</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
