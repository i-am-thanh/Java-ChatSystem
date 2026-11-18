package vn.chat.user.gui.account;

import vn.chat.common.ui.AppFont;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;

/** Thành phần hình ảnh dùng chung U01/U02, không thay đổi theme của các module khác. */
final class AuthUi {
    private AuthUi() { }
    static void row(JPanel panel, JComponent component, int width, int height) {
        Dimension size = new Dimension(width, height);
        component.setMinimumSize(size);
        component.setPreferredSize(size);
        component.setMaximumSize(size);
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(component);
    }

    static JPanel columns(JComponent left, JComponent right, double ratio) {
        JPanel panel = new JPanel(new GridBagLayout());
        left.setPreferredSize(new Dimension(0, 0)); right.setPreferredSize(new Dimension(0, 0));
        GridBagConstraints c = new GridBagConstraints(); c.fill = GridBagConstraints.BOTH; c.weighty = 1;
        c.weightx = ratio; panel.add(left, c); c.gridx = 1; c.weightx = 1 - ratio; panel.add(right, c); return panel;
    }

    static JPanel column() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    static JPanel centered(JComponent component) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        panel.setOpaque(false);
        panel.add(component);
        return panel;
    }

    /** Nội dung neo phía trên, có cuộn dọc khi cửa sổ thấp. */
    static JScrollPane scroll(JComponent content, int top, int side) {
        return scroll(content, top, side, true);
    }

    static JScrollPane scroll(JComponent content, int top, int side, boolean center) {
        ScrollContent viewport = new ScrollContent(!center);
        viewport.setBorder(BorderFactory.createEmptyBorder(top, side, 6, side));
        GridBagConstraints c = new GridBagConstraints();
        c.weightx = 1; c.weighty = 1;
        c.anchor = center ? GridBagConstraints.NORTH : GridBagConstraints.NORTHWEST;
        viewport.add(content, c);
        JScrollPane scroll = new JScrollPane(viewport, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                center ? JScrollPane.HORIZONTAL_SCROLLBAR_NEVER : JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    private static final class ScrollContent extends JPanel implements Scrollable {
        private final boolean horizontal;
        ScrollContent(boolean horizontal) {
            super(new GridBagLayout()); this.horizontal = horizontal; setBackground(Color.WHITE);
        }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(20, r.height - 40); }
        @Override public boolean getScrollableTracksViewportWidth() {
            return !horizontal || getParent() != null && getParent().getWidth() >= getPreferredSize().width;
        }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
        }
    }
    static final Color PEACH = new Color(0xEDB48C);
    static final Color BUTTON = new Color(0xEFB28B);
    static final Color INK = new Color(0x332821);
    static final Color MUTED = new Color(0x826F65);
    static final Color LINK = new Color(0xA64418);
    static final Color LINE = new Color(0xE9DCD4);
    static final Color ERROR = new Color(0xD91D12);
    static JPanel brandPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(PEACH);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(46, 44, 24, 24));
        JPanel logo = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        logo.setOpaque(false);
        RoundedPanel mark = new RoundedPanel(Color.WHITE, 32);
        mark.setLayout(new GridBagLayout());
        mark.setPreferredSize(new Dimension(48, 48));
        mark.add(new JLabel(new LoginIcon(LoginIcon.Kind.CHAT, 25, LINK)));
        logo.add(mark);
        logo.add(Box.createHorizontalStrut(14));
        logo.add(label("ChatMe", 28, true, INK));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);
        logo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        panel.add(logo);
        panel.add(Box.createVerticalStrut(56));
        panel.add(brandLine("Gần nhau hơn,", 32, true, 47));
        panel.add(brandLine("qua từng tin nhắn.", 32, true, 47));
        panel.add(Box.createVerticalStrut(20));
        panel.add(brandLine("Một lời chào nhỏ,", 15, false, 25));
        panel.add(brandLine("mở ra những kết nối lớn.", 15, false, 25));
        panel.add(Box.createVerticalGlue());
        return panel;
    }

    private static JLabel brandLine(String text, int size, boolean bold, int height) {
        JLabel label = label(text, size, bold, INK);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        label.setPreferredSize(new Dimension(300, height));
        return label;
    }

    static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size));
        label.setForeground(color);
        return label;
    }

    static JButton linkButton(String text) {
        JButton button = new JButton(text);
        button.setFont(AppFont.bold(12));
        button.setForeground(LINK);
        button.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 2));
        button.setContentAreaFilled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static class RoundedPanel extends JPanel {
        private final Color fill;
        private final int arc;
        RoundedPanel(Color fill, int arc) { this.fill = fill; this.arc = arc; setOpaque(false); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    static final class FieldBorder extends AbstractBorder {
        private final Color color;
        FieldBorder(Color color) { this.color = color; }
        @Override public Insets getBorderInsets(Component c) { return new Insets(1, 13, 1, 13); }
        @Override public Insets getBorderInsets(Component c, Insets insets) {
            insets.set(1, 13, 1, 13); return insets;
        }
        @Override public void paintBorder(Component c, Graphics graphics, int x, int y, int w, int h) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.drawRoundRect(x, y, w - 1, h - 1, 16, 16);
            g.dispose();
        }
    }

    static final class PeachButton extends JButton {
        PeachButton() {
            setFont(AppFont.bold(13));
            setForeground(INK);
            setBorder(BorderFactory.createEmptyBorder());
            setContentAreaFilled(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(!isEnabled() ? new Color(0xF2CFB6)
                    : getModel().isPressed() ? PEACH.darker()
                    : getModel().isRollover() ? new Color(0xE9A67B) : BUTTON);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
            if (hasFocus() && isEnabled()) {
                g.setColor(LINK);
                g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 7, 7);
            }
            g.setFont(getFont()); g.setColor(INK);
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - metrics.stringWidth(getText())) / 2,
                    (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
            if (getIcon() != null) getIcon().paintIcon(this, g, 24, (getHeight() - 20) / 2);
            g.dispose();
        }
    }

    static final class ChibiPanel extends JPanel {
        private final BufferedImage image;
        private final boolean compact;
        ChibiPanel() { this(248, 124); }
        ChibiPanel(int width, int height) { this(width, height, false); }
        ChibiPanel(int width, int height, boolean compact) {
            this.compact = compact;
            setOpaque(false);
            setPreferredSize(new Dimension(width, height));
            URL resource = AuthUi.class.getResource("/vn/chat/user/images/chatme-chibi.png");
            if (resource == null) throw new IllegalStateException("Thiếu tài nguyên ảnh chibi ChatMe.");
            try { image = ImageIO.read(resource); }
            catch (IOException e) { throw new IllegalStateException("Không đọc được ảnh chibi ChatMe.", e); }
            getAccessibleContext().setAccessibleName("Hai người đang trò chuyện");
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int height = compact ? getHeight() * 9 / 8 : getWidth() * image.getHeight() / image.getWidth();
            g.drawImage(image, 0, 0, getWidth(), height, null);
            g.dispose();
        }
    }

}
