package vn.chat.admin.gui.statistics;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Biểu đồ số lượng đăng ký mới theo thời gian (A06).
 * Phân công: [TV3] Phụ trách chính (Sử dụng thư viện JFreeChart)
 */
public class RegistrationChartPanel extends JPanel {

    public RegistrationChartPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("📈 Biểu Đồ Đăng Ký Mới - JFreeChart (A06) - [TV3]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV3] Tích hợp biểu đồ đường / cột bằng JFreeChart (A06)</b><br>Trực quan hóa lượng đăng ký mới theo từng ngày/tháng</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
