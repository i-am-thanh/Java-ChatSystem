package vn.chat.admin.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import vn.chat.common.ui.AppFont;
import java.awt.geom.*;

/** Khung cửa sổ Admin theo cùng màu, kích thước và icon thanh tiêu đề User. */
public final class AdminWindowChrome {
    private AdminWindowChrome() { }

    public static Icon chatIcon(int size, Color color) {
        return new WindowIcon(WindowIcon.Kind.CHAT, size, color);
    }

    public static Rectangle workArea(JFrame frame) {
        GraphicsConfiguration config = frame.getGraphicsConfiguration();
        Rectangle bounds = config.getBounds(); Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(config);
        return new Rectangle(bounds.x + insets.left, bounds.y + insets.top,
                bounds.width - insets.left - insets.right, bounds.height - insets.top - insets.bottom);
    }

    /** Chỉ thu kích thước cửa sổ thường theo vùng làm việc, giữ UI scale của hệ điều hành. */
    public static void fitToWorkArea(JFrame frame) {
        Rectangle area = workArea(frame);
        int width = Math.min(frame.getWidth(), area.width - 24), height = Math.min(frame.getHeight(), area.height - 24);
        Dimension minimum = frame.getMinimumSize();
        frame.setMinimumSize(new Dimension(Math.min(minimum.width, width), Math.min(minimum.height, height)));
        frame.setBounds(area.x + (area.width - width) / 2, area.y + (area.height - height) / 2, width, height);
    }

    public static void install(JFrame frame) {
        frame.setUndecorated(true);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setName("chatMeTitleBar"); bar.setBackground(Color.WHITE);
        bar.setPreferredSize(new Dimension(0, 44));
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
        JLabel title = label("ChatMe", 13, true, INK);
        title.setIcon(new WindowIcon(WindowIcon.Kind.CHAT, 18, INK)); title.setIconTextGap(9);
        title.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0)); bar.add(title);
        Runnable close = () -> frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
        Runnable maximize = () -> frame.setExtendedState((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0
                ? JFrame.MAXIMIZED_BOTH : JFrame.NORMAL);
        JPanel actions = new JPanel(new GridLayout(1, 3)); actions.setOpaque(false);
        actions.add(windowButton("windowMinimize", "Thu nhỏ", WindowIcon.Kind.MINIMIZE,
                () -> frame.setExtendedState(frame.getExtendedState() | JFrame.ICONIFIED)));
        actions.add(windowButton("windowMaximize", "Phóng to / Khôi phục", WindowIcon.Kind.MAXIMIZE, maximize));
        actions.add(windowButton("windowClose", "Đóng", WindowIcon.Kind.CLOSE, close));
        bar.add(actions, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point offset;
            @Override public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) offset = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), bar);
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (offset != null && (frame.getExtendedState() & (JFrame.MAXIMIZED_BOTH | JFrame.ICONIFIED)) == 0)
                    frame.setLocation(e.getXOnScreen() - offset.x, e.getYOnScreen() - offset.y);
            }
            @Override public void mouseReleased(MouseEvent e) { offset = null; }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) maximize.run();
            }
        };
        bar.addMouseListener(drag); bar.addMouseMotionListener(drag);
        title.addMouseListener(drag); title.addMouseMotionListener(drag);
        frame.add(bar, BorderLayout.NORTH);
        frame.setGlassPane(new ResizeOverlay(frame)); frame.getGlassPane().setVisible(true);
        frame.getRootPane().registerKeyboardAction(e -> close.run(), KeyStroke.getKeyStroke(KeyEvent.VK_F4,
                InputEvent.ALT_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private static JButton windowButton(String name, String description, WindowIcon.Kind icon, Runnable action) {
        JButton button = new JButton(new WindowIcon(icon, 18, MUTED));
        button.setName(name); button.setPreferredSize(new Dimension(44, 43));
        button.setBorder(BorderFactory.createEmptyBorder()); button.setContentAreaFilled(false); button.setFocusable(false);
        button.setToolTipText(description); button.getAccessibleContext().setAccessibleName(description);
        button.addActionListener(e -> action.run()); return button;
    }
    private static final Color LINE = new Color(0xE9DCD4);
    private static final Color INK = new Color(0x332821);
    private static final Color MUTED = new Color(0x826F65);

    private static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(bold ? AppFont.bold(size) : AppFont.regular(size));
        label.setForeground(color);
        return label;
    }

    private static final class WindowIcon implements Icon {
        enum Kind { CHAT, MINIMIZE, MAXIMIZE, CLOSE }
        private final Kind kind;
        private final int size;
        private final Color color;
        WindowIcon(Kind kind, int size, Color color) {
            this.kind = kind; this.size = size; this.color = color;
        }
        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }
        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.translate(x, y); g.scale(size / 24.0, size / 24.0);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                switch (kind) {
                    case CHAT -> {
                        Path2D path = new Path2D.Double();
                        path.moveTo(3, 4); path.lineTo(21, 4); path.lineTo(21, 17);
                        path.lineTo(10, 17); path.lineTo(5, 22); path.lineTo(5, 17);
                        path.lineTo(3, 17); path.closePath(); g.draw(path);
                    }
                    case MINIMIZE -> g.draw(new Line2D.Double(5, 12, 19, 12));
                    case MAXIMIZE -> g.draw(new Rectangle2D.Double(6, 6, 12, 12));
                    case CLOSE -> {
                        g.draw(new Line2D.Double(6, 6, 18, 18));
                        g.draw(new Line2D.Double(18, 6, 6, 18));
                    }
                }
            } finally { g.dispose(); }
        }
    }
