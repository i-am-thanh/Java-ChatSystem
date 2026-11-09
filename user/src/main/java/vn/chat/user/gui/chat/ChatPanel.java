package vn.chat.user.gui.chat;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.group.GroupDialog;

import javax.swing.*;
import java.awt.*;

/**
 * Panel Khung chat chính và hiển thị tin nhắn (U09).
 * Phân công: [TV2] Phụ trách chính
 */
public class ChatPanel extends JPanel {

    private final User currentUser;

    public ChatPanel(User user) {
        this.currentUser = user;
        initUI();
    }

    private void initUI() {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Top Toolbar
        JPanel topBar = new JPanel(new BorderLayout());
        JLabel lblTitle = new JLabel("💬 Trò chuyện (U09) - [TV2]");
        lblTitle.setFont(AppFont.h2());
        lblTitle.setForeground(AppTheme.PRIMARY);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton btnCreateGroup = new JButton("➕ Tạo nhóm (U11)");
        btnCreateGroup.addActionListener(e -> {
            // TODO: [TV2] Mở dialog tạo nhóm mới
            new GroupDialog((JFrame) SwingUtilities.getWindowAncestor(this), currentUser).setVisible(true);
        });

        JButton btnSearchMsg = new JButton("🔍 Tìm tin nhắn (U10)");
        btnSearchMsg.addActionListener(e -> {
            // TODO: [TV2] Mở tìm kiếm tin nhắn
            new MessageSearchDeletePanel(currentUser).showDialog((JFrame) SwingUtilities.getWindowAncestor(this));
        });

        JButton btnLlm = new JButton("🤖 AI Gợi ý (U12) - [TV3]");
        btnLlm.addActionListener(e -> {
            // TODO: [TV3] Mở AI Assist Dialog
            new LlmAssistDialog((JFrame) SwingUtilities.getWindowAncestor(this)).setVisible(true);
        });

        actions.add(btnCreateGroup);
        actions.add(btnSearchMsg);
        actions.add(btnLlm);

        topBar.add(lblTitle, BorderLayout.WEST);
        topBar.add(actions, BorderLayout.EAST);

        // Center SplitPane Placeholder
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(260);

        JPanel leftPanel = AppTheme.createCardPanel();
        leftPanel.setLayout(new GridBagLayout());
        JLabel lblLeft = new JLabel("<html><center><b>Danh sách cuộc trò chuyện</b><br>// TODO: [TV2] Chat 1-1 & Nhóm</center></html>");
        lblLeft.setForeground(AppTheme.TEXT_SECONDARY);
        leftPanel.add(lblLeft);

        JPanel rightPanel = AppTheme.createCardPanel();
        rightPanel.setLayout(new GridBagLayout());
        JLabel lblRight = new JLabel("<html><center><b>Khung hiển thị bong bóng tin nhắn</b><br>// TODO: [TV2] Tin nhắn người gửi / nhận, ô nhập văn bản, nút gửi</center></html>");
        lblRight.setForeground(AppTheme.TEXT_SECONDARY);
        rightPanel.add(lblRight);

        splitPane.setLeftComponent(leftPanel);
        splitPane.setRightComponent(rightPanel);

        add(topBar, BorderLayout.NORTH);
        add(splitPane, BorderLayout.CENTER);
    }
}
