package vn.chat.user.gui.friend;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Lời mời kết bạn (U06, U07).
 * Phân công: [TV1] Phụ trách chính
 */
public class FriendRequestPanel extends JPanel {

    private final User currentUser;

    public FriendRequestPanel(User user) {
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel lblTitle = new JLabel("📩 Lời mời kết bạn (U06, U07) - [TV1]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV1] Hoàn thiện danh sách lời mời đã nhận & đã gửi</b><br>Nút Đồng ý / Từ chối lời mời kết bạn</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(lblTitle, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