private static final class ResizeOverlay extends JComponent {
    private static final int EDGE = 5;
    private final Window window;

    ResizeOverlay(Window window) {
        this.window = window;
        setOpaque(false);
        MouseAdapter handler = new MouseAdapter() {
            private Point start;
            private Rectangle bounds;
            private int edges;

            @Override public void mouseMoved(MouseEvent e) {
                int hit = edgesAt(e.getX(), e.getY());
                int cursor = switch (hit) {
                    case 1 -> Cursor.W_RESIZE_CURSOR;
                    case 2 -> Cursor.E_RESIZE_CURSOR;
                    case 4 -> Cursor.N_RESIZE_CURSOR;
                    case 8 -> Cursor.S_RESIZE_CURSOR;
                    case 5 -> Cursor.NW_RESIZE_CURSOR;
                    case 6 -> Cursor.NE_RESIZE_CURSOR;
                    case 9 -> Cursor.SW_RESIZE_CURSOR;
                    case 10 -> Cursor.SE_RESIZE_CURSOR;
                    default -> Cursor.DEFAULT_CURSOR;
                };
                setCursor(Cursor.getPredefinedCursor(cursor));
            }

            @Override public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                edges = edgesAt(e.getX(), e.getY());
                start = e.getLocationOnScreen();
                bounds = window.getBounds();
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (start == null || edges == 0) return;
                int dx = e.getXOnScreen() - start.x;
                int dy = e.getYOnScreen() - start.y;
                Dimension min = window.getMinimumSize();
                Rectangle next = new Rectangle(bounds);
                if ((edges & 1) != 0) {
                    int width = Math.max(min.width, bounds.width - dx);
                    next.x = bounds.x + bounds.width - width;
                    next.width = width;
                }
                if ((edges & 2) != 0) next.width = Math.max(min.width, bounds.width + dx);
                if ((edges & 4) != 0) {
                    int height = Math.max(min.height, bounds.height - dy);
                    next.y = bounds.y + bounds.height - height;
                    next.height = height;
                }
                if ((edges & 8) != 0) next.height = Math.max(min.height, bounds.height + dy);
                window.setBounds(next);
                window.validate();
            }

            @Override public void mouseReleased(MouseEvent e) { start = null; }
        };
        addMouseListener(handler);
        addMouseMotionListener(handler);
    }

    private int edgesAt(int x, int y) {
        return (x < EDGE ? 1 : x >= getWidth() - EDGE ? 2 : 0)
                | (y < EDGE ? 4 : y >= getHeight() - EDGE ? 8 : 0);
    }

    @Override public boolean contains(int x, int y) {
        boolean maximized = window instanceof JFrame frame
                && (frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0;
        if (window instanceof RootPaneContainer container) {
            maximized |= Boolean.TRUE.equals(container.getRootPane().getClientProperty("auth.maximized"));
        }
        return !maximized && edgesAt(x, y) != 0;
    }
}

}
