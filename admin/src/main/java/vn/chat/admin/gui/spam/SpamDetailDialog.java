package vn.chat.admin.gui.spam;

import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;

/**
 * Hộp thoại của A04: xác nhận "Khóa tài khoản?" / "Bỏ qua báo cáo?" và xem nhanh thông tin tài khoản.
 * Hộp thoại không viền, làm tối nền cửa sổ phía sau như Figma.
 * Phân công: [TV3]
 */
public final class SpamDetailDialog extends JDialog {

    public enum Kind {
        LOCK, DISMISS
    }

    private boolean confirmed;

    private SpamDetailDialog(Window owner) {
        super(owner, ModalityType.APPLICATION_MODAL);
        setUndecorated(true);
        setResizable(false);
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (UnsupportedOperationException ignored) {
            // Hệ thống không hỗ trợ cửa sổ trong suốt: giữ nền đặc, vẫn dùng được
        }
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** Hiển thị hộp thoại xác nhận. Trả về true nếu người dùng bấm nút xác nhận. */
    public static boolean confirm(Component parent, Kind kind, User target, String reportCode) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        SpamDetailDialog d = new SpamDetailDialog(owner);
        boolean lock = kind == Kind.LOCK;
        String username = target == null ? "?" : target.getUsername();

        AdminUi.RoundedPanel root = new AdminUi.RoundedPanel(14, AdminUi.CARD, AdminUi.BORDER);
        root.setLayout(new BorderLayout(0, 18));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));

        JLabel title = new JLabel(lock ? "Khóa tài khoản?" : "Bỏ qua báo cáo?",
                new LineIcon(lock ? LineIcon.Kind.LOCK : LineIcon.Kind.CHECK, AdminUi.ACCENT, 22), SwingConstants.LEFT);
        title.setIconTextGap(16);
        title.setFont(AdminUi.bold(22));
        title.setForeground(AdminUi.TEXT);

        JPanel center = new JPanel(new BorderLayout(0, 18));
        center.setOpaque(false);
        center.add(userCard(target, reportCode), BorderLayout.NORTH);
        JLabel text = new JLabel(lock
                ? "Khóa @" + username + " và xử lý " + reportCode + "."
                : "Đánh dấu " + reportCode + " đã xử lý.");
        text.setFont(AdminUi.font(13.5f));
        text.setForeground(AdminUi.TEXT);
        text.setVerticalAlignment(SwingConstants.TOP);
        center.add(text, BorderLayout.CENTER);

        JButton cancel = AdminUi.secondaryButton("Hủy");
        cancel.setPreferredSize(new Dimension(168, 40));
        cancel.addActionListener(e -> d.dispose());
        JButton ok = AdminUi.primaryButton(lock ? "Khóa và xử lý" : "Bỏ qua báo cáo");
        ok.addActionListener(e -> {
            d.confirmed = true;
            d.dispose();
        });
        JPanel buttons = new JPanel(new BorderLayout(16, 0));
        buttons.setOpaque(false);
        buttons.add(cancel, BorderLayout.WEST);
        buttons.add(ok, BorderLayout.CENTER);
        ok.setPreferredSize(new Dimension(10, 40));

        root.add(title, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        d.setContentPane(root);
        d.getRootPane().setDefaultButton(ok);
        d.showDimmed(new Dimension(584, 414), owner);
        return d.confirmed;
    }

    /** Xem nhanh tài khoản người bị báo cáo (không chuyển sang màn hình quản lý người dùng của TV1). */
    public static void showAccount(Component parent, User user, long reportCount) {
        if (user == null) {
            return;
        }
        Window owner = SwingUtilities.getWindowAncestor(parent);
        SpamDetailDialog d = new SpamDetailDialog(owner);

        AdminUi.RoundedPanel root = new AdminUi.RoundedPanel(14, AdminUi.CARD, AdminUi.BORDER);
        root.setLayout(new BorderLayout(0, 18));
        root.setBorder(new EmptyBorder(24, 28, 24, 28));

        JLabel title = new JLabel("Thông tin tài khoản", new LineIcon(LineIcon.Kind.USER, AdminUi.ACCENT, 22),
                SwingConstants.LEFT);
        title.setIconTextGap(16);
        title.setFont(AdminUi.bold(22));
        title.setForeground(AdminUi.TEXT);

        JPanel info = new JPanel(new GridBagLayout());
        info.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(5, 0, 5, 24);
        boolean locked = user.getStatus() == AccountStatus.LOCKED;
        Object[][] rows = {
                {"Email", user.getEmail()},
                {"Ngày tạo", user.getCreatedAt() == null ? "" : user.getCreatedAt().format(AdminUi.DATE_TIME)},
                {"Trạng thái", locked
                        ? AdminUi.badge("Bị khóa", AdminUi.DANGER_BG, AdminUi.DANGER_TEXT)
                        : AdminUi.badge("Hoạt động", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT)},
                {"Số lần bị báo cáo", String.valueOf(reportCount)}
        };
        for (int i = 0; i < rows.length; i++) {
            c.gridy = i;
            c.gridx = 0;
            c.weightx = 0;
            info.add(AdminUi.mutedLabel((String) rows[i][0]), c);
            c.gridx = 1;
            c.weightx = 1;
            if (rows[i][1] instanceof JComponent) {
                info.add((JComponent) rows[i][1], c);
            } else {
                JLabel v = new JLabel(String.valueOf(rows[i][1]));
                v.setFont(AdminUi.font(13.5f));
                v.setForeground(AdminUi.TEXT);
                info.add(v, c);
            }
        }

        JPanel center = new JPanel(new BorderLayout(0, 16));
        center.setOpaque(false);
        center.add(userCard(user, null), BorderLayout.NORTH);
        center.add(info, BorderLayout.CENTER);

        JButton close = AdminUi.primaryButton("Đóng");
        close.setPreferredSize(new Dimension(10, 40));
        close.addActionListener(e -> d.dispose());

        root.add(title, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(close, BorderLayout.SOUTH);
        d.setContentPane(root);
        d.getRootPane().setDefaultButton(close);
        d.showDimmed(new Dimension(520, 420), owner);
    }

    private static JPanel userCard(User user, String reportCode) {
        AdminUi.RoundedPanel card = new AdminUi.RoundedPanel(10, AdminUi.MESSAGE_BG, AdminUi.BORDER);
        card.setLayout(new BorderLayout(14, 0));
        card.setBorder(new EmptyBorder(14, 16, 14, 22));
        String fullName = user == null ? "Không rõ" : user.getFullName();
        JPanel avatarWrap = new JPanel(new GridBagLayout());
        avatarWrap.setOpaque(false);
        avatarWrap.add(new AdminUi.Avatar(AdminUi.initials(fullName), 34));
        JPanel text = new JPanel(new GridLayout(2, 1, 0, 2));
        text.setOpaque(false);
        JLabel name = new JLabel(fullName);
        name.setFont(AdminUi.bold(14.5f));
        name.setForeground(AdminUi.TEXT);
        JLabel handle = new JLabel(user == null ? "" : "@" + user.getUsername());
        handle.setFont(AdminUi.font(12));
        handle.setForeground(AdminUi.MUTED);
        text.add(name);
        text.add(handle);
        card.add(avatarWrap, BorderLayout.WEST);
        card.add(text, BorderLayout.CENTER);
        if (reportCode != null) {
            JLabel code = new JLabel(reportCode);
            code.setFont(AdminUi.bold(13));
            code.setForeground(AdminUi.MUTED);
            card.add(code, BorderLayout.EAST);
        }
        return card;
    }

    /** Làm tối cửa sổ cha trong lúc hộp thoại mở, rồi khôi phục glass pane cũ. */
    private void showDimmed(Dimension size, Window owner) {
        setSize(size);
        setLocationRelativeTo(owner);
        JRootPane ownerRoot = owner instanceof RootPaneContainer ? ((RootPaneContainer) owner).getRootPane() : null;
        Component oldGlass = ownerRoot == null ? null : ownerRoot.getGlassPane();
        boolean oldVisible = oldGlass != null && oldGlass.isVisible();
        if (ownerRoot != null) {
            JComponent dim = new JComponent() {
                @Override
                protected void paintComponent(Graphics g) {
                    g.setColor(new Color(48, 37, 31, 70));
                    g.fillRect(0, 0, getWidth(), getHeight());
                }
            };
            dim.addMouseListener(new MouseAdapter() {
            });
            ownerRoot.setGlassPane(dim);
            dim.setVisible(true);
        }
        try {
            setVisible(true);
        } finally {
            if (ownerRoot != null && oldGlass != null) {
                ownerRoot.setGlassPane(oldGlass);
                oldGlass.setVisible(oldVisible);
                ownerRoot.repaint();
            }
        }
    }
}
