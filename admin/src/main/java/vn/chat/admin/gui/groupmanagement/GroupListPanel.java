package vn.chat.admin.gui.groupmanagement;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Quản lý danh sách nhóm trò chuyện (A03).
 * Phân công: [TV2] Phụ trách chính
 */
public class GroupListPanel extends JPanel {

    public GroupListPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("👥 Quản Lý Nhóm Trò Chuyện (A03) - [TV2]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV2] Hoàn thiện bảng quản lý nhóm chat (A03)</b><br>Hiển thị tên nhóm, ngày tạo, số lượng thành viên; Xem danh sách Admin và Thành viên nhóm</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
