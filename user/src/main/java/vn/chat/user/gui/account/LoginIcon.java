package vn.chat.user.gui.account;

import javax.swing.Icon;
import java.awt.*;
import java.awt.geom.*;

/** Icon nét vẽ cho U01/U02/U03, không phụ thuộc font emoji của hệ điều hành. */
final class LoginIcon implements Icon {
    enum Kind { CHAT, USER, LOCK, EYE, EYE_OFF, WARNING, LOADING, MINIMIZE, MAXIMIZE, CLOSE,
        CALENDAR, CHEVRON, CHECK, SHIELD, ARROW_LEFT, MAIL, LOGOUT, ARROW_RIGHT }

    private final Kind kind;
    private final int size;
    private final Color color;

    LoginIcon(Kind kind, int size, Color color) {
        this.kind = kind;
        this.size = size;
        this.color = color;
    }

    @Override public int getIconWidth() { return size; }
    @Override public int getIconHeight() { return size; }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            g.scale(size / 24.0, size / 24.0);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (kind) {
                case ARROW_RIGHT -> {
                    g.draw(new Line2D.Double(3, 12, 20, 12)); g.draw(new Line2D.Double(20, 12, 13, 5)); g.draw(new Line2D.Double(20, 12, 13, 19));
                }
                case LOGOUT -> {
                    g.draw(new Line2D.Double(3, 3, 10, 3)); g.draw(new Line2D.Double(3, 3, 3, 21)); g.draw(new Line2D.Double(3, 21, 10, 21));
                    g.draw(new Line2D.Double(9, 12, 22, 12)); g.draw(new Line2D.Double(22, 12, 17, 7)); g.draw(new Line2D.Double(22, 12, 17, 17));
                }
                case MAIL -> {
                    g.draw(new Rectangle2D.Double(3, 5, 18, 14));
                    g.draw(new Line2D.Double(3, 5, 12, 12));
                    g.draw(new Line2D.Double(12, 12, 21, 5));
                }
                case CHAT -> {
                    Path2D path = new Path2D.Double();
                    path.moveTo(3, 4); path.lineTo(21, 4); path.lineTo(21, 17);
                    path.lineTo(10, 17); path.lineTo(5, 22); path.lineTo(5, 17);
                    path.lineTo(3, 17); path.closePath(); g.draw(path);
                }
                case USER -> {
                    g.draw(new Ellipse2D.Double(8.5, 3, 7, 8));
                    g.draw(new Arc2D.Double(4, 11, 16, 20, 0, 180, Arc2D.OPEN));
                }
                case LOCK -> {
                    g.draw(new RoundRectangle2D.Double(6.5, 10, 11, 11, 1, 1));
                    g.draw(new Arc2D.Double(8.5, 3, 7, 13, 0, 180, Arc2D.OPEN));
                    g.draw(new Line2D.Double(12, 14, 12, 17));
                }
                case EYE, EYE_OFF -> {
                    Path2D path = new Path2D.Double();
                    path.moveTo(2, 12); path.curveTo(7, 3, 17, 3, 22, 12);
                    path.curveTo(17, 21, 7, 21, 2, 12); g.draw(path);
                    g.draw(new Ellipse2D.Double(9, 9, 6, 6));
                    if (kind == Kind.EYE_OFF) g.draw(new Line2D.Double(3, 3, 21, 21));
                }
                case WARNING -> {
                    Path2D path = new Path2D.Double();
                    path.moveTo(12, 3); path.lineTo(22, 21); path.lineTo(2, 21);
                    path.closePath(); g.draw(path);
                    g.draw(new Line2D.Double(12, 9, 12, 14));
                    g.fill(new Ellipse2D.Double(11.2, 17, 1.6, 1.6));
                }
                case LOADING -> {
                    // Repaint bằng Swing Timer; không chặn EDT khi đang đăng nhập.
                    g.rotate((System.nanoTime() / 1_000_000L % 1000) * Math.PI / 500, 12, 12);
                    g.draw(new Arc2D.Double(3, 3, 18, 18, 30, 285, Arc2D.OPEN));
                }
                case MINIMIZE -> g.draw(new Line2D.Double(5, 12, 19, 12));
                case CALENDAR -> {
                    g.draw(new Rectangle2D.Double(4, 5, 16, 16));
                    g.draw(new Line2D.Double(4, 10, 20, 10));
                    g.draw(new Line2D.Double(8, 2, 8, 7));
                    g.draw(new Line2D.Double(16, 2, 16, 7));
                }
                case CHEVRON -> {
                    g.draw(new Line2D.Double(7, 10, 12, 15));
                    g.draw(new Line2D.Double(12, 15, 17, 10));
                }
                case CHECK -> {
                    Path2D path = new Path2D.Double();
                    path.moveTo(4, 12); path.lineTo(9, 17); path.lineTo(20, 5); g.draw(path);
                }
                case SHIELD -> {
                    Path2D path = new Path2D.Double();
                    path.moveTo(12, 2); path.lineTo(21, 6); path.lineTo(20, 14);
                    path.curveTo(18, 18, 15, 21, 12, 23);
                    path.curveTo(9, 21, 6, 18, 4, 14); path.lineTo(3, 6); path.closePath(); g.draw(path);
                    g.draw(new Line2D.Double(7, 11, 11, 15)); g.draw(new Line2D.Double(11, 15, 17, 8));
                }
                case ARROW_LEFT -> {
                    g.draw(new Line2D.Double(5, 12, 21, 12));
                    g.draw(new Line2D.Double(5, 12, 11, 6));
                    g.draw(new Line2D.Double(5, 12, 11, 18));
                }
                case MAXIMIZE -> g.draw(new Rectangle2D.Double(6, 6, 12, 12));
                case CLOSE -> {
                    g.draw(new Line2D.Double(6, 6, 18, 18));
                    g.draw(new Line2D.Double(18, 6, 6, 18));
                }
            }
        } finally {
            g.dispose();
        }
    }
}
