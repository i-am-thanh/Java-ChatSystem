package vn.chat.user.gui.chat;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Hỗ trợ AI gợi ý tin nhắn (U12).
 * Phân công: [TV2] giao diện; nghiệp vụ gọi LlmAssistBUS [TV3]
 */
public class LlmAssistDialog extends JDialog {

    public LlmAssistDialog(JFrame parent) {
        super(parent, "Trợ lý AI Gợi ý tin nhắn (U12) - [TV2]", true);
        setSize(420, 260);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout(12, 12));

        JLabel lbl = new JLabel("<html><center><b>// TODO: [TV2] Giao diện gợi ý tin nhắn, gọi LlmAssistBUS.rewrite()</b><br>Người dùng chọn phong cách (Lịch sự, Thân thiện, Ngắn gọn) để nhận gợi ý</center></html>", SwingConstants.CENTER);
        add(lbl, BorderLayout.CENTER);

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dispose());
        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        pnl.add(btnClose);
        add(pnl, BorderLayout.SOUTH);
    }
}
