package vn.chat.user.gui.account;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import static vn.chat.user.gui.account.AuthUi.*;

/** Thanh tiêu đề ChatMe cho JFrame chứa các màn đã đăng nhập. */
public final class ChatMeWindowChrome {
    private ChatMeWindowChrome() { }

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
        frame.setIconImages(vn.chat.common.ui.ChatMeWindowIcon.images());
        frame.setUndecorated(true);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setName("chatMeTitleBar"); bar.setBackground(Color.WHITE);
        bar.setPreferredSize(new Dimension(0, 44));
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
        JLabel title = label("ChatMe", 13, true, INK);
        title.setIcon(new LoginIcon(LoginIcon.Kind.CHAT, 18, INK)); title.setIconTextGap(9);
        title.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0)); bar.add(title);
        Runnable close = () -> frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
        Runnable maximize = () -> frame.setExtendedState((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0
                ? JFrame.MAXIMIZED_BOTH : JFrame.NORMAL);
        JPanel actions = new JPanel(new GridLayout(1, 3)); actions.setOpaque(false);
        actions.add(windowButton("windowMinimize", "Thu nhỏ", LoginIcon.Kind.MINIMIZE,
                () -> frame.setExtendedState(frame.getExtendedState() | JFrame.ICONIFIED)));
        actions.add(windowButton("windowMaximize", "Phóng to / Khôi phục", LoginIcon.Kind.MAXIMIZE, maximize));
        actions.add(windowButton("windowClose", "Đóng", LoginIcon.Kind.CLOSE, close));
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
        frame.setGlassPane(new LoginResizeOverlay(frame)); frame.getGlassPane().setVisible(true);
        frame.getRootPane().registerKeyboardAction(e -> close.run(), KeyStroke.getKeyStroke(KeyEvent.VK_F4,
                InputEvent.ALT_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private static JButton windowButton(String name, String description, LoginIcon.Kind icon, Runnable action) {
        JButton button = new JButton(new LoginIcon(icon, 18, MUTED));
        button.setName(name); button.setPreferredSize(new Dimension(44, 43));
        button.setBorder(BorderFactory.createEmptyBorder()); button.setContentAreaFilled(false); button.setFocusable(false);
        button.setToolTipText(description); button.getAccessibleContext().setAccessibleName(description);
        button.addActionListener(e -> action.run()); return button;
    }
}
