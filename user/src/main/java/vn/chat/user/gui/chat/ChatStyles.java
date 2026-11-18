package vn.chat.user.gui.chat;

import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;

/** Màu và thành phần Swing dùng riêng trong U09, không đổi theme của các màn khác. */
final class ChatStyles {
    static final Color WHITE = Color.WHITE;
    static final Color CANVAS = new Color(0xFFFCFA);
    static final Color PEACH = new Color(0xEDB48C);
    static final Color SOFT = new Color(0xFCF0E6);
    static final Color TEXT = new Color(0x30251F);
    static final Color MUTED = new Color(0x76665D);
    static final Color ACCENT = new Color(0x93451F);
    static final Color LINE = new Color(0xE7DED8);
    static final Color GREEN = new Color(0x24704D);
    static final Color ERROR = new Color(0xB42318);

    private ChatStyles() {}

    static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size));
        label.setForeground(color);
        return label;
    }

    static JButton button(String text, boolean primary) {
        JButton button = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = isEnabled() ? getBackground() : new Color(0xF4E7DD);
                if (getModel().isRollover() && isEnabled() && Color.WHITE.equals(fill)) fill = SOFT;
                g.setColor(fill);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                if (!Boolean.TRUE.equals(getClientProperty("chat.flat"))) {
                    g.setColor(LINE);
                    g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                }
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        button.setFont(AppFont.bodyBold());
        button.setForeground(primary ? TEXT : ACCENT);
        button.setBackground(primary ? PEACH : WHITE);
        button.setFocusPainted(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        button.setMargin(new Insets(8, 12, 8, 12));
        button.putClientProperty("JButton.buttonType", "roundRect");
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static JButton iconButton(String asset, int width, int height, String title, Color background) {
        JButton button = button("", false);
        button.setIcon(UserDesignAssets.icon(asset));
        button.setDisabledIcon(button.getIcon());
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setPreferredSize(new Dimension(width, height));
        button.setBackground(background);
        button.putClientProperty("chat.flat", true);
        button.setToolTipText(title);
        button.getAccessibleContext().setAccessibleName(title);
        return button;
    }

    static JButton link(String text) {
        JButton button = button(text, false);
        button.setContentAreaFilled(false);
        button.putClientProperty("chat.flat", true);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setBorderPainted(false);
        button.setMargin(new Insets(2, 0, 2, 0));
        button.setFont(AppFont.small());
        return button;
    }

    static void styleSearchField(JTextField field) {
        field.putClientProperty("JTextField.leadingIcon", UserDesignAssets.icon("search"));
        field.putClientProperty("FlatLaf.style", "arc: 8; focusWidth: 0; borderColor: #E7DED8; focusedBorderColor: #93451F");
        field.setBackground(WHITE);
        field.setForeground(TEXT);
    }

    static JPanel panel(LayoutManager layout, Color background) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(background);
        return panel;
    }

    static JTextArea text(String value, Color foreground) {
        JTextArea text = new JTextArea(value == null ? "" : value);
        text.setFont(AppFont.body());
        text.setForeground(foreground);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setOpaque(false);
        text.setFocusable(false);
        text.setBorder(null);
        return text;
    }

    static String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] words = name.trim().split("\\s+");
        String first = new String(Character.toChars(words[0].codePointAt(0)));
        String last = words.length == 1 ? "" : new String(Character.toChars(words[words.length - 1].codePointAt(0)));
        return (first + last).toUpperCase(java.util.Locale.ROOT);
    }

    static final class Avatar extends JComponent {
        private final String initials;
        private final Color fill;

        Avatar(String name, int size, boolean group) {
            initials = initials(name);
            fill = group ? new Color(0xECE8F3) : new Color(0xF9E2D1);
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(getPreferredSize());
            setMaximumSize(getPreferredSize());
            setToolTipText(name);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int size = Math.min(getWidth(), getHeight());
            g.setColor(fill);
            g.fillOval(0, 0, size, size);
            g.setColor(ACCENT);
            g.setFont(AppFont.bold(size >= 36 ? 12 : 10));
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(initials, (size - metrics.stringWidth(initials)) / 2,
                    (size - metrics.getHeight()) / 2 + metrics.getAscent());
            g.dispose();
        }
    }

    static final class RoundedPanel extends JPanel {
        private final Color fill;
        private final boolean outline;

        RoundedPanel(LayoutManager layout, Color fill, boolean outline) {
            super(layout);
            this.fill = fill;
            this.outline = outline;
            setOpaque(false);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            if (outline) {
                g.setColor(LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            }
            if (Boolean.TRUE.equals(getClientProperty("chat.selected"))) {
                g.setColor(PEACH);
                g.fillRoundRect(0, 8, 3, Math.max(0, getHeight() - 16), 3, 3);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
