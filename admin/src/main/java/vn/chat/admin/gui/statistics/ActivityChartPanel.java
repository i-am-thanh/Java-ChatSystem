package vn.chat.admin.gui.statistics;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Biểu đồ hoạt động theo giờ - JFreeChart (A09).
 * Phân công: [TV3] Phụ trách chính
 */
public class ActivityChartPanel extends JPanel {

    public ActivityChartPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("📊 Biểu Đồ Hoạt Động Theo Giờ - JFreeChart (A09) - [TV3]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV3] Vẽ biểu đồ cột hoạt động 24h bằng JFreeChart (A09)</b><br>Trực quan hóa lượng người dùng online/hoạt động theo từng khung giờ trong ngày</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
