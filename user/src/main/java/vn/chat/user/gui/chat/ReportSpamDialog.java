package vn.chat.user.gui.chat;

import vn.chat.common.model.User;

import javax.swing.*;
import java.awt.*;

/**
 * Dialog Báo cáo người dùng vi phạm / spam (U12).
 * Phân công: [TV2] giao diện; nghiệp vụ gọi SpamReportBUS [TV3]
 */
public class ReportSpamDialog extends JDialog {

    public ReportSpamDialog(JFrame parent, User targetUser, User reporter) {
        super(parent, "Báo cáo người dùng vi phạm - [TV2]", true);
        setSize(400, 240);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout(12, 12));

        JLabel lbl = new JLabel("<html><center><b>// TODO: [TV2] Form báo cáo spam, gọi SpamReportBUS.report()</b><br>Nhập lý do báo cáo gửi lên quản trị viên</center></html>", SwingConstants.CENTER);
        add(lbl, BorderLayout.CENTER);

        JButton btnClose = new JButton("Đóng");
        btnClose.addActionListener(e -> dispose());
        JPanel pnl = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        pnl.add(btnClose);
        add(pnl, BorderLayout.SOUTH);
    }
}
