package vn.chat.user.gui.account;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Cho phép kéo cạnh cửa sổ U01/U02 khi dùng thanh tiêu đề theo bản thiết kế. */
final class LoginResizeOverlay extends JComponent {
    private static final int EDGE = 5;
    private final Window window;

    LoginResizeOverlay(Window window) {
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
