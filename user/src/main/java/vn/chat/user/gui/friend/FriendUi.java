package vn.chat.user.gui.friend;

import vn.chat.common.ui.AppFont;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;
import javax.imageio.ImageIO;

/** Thành phần riêng TV1 cho U05–U07; icon vector, bố cục do LayoutManager quản lý. */
public final class FriendUi {
    static final Color PEACH = new Color(0xEDB48C), PRIMARY = new Color(0xEFB28B), INK = new Color(0x332821),
            MUTED = new Color(0x826F65), LINK = new Color(0xA64418), LINE = new Color(0xE9DCD4),
            SOFT = new Color(0xFFFCFA), GREEN = new Color(0x24704D), RED = new Color(0xD91D12);
    public enum Kind { CHAT, USERS, MAIL, ADD, BLOCK, SEARCH, CLOSE, REFRESH, MORE, DOWN, WARNING, CHECK, USER }
    private FriendUi() { }
    static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text); label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size)); label.setForeground(color);
        return label;
    }
    static JPanel column() { JPanel panel = new JPanel(); panel.setOpaque(false); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); return panel; }
    static void row(JPanel parent, JComponent child, int height) {
        child.setAlignmentX(Component.LEFT_ALIGNMENT); child.setPreferredSize(new Dimension(1, height));
        child.setMinimumSize(new Dimension(0, height)); child.setMaximumSize(new Dimension(Integer.MAX_VALUE, height)); parent.add(child);
    }
    static JButton button(String text, String name, boolean primary, Runnable action) {
        JButton button = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                if (Boolean.TRUE.equals(getClientProperty("friend.borderless"))) { super.paintComponent(graphics); return; }
                Graphics2D g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(primary ? (isEnabled() ? PRIMARY : new Color(0xF3D0B8)) : (getModel().isRollover() ? new Color(0xFCF0E7) : Color.WHITE));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                if (!primary) { g.setColor(LINE); g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 14, 14); }
                g.dispose(); super.paintComponent(graphics);
            }
        };
        button.setName(name); button.setFont(AppFont.bold(12)); button.setForeground(primary ? INK : LINK);
        button.setContentAreaFilled(false); button.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); button.setToolTipText(text.isEmpty() ? name : text);
        button.addActionListener(e -> action.run()); return button;
    }
    static class Card extends JPanel {
        Color fill, line = LINE;
        int arc;
        Card(Color fill, int arc) { this.fill = fill; this.arc = arc; setOpaque(false); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill); g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            if (line != null) { g.setColor(line); g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, arc, arc); }
            g.dispose(); super.paintComponent(graphics);
        }
    }
    static JComponent avatar(String name, int size, int index) {
        Color[] colors = {new Color(0xFBE0CE), new Color(0xE5E9EE), new Color(0xECE7F5), new Color(0xE5EEE8), new Color(0xF2E4EA), new Color(0xF5E6D6)};
        Card circle = new Card(colors[Math.floorMod(index, colors.length)], size); circle.line = null;
        circle.setLayout(new GridBagLayout()); circle.setPreferredSize(new Dimension(size, size));
        String safe = name == null || name.isBlank() ? "?" : name.trim(); String[] words = safe.split("\\s+");
        int first = words.length > 2 && "Minh".equalsIgnoreCase(words[1]) ? 1 : 0;
        String initials = words[first].substring(0, 1) + (words.length > 1 ? words[words.length-1].substring(0, 1) : "");
        circle.add(label(initials.toUpperCase(java.util.Locale.ROOT), size < 40 ? 11 : 12, true, LINK)); return circle;
    }
    public static Icon icon(Kind kind, int size, Color color) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create(); g.translate(x, y); g.scale(size/24.0, size/24.0);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color); g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                switch (kind) {
                    case CHAT -> { g.drawRect(3, 4, 18, 13); g.drawLine(7,17,7,22); g.drawLine(7,22,12,17); }
                    case SEARCH -> { g.drawOval(3,3,13,13); g.drawLine(15,15,21,21); }
                    case BLOCK -> { g.drawOval(3,3,18,18); g.drawLine(6,18,18,6); }
                    case CLOSE -> { g.drawLine(6,6,18,18); g.drawLine(18,6,6,18); }
                    case DOWN -> { g.drawLine(6,9,12,15); g.drawLine(12,15,18,9); }
                    case CHECK -> { g.drawLine(4,12,9,17); g.drawLine(9,17,20,6); }
                    case MORE -> { for (int yy : new int[]{5,12,19}) g.fillOval(11,yy,2,2); }
                    case MAIL -> { g.drawRect(3,5,18,14); g.drawLine(3,5,12,13); g.drawLine(12,13,21,5); }
                    case REFRESH -> { g.draw(new Arc2D.Double(4,4,16,16,35,300,Arc2D.OPEN)); g.drawLine(20,3,20,9); g.drawLine(20,9,14,9); }
                    case WARNING -> { Path2D p = new Path2D.Double(); p.moveTo(12,2); p.lineTo(23,22); p.lineTo(1,22); p.closePath(); g.draw(p); g.drawLine(12,8,12,14); g.fillOval(11,17,2,2); }
                    case USERS, ADD, USER -> {
                        g.drawOval(6,2,7,7); g.draw(new Arc2D.Double(2,11,15,17,0,180,Arc2D.OPEN));
                        if (kind == Kind.ADD) { g.drawLine(19,7,19,15); g.drawLine(15,11,23,11); }
                        if (kind == Kind.USERS) { g.draw(new Arc2D.Double(13,3,7,7,-75,200,Arc2D.OPEN)); g.draw(new Arc2D.Double(14,12,9,15,-5,100,Arc2D.OPEN)); }
                    }
                }
                g.dispose();
            }
        };
    }
    public static Icon chibi() {
        try {
            var image = ImageIO.read(FriendUi.class.getResource("/vn/chat/user/images/chatme-chibi.png"));
            // Vẽ toàn bộ ảnh gốc, giữ tỉ lệ và căn giữa để không xén nhân vật.
            // Nội suy trực tiếp từ ảnh độ phân giải cao giữ nét ở các UI scale.
            return new Icon() {
                public int getIconWidth() { return 60; }
                public int getIconHeight() { return 56; }
                public void paintIcon(Component c, Graphics graphics, int x, int y) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    double scale = Math.min(getIconWidth() / (double) image.getWidth(),
                            getIconHeight() / (double) image.getHeight());
                    AffineTransform transform = AffineTransform.getTranslateInstance(
                            x + (getIconWidth() - image.getWidth() * scale) / 2,
                            y + (getIconHeight() - image.getHeight() * scale) / 2);
                    transform.scale(scale, scale);
                    g.drawImage(image, transform, null);
                    g.dispose();
                }
            };
        } catch (java.io.IOException ex) { throw new IllegalStateException("Không đọc được ảnh ChatMe", ex); }
    }
    static Icon onlineDot() {
        return new Icon() {
            public int getIconWidth(){return 8;}
            public int getIconHeight(){return 8;}
            public void paintIcon(Component c,Graphics g,int x,int y){g.setColor(GREEN);g.fillOval(x+1,y+1,6,6);}
        };
    }
}
