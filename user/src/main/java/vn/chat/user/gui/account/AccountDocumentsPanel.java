package vn.chat.user.gui.account;

import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;
import static vn.chat.user.gui.account.AuthUi.*;

/** Nội dung dự thảo theo thiết kế U02-11/12; đọc tài liệu không thay đổi ô đồng ý. */
final class AccountDocumentsPanel extends JPanel {
    private static final String[][] TERMS = {
        {"Phạm vi sử dụng", "ChatMe phục vụ kết nối bạn bè và trò chuyện cá nhân, nhóm trong phạm vi đồ án.",
            "Việc tạo tài khoản và sử dụng dịch vụ cần tuân theo các quy tắc dưới đây."},
        {"Tài khoản và mật khẩu", "Bạn chịu trách nhiệm về thông tin tài khoản và giữ bí mật mật khẩu của mình.",
            "Không chia sẻ mật khẩu hoặc sử dụng tài khoản để giả mạo người khác."},
        {"Quy tắc trò chuyện", "Không gửi spam, lừa đảo, quấy rối hoặc xâm phạm quyền của người khác.",
            "Bạn có thể chặn người dùng và gửi báo cáo kèm lý do để quản trị viên xem xét."},
        {"Xử lý vi phạm", "Quản trị viên xem xét báo cáo và có thể khóa hoặc mở khóa tài khoản.",
            "Gửi báo cáo không đồng nghĩa tài khoản bị báo cáo sẽ bị khóa tự động."},
        {"Cập nhật và hỗ trợ", "Đây là bản dự thảo. Các thay đổi cần được thông báo rõ trước khi áp dụng.",
            "Nhóm sẽ bổ sung đầu mối hỗ trợ trước khi đưa ứng dụng vào sử dụng."}
    };
    private static final String[][] PRIVACY = {
        {"Dữ liệu được xử lý", "Tài khoản gồm username, họ tên, email; địa chỉ, ngày sinh, giới tính nếu cung cấp.",
            "Ứng dụng xử lý bạn bè, tin nhắn, lịch sử đăng nhập và thông tin báo cáo spam."},
        {"Mục đích sử dụng", "Dữ liệu phục vụ đăng nhập, kết nối bạn bè, lưu tin nhắn và xử lý báo cáo.",
            "Email được dùng để gửi mật khẩu khôi phục khi bạn yêu cầu."},
        {"Dịch vụ bên ngoài và tính năng AI", "Khi bạn chủ động dùng hỗ trợ AI, nội dung được gửi có thể chuyển tới dịch vụ LLM.",
            "Tránh đưa thông tin nhạy cảm vào phần nội dung bạn muốn AI xử lý."},
        {"Bảo vệ dữ liệu và quyền truy cập", "Thiết kế dự kiến băm mật khẩu, bảo vệ kết nối và phân quyền người dùng.",
            "Quyền quản trị cần được giới hạn theo từng chức năng của hệ thống."},
        {"Lưu trữ và chỉnh sửa", "Bạn có thể cập nhật hồ sơ. Xóa lịch sử trò chuyện chỉ áp dụng ở phía bạn.",
            "Thời gian lưu dữ liệu và đầu mối hỗ trợ cần được công bố trước khi phát hành."}
    };
    private final Consumer<RegisterState> navigation;

    AccountDocumentsPanel(Consumer<RegisterState> navigation) {
        super(new BorderLayout()); this.navigation = navigation;
    }

    void showDocument(RegisterState state) {
        removeAll(); boolean privacy = state == RegisterState.PRIVACY;
        add(columns(sidebar(privacy), content(privacy), 0.265625));
        revalidate(); repaint();
    }

