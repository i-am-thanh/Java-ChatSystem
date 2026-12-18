package vn.chat.user.gui.account;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.ProfileBUS.ProfileInfo;
import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import static vn.chat.user.gui.account.AuthUi.*;

/** Thành phần bố cục U04; dùng LayoutManager, nhịp dọc theo bản thiết kế 1024×720. */
final class ProfileUi {
    static final int WIDTH = 664;
    static final Color SOFT = new Color(0xFFFCFA), READ_ONLY = new Color(0xF7F4F1), GREEN = new Color(0x17804B);
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private ProfileUi() { }

    static final class Page {
        final JPanel panel = column();
        private int y = 66;
        void add(JComponent component, int height) { stretchRow(panel, component, WIDTH, height); y += height; }
        void gap(int height) { panel.add(Box.createVerticalStrut(height)); y += height; }
        void at(int position) { gap(Math.max(0, position - y)); }
    }

    static void stretchRow(JPanel panel, JComponent component, int preferredWidth, int height) {
        component.setMinimumSize(new Dimension(1, height));
        component.setPreferredSize(new Dimension(preferredWidth, height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(component);
    }

    static JScrollPane responsiveScroll(JPanel page) {
        JPanel viewport = new ProfileViewport();
        viewport.setBorder(BorderFactory.createEmptyBorder(22, 40, 24, 40));
        GridBagConstraints c = new GridBagConstraints();
        c.weightx = 1; c.weighty = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        viewport.add(page, c);
        JScrollPane scroll = new JScrollPane(viewport, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setName("profileContentScroll");
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    private static final class ProfileViewport extends JPanel implements Scrollable {
        ProfileViewport() { super(new GridBagLayout()); setBackground(Color.WHITE); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(20, r.height - 40); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }

    static RoundedPanel card(Color fill, int vertical, int horizontal) {
        RoundedPanel card = new RoundedPanel(fill, 24);
        card.setBorder(BorderFactory.createCompoundBorder(new FieldBorder(LINE),
                BorderFactory.createEmptyBorder(vertical - 1, horizontal - 13, vertical - 1, horizontal - 13)));
        return card;
    }

    static JPanel avatar(String fullName, int size) {
        RoundedPanel avatar = new RoundedPanel(new Color(0xFBE0CE), size);
        avatar.setPreferredSize(new Dimension(size, size)); avatar.setLayout(new GridBagLayout());
        String[] parts = fullName.trim().split("\\s+"); String last = parts[parts.length - 1];
        String initials = last.substring(0, Math.min(2, last.length())).toUpperCase(java.util.Locale.ROOT);
        avatar.add(label(initials, size >= 50 ? 22 : 12, true, LINK)); return avatar;
    }

    static JPanel identity(ProfileInfo info) {
        JPanel card = card(SOFT, 18, 24); card.setLayout(new BorderLayout(18, 0));
        JPanel face = new JPanel(new GridBagLayout()); face.setOpaque(false); face.add(avatar(info.fullName(), 58));
        card.add(face, BorderLayout.WEST);
        JPanel text = column();
        JLabel name = label(info.fullName(), 20, true, INK); name.setToolTipText(info.fullName());
        stretchRow(text, name, 350, 28);
        JLabel username = label("@" + info.username(), 12, false, MUTED); username.setToolTipText(username.getText());
        stretchRow(text, username, 350, 24);
        stretchRow(text, label("ID: " + info.id() + " · Tham gia " + (info.createdAt() == null ? "—" : info.createdAt().format(DATE)), 11, false, MUTED), 350, 18);
        card.add(text);
        RoundedPanel badge = new RoundedPanel(info.status() == AccountStatus.LOCKED ? new Color(0xFEF4F3) : new Color(0xEFF8F2), 30);
        badge.setPreferredSize(new Dimension(138, 30)); badge.setLayout(new GridBagLayout());
        badge.add(label(info.status() == AccountStatus.LOCKED ? "Đã bị khóa" : "Đang hoạt động", 11, true,
                info.status() == AccountStatus.LOCKED ? AuthUi.ERROR : GREEN));
        JPanel status = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 6)); status.setOpaque(false); status.add(badge);
        card.add(status, BorderLayout.EAST); return card;
    }

    static JPanel alert(String[] lines, boolean warning, boolean success) {
        Color color = success ? GREEN : warning ? LINK : AuthUi.ERROR;
        RoundedPanel alert = new RoundedPanel(success ? new Color(0xEFF8F2) : warning ? new Color(0xFCF0E7) : new Color(0xFEF4F3), 16);
        alert.setLayout(new BorderLayout(10, 0)); alert.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        alert.add(new JLabel(new LoginIcon(success ? LoginIcon.Kind.CHECK : LoginIcon.Kind.WARNING, 18, color)), BorderLayout.WEST);
        JPanel text = new JPanel(new GridLayout(lines.length, 1)); text.setOpaque(false);
        for (String line : lines) text.add(label(line, 11, false, color)); alert.add(text);
        alert.getAccessibleContext().setAccessibleName(String.join(" ", lines)); return alert;
    }

    static JPanel input(JTextField text, String name, String placeholder, LoginIcon.Kind icon, JButton trailing, boolean readOnly) {
        text.setName(name); text.setFont(AppFont.regular(13)); text.setForeground(INK); text.setDisabledTextColor(INK);
        text.setCaretColor(INK); text.setEditable(!readOnly); text.setOpaque(false); text.setBorder(BorderFactory.createEmptyBorder());
        text.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        text.putClientProperty(FlatClientProperties.STYLE, "placeholderForeground: #A18F84");
        JPanel shell = new JPanel(new BorderLayout(10, 0)); shell.setBackground(readOnly ? READ_ONLY : Color.WHITE);
        shell.setBorder(new FieldBorder(LINE));
        if (icon != null) shell.add(new JLabel(new LoginIcon(icon, 18, MUTED)), BorderLayout.WEST);
        shell.add(text);
        if (trailing != null) shell.add(trailing, BorderLayout.EAST);
        if (text instanceof JPasswordField password) {
            password.setEchoChar('\u2022');
            trailing.setText(""); trailing.setPreferredSize(new Dimension(24, 32)); trailing.setBorder(BorderFactory.createEmptyBorder());
            trailing.setContentAreaFilled(false); trailing.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            eye(trailing, false);
            trailing.addActionListener(e -> {
                int caret = password.getCaretPosition(); boolean visible = password.getEchoChar() != 0;
                password.setEchoChar(visible ? (char) 0 : '\u2022'); eye(trailing, visible);
                password.requestFocusInWindow(); password.setCaretPosition(caret);
            });
        }
        return shell;
    }

    private static void eye(JButton button, boolean visible) {
        button.setIcon(new LoginIcon(visible ? LoginIcon.Kind.EYE_OFF : LoginIcon.Kind.EYE, 18, MUTED));
        button.setToolTipText(visible ? "Ẩn mật khẩu" : "Hiện mật khẩu");
        button.getAccessibleContext().setAccessibleName(button.getToolTipText());
    }

    static void group(JPanel target, String title, JComponent field, String error, int width, boolean helper) {
        JPanel column = column(); JLabel caption = label(title, 12, true, INK);
        caption.setLabelFor(field); field.getAccessibleContext().setAccessibleName(title.replace(" *", ""));
        stretchRow(column, caption, width, 18); column.add(Box.createVerticalStrut(10)); stretchRow(column, field, width, 44);
        if (helper) stretchRow(column, label(error == null ? "" : error, 11, false, AuthUi.ERROR), width, 18);
        target.add(column);
    }

    static JPanel pair(String titleLeft, JComponent left, String errorLeft, String titleRight, JComponent right, String errorRight, boolean helper) {
        JPanel pair = new JPanel(new GridLayout(1, 2, 24, 0)); pair.setOpaque(false);
        group(pair, titleLeft, left, errorLeft, 320, helper); group(pair, titleRight, right, errorRight, 320, helper); return pair;
    }

    static JButton outline(String text, String name, Runnable action) {
        JButton button = new JButton(text); button.setName(name); button.setFont(AppFont.bold(13));
        button.setForeground(INK); button.setBackground(Color.WHITE); button.setBorder(new FieldBorder(LINE));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); button.addActionListener(e -> action.run()); return button;
    }

    static PeachButton primary(String text, String name, Runnable action) {
        PeachButton button = new PeachButton(); button.setText(text); button.setName(name); button.addActionListener(e -> action.run()); return button;
    }

    static JPanel actions(JComponent left, JComponent right) {
        JPanel row = new JPanel(new BorderLayout()); row.setOpaque(false);
        left.setPreferredSize(new Dimension(232, 44)); right.setPreferredSize(new Dimension(232, 44));
        row.add(left, BorderLayout.WEST); row.add(right, BorderLayout.EAST); return row;
    }
}
