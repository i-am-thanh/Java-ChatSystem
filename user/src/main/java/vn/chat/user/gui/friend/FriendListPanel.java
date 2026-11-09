package vn.chat.user.gui.friend;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.FriendBUS;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Danh sách bạn bè (U05).
 * Phân công: [TV1] Phụ trách chính
 */
public class FriendListPanel extends JPanel {

    private final User currentUser;
    private final FriendBUS friendBUS = new FriendBUS();

    public FriendListPanel(User user) {
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel header = new JPanel(new BorderLayout());
        JLabel lblTitle = new JLabel("👥 Danh sách bạn bè (U05) - [TV1]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JButton btnAction = new JButton("Hủy kết bạn / Chặn (U08)");
        btnAction.addActionListener(e -> {
            // TODO: [TV1] Mở dialog hủy kết bạn hoặc chặn người dùng U08
            new ConfirmUnfriendBlockDialog((JFrame) SwingUtilities.getWindowAncestor(this), null, currentUser).setVisible(true);
        });

        header.add(lblTitle, BorderLayout.WEST);
        header.add(btnAction, BorderLayout.EAST);

        // Placeholder List
        JPanel placeholder = AppTheme.createCardPanel();
        placeholder.setLayout(new GridBagLayout());
        JLabel lblNotice = new JLabel("<html><center><b>// TODO: [TV1] Hoàn thiện bảng danh sách bạn bè</b><br>Hiển thị họ tên, trạng thái Online/Offline, nút Trò chuyện và Hủy kết bạn</center></html>");
        lblNotice.setFont(AppFont.body());
        lblNotice.setForeground(AppTheme.TEXT_SECONDARY);
        placeholder.add(lblNotice);

        add(header, BorderLayout.NORTH);
        add(placeholder, BorderLayout.CENTER);
    }
}
