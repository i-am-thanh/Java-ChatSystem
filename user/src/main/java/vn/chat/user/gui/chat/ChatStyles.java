package vn.chat.user.gui.chat;

import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;

/** Màu và thành phần Swing dùng chung trong khung chat U09/U11. */
public final class ChatStyles {
    public static final Color WHITE = Color.WHITE;
    public static final Color CANVAS = new Color(0xFFFCFA);
    public static final Color PEACH = new Color(0xEDB48C);
    public static final Color SOFT = new Color(0xFCF0E6);
    public static final Color TEXT = new Color(0x30251F);
    public static final Color MUTED = new Color(0x76665D);
    public static final Color ACCENT = new Color(0x93451F);
    public static final Color LINE = new Color(0xE7DED8);
    public static final Color GREEN = new Color(0x24704D);
    public static final Color ERROR = new Color(0xB42318);

    private ChatStyles() {}

    public static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size));
        label.setForeground(color);
        return label;
    }

    public static JButton button(String text, boolean primary) {
        JButton button = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color disabledFill = getClientProperty("chat.disabledFill") instanceof Color color ? color : new Color(0xF4E7DD);
                Color fill = isEnabled() ? getBackground() : disabledFill;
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

    public static JButton iconButton(String asset, int width, int height, String title, Color background) {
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

    public static JButton link(String text) {
        JButton button = button(text, false);
        button.setContentAreaFilled(false);
        button.putClientProperty("chat.flat", true);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setBorderPainted(false);
        button.setMargin(new Insets(2, 0, 2, 0));
        button.setFont(AppFont.small());
        return button;
    }

    public static void styleSearchField(JTextField field) {
        field.putClientProperty("JTextField.leadingIcon", UserDesignAssets.icon("search"));
        field.putClientProperty("FlatLaf.style", "arc: 8; focusWidth: 0; borderColor: #E7DED8; focusedBorderColor: #93451F");
        field.setBackground(WHITE);
        field.setForeground(TEXT);
    }

    public static JPanel panel(LayoutManager layout, Color background) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(background);
        return panel;
    }

    /** Menu U09/U11: hàng cao 42px, nền trắng, viền tròn và màu chọn theo SVG. */
    public static JPopupMenu groupPopup() {
        JPopupMenu menu = new JPopupMenu() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(WHITE);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g.dispose();
            }
        };
        menu.setOpaque(false);
        menu.setBackground(WHITE);
        menu.setBorder(new javax.swing.border.AbstractBorder() {
            @Override public Insets getBorderInsets(Component component) { return new Insets(6, 4, 6, 4); }
            @Override public Insets getBorderInsets(Component component, Insets insets) {
                insets.set(6, 4, 6, 4); return insets;
            }
            @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(LINE); g.drawRoundRect(x, y, width - 1, height - 1, 20, 20); g.dispose();
            }
        });
        return menu;
    }

    public static JMenuItem groupMenuItem(JPopupMenu menu, String title, String asset, boolean danger, Runnable action) {
        JMenuItem item = new JMenuItem(title) {
            @Override public Dimension getPreferredSize() {
                int minimumWidth = menu.getClientProperty("chat.menuWidth") instanceof Integer width ? width : 264;
                return new Dimension(Math.max(minimumWidth, getFontMetrics(getFont()).stringWidth(getText()) + 82), 42);
            }
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (isEnabled() && (getModel().isArmed() || isSelected())) {
                    g.setColor(SOFT); g.fillRoundRect(2, 1, getWidth() - 4, getHeight() - 2, 12, 12);
                }
                if (getIcon() != null) getIcon().paintIcon(this, g, 14, (getHeight() - getIcon().getIconHeight()) / 2);
                g.setColor(isEnabled() ? getForeground() : MUTED);
                g.setFont(getFont());
                FontMetrics metrics = g.getFontMetrics();
                g.drawString(getText(), 46, (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                g.dispose();
            }
        };
        item.setFont(AppFont.bold(12)); item.setForeground(danger ? ERROR : TEXT);
        if (asset != null) item.setIcon(UserDesignAssets.icon(asset));
        item.setOpaque(false); item.setBorder(BorderFactory.createEmptyBorder());
        item.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        item.addActionListener(event -> action.run());
        menu.add(item);
        return item;
    }

    /** Căn phải với nút mở; giữ popup bên trong cửa sổ khi đổi kích thước. */
    public static void showGroupPopup(JPopupMenu menu, JComponent source) {
        Dimension size = menu.getPreferredSize();
        int x = source.getWidth() - size.width, y = source.getHeight() + 4;
        Window window = SwingUtilities.getWindowAncestor(source);
        if (window != null) {
            Point position = SwingUtilities.convertPoint(source, 0, 0, window);
            x = Math.max(12 - position.x, Math.min(x, window.getWidth() - position.x - size.width - 12));
            y = Math.max(12 - position.y, Math.min(y, window.getHeight() - position.y - size.height - 12));
        }
        menu.show(source, x, y);
    }

    public static JTextArea text(String value, Color foreground) {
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
        // Bỏ qua từ không bắt đầu bằng chữ cái/chữ số, ví dụ "(Trống)" trong "Hội Thảo Luận Mới (Trống)"
        java.util.List<String> words = new java.util.ArrayList<>();
        for (String word : name.trim().split("\\s+")) {
            if (!word.isEmpty() && Character.isLetterOrDigit(word.codePointAt(0))) words.add(word);
        }
        if (words.isEmpty()) return "?";
        String first = new String(Character.toChars(words.get(0).codePointAt(0)));
        String last = words.size() == 1 ? "" : new String(Character.toChars(words.get(words.size() - 1).codePointAt(0)));
        return (first + last).toUpperCase(java.util.Locale.ROOT);
    }

    public static final class Avatar extends JComponent {
        private final String initials;
        private final Color fill;
        private final boolean online;

        public Avatar(String name, int size, boolean group) {
            this(name,size,group,false);
        }
        public Avatar(String name, int size, boolean group, boolean online) {
            initials = initials(name);
            fill = group ? new Color(0xECE8F3) : new Color(0xF9E2D1);
            this.online = !group && online;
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
            if(online){int dot=Math.max(9,size/4);g.setColor(Color.WHITE);g.fillOval(size-dot-1,size-dot-1,dot+2,dot+2);g.setColor(GREEN);g.fillOval(size-dot,size-dot,dot,dot);}
            g.dispose();
        }
    }

    public static final class RoundedPanel extends JPanel {
        private Color fill;
        private final boolean outline;
        private final int arc;

        public RoundedPanel(LayoutManager layout, Color fill, boolean outline) {
            this(layout, fill, outline, 16);
        }

        public RoundedPanel(LayoutManager layout, Color fill, boolean outline, int arc) {
            super(layout);
            this.fill = fill;
            this.outline = outline;
            this.arc = arc;
            setOpaque(false);
        }

        public void setFill(Color color) { fill = color; repaint(); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            if (outline) {
                g.setColor(LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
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
