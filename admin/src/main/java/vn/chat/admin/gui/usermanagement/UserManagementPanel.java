package vn.chat.admin.gui.usermanagement;

import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Quản lý danh sách người dùng (A01).
 * Phân công: [TV1] Phụ trách chính
 */
public class UserManagementPanel extends JPanel {

    public UserManagementPanel() {
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel header = new JPanel(new BorderLayout());
        JLabel lblTitle = new JLabel("👥 Quản lý Người Dùng (A01) - [TV1]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton btnAdd = new JButton("➕ Thêm người dùng");
        JButton btnLock = new JButton("🔒 Khóa / Mở khóa");
        actions.add(btnAdd);
        actions.add(btnLock);

        header.add(lblTitle, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV1] Hoàn thiện bảng quản lý người dùng (A01)</b><br>Bộ lọc tìm kiếm theo tên, username, trạng thái; Chức năng cập nhật, đổi mật khẩu và xem danh sách bạn bè</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(header, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