    private JScrollPane sidebar(boolean privacy) {
        JPanel side = new DocumentSidebar();
        side.setBorder(BorderFactory.createEmptyBorder(44, 24, 44, 24));
        JPanel logo = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); logo.setOpaque(false);
        logo.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        RoundedPanel mark = new RoundedPanel(Color.WHITE, 28); mark.setPreferredSize(new Dimension(44, 44));
        mark.setLayout(new GridBagLayout()); mark.add(new JLabel(new LoginIcon(LoginIcon.Kind.CHAT, 24, LINK)));
        logo.add(mark); logo.add(Box.createHorizontalStrut(12)); logo.add(label("ChatMe", 24, true, INK));
        row(side, logo, 224, 44); gap(side, 44);
        JPanel heading = column(); heading.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        row(heading, label("Kết nối an toàn,", 20, true, INK), 216, 28);
        row(heading, label("bắt đầu từ hiểu rõ.", 20, true, INK), 216, 28);
        row(side, heading, 224, 56); gap(side, 18);
        JPanel description = column(); description.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        row(description, label("Tìm hiểu cách ChatMe hoạt động", 12, false, INK), 216, 22);
        row(description, label("và cách dữ liệu được sử dụng.", 12, false, INK), 216, 22);
        row(side, description, 224, 44); gap(side, 20);
        JLabel section = label("TÀI LIỆU TÀI KHOẢN", 10, true, LINK);
        section.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0)); row(side, section, 224, 18); gap(side, 13);
        row(side, nav("Điều khoản sử dụng", LoginIcon.Kind.CHECK, !privacy, RegisterState.TERMS), 224, 48); gap(side, 12);
        row(side, nav("Chính sách bảo mật", LoginIcon.Kind.SHIELD, privacy, RegisterState.PRIVACY), 224, 48); gap(side, 28);
        RoundedPanel picture = new RoundedPanel(Color.WHITE, 28); picture.setLayout(new GridBagLayout());
        picture.add(new ChibiPanel(208, 124)); row(side, picture, 224, 134);
        side.add(Box.createVerticalGlue());
        JLabel footer = label("Minh bạch để an tâm kết nối.", 11, false, INK);
        footer.setIcon(new LoginIcon(LoginIcon.Kind.SHIELD, 16, INK)); footer.setIconTextGap(8);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0)); row(side, footer, 224, 24);
        // Sidebar cuộn cùng cửa sổ thấp, không ép các hàng chồng lên nhau.
        JScrollPane scroll = new JScrollPane(side, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder()); scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    private JPanel nav(String title, LoginIcon.Kind icon, boolean selected, RegisterState target) {
        RoundedPanel background = new RoundedPanel(selected ? Color.WHITE : new Color(0xF5CAA8), 16);
        background.setLayout(new BorderLayout()); JButton button = new JButton(title);
        button.setName(target == RegisterState.TERMS ? "navTerms" : "navPrivacy");
        button.setFont(selected ? AppFont.bold(12) : AppFont.regular(12)); button.setForeground(selected ? LINK : INK);
        button.setIcon(new LoginIcon(icon, 18, LINK)); button.setIconTextGap(10);
        button.setHorizontalAlignment(SwingConstants.LEFT); button.setContentAreaFilled(false);
        button.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 8));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> navigation.accept(target)); background.add(button); return background;
    }

    private JScrollPane content(boolean privacy) {
        JPanel content = column();
        JButton back = linkButton("Quay lại đăng ký"); back.setName("backToRegister");
        back.setIcon(new LoginIcon(LoginIcon.Kind.ARROW_LEFT, 16, LINK)); back.setIconTextGap(7);
        back.addActionListener(e -> navigation.accept(RegisterState.DEFAULT));
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); backRow.setOpaque(false); backRow.add(back);
        row(content, backRow, 664, 22); gap(content, 8);
        JPanel heading = new JPanel(new BorderLayout()); heading.setOpaque(false);
        heading.add(label(privacy ? "Chính sách bảo mật" : "Điều khoản sử dụng", 30, true, INK));
        RoundedPanel badge = new RoundedPanel(new Color(0xFCF0E7), 26); badge.setLayout(new GridBagLayout());
        badge.setPreferredSize(new Dimension(120, 26)); badge.add(label("Bản dự thảo", 11, true, LINK));
        JPanel badgeRow = new JPanel(new GridBagLayout()); badgeRow.setOpaque(false); badgeRow.add(badge);
        heading.add(badgeRow, BorderLayout.EAST); row(content, heading, 664, 40);
        row(content, label(privacy ? "Hiểu dữ liệu của bạn được sử dụng như thế nào."
                : "Đọc trước khi tạo tài khoản và bắt đầu trò chuyện.", 12, false, MUTED), 664, 20);
        gap(content, 25); rule(content); gap(content, 17);
        String[][] sections = privacy ? PRIVACY : TERMS;
        for (int i = 0; i < sections.length; i++) {
            JPanel title = new JPanel(new BorderLayout(13, 0)); title.setOpaque(false);
            RoundedPanel number = new RoundedPanel(new Color(0xFCF0E7), 10); number.setLayout(new GridBagLayout());
            number.setPreferredSize(new Dimension(24, 24)); number.add(label("%02d".formatted(i + 1), 10, true, LINK));
            title.add(number, BorderLayout.WEST); title.add(label(sections[i][0], 14, true, INK));
            row(content, title, 664, 24); gap(content, 4);
            row(content, label(sections[i][1], 12, false, MUTED), 664, 20);
            row(content, label(sections[i][2], 12, false, MUTED), 664, 20); gap(content, 12);
        }
        gap(content, 20); rule(content); gap(content, 20);
        JPanel actions = new JPanel(new BorderLayout()); actions.setOpaque(false);
        JButton secondary = new JButton(privacy ? "Điều khoản sử dụng" : "Quay lại đăng ký");
        secondary.setName(privacy ? "footerTerms" : "footerBackToRegister");
        secondary.setFont(AppFont.bold(13)); secondary.setForeground(INK); secondary.setBackground(Color.WHITE);
        secondary.setBorder(new FieldBorder(LINE)); secondary.setPreferredSize(new Dimension(232, 44));
        secondary.addActionListener(e -> navigation.accept(privacy ? RegisterState.TERMS : RegisterState.DEFAULT));
        PeachButton primary = new PeachButton(); primary.setText(privacy ? "Quay lại đăng ký" : "Xem Chính sách bảo mật");
        primary.setName(privacy ? "footerBackToRegister" : "footerPrivacy"); primary.setPreferredSize(new Dimension(280, 44));
        primary.addActionListener(e -> navigation.accept(privacy ? RegisterState.DEFAULT : RegisterState.PRIVACY));
        actions.add(secondary, BorderLayout.WEST); actions.add(primary, BorderLayout.EAST); row(content, actions, 664, 44); gap(content, 8);
        row(content, label("Đọc tài liệu không tự động tích ô đồng ý trong form đăng ký.", 11, false, MUTED), 664, 20);
        return scroll(content, 22, 40, false);
    }
    private static void gap(JPanel panel, int height) { panel.add(Box.createVerticalStrut(height)); }
    private static void rule(JPanel panel) {
        JPanel line = new JPanel(); line.setBackground(LINE); row(panel, line, 664, 1);
    }
    private static final class DocumentSidebar extends JPanel implements Scrollable {
        DocumentSidebar() { setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setBackground(PEACH); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(20, r.height - 40); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }
}
