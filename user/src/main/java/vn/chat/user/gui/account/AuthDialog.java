package vn.chat.user.gui.account;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import static vn.chat.user.gui.account.AuthUi.*;

/** Khung dialog tài khoản U02/U03/U04: thanh tiêu đề, kéo cửa sổ, phóng to và đổi kích thước. */
abstract class AuthDialog extends JDialog {
    private Rectangle restoreBounds;

    AuthDialog(JFrame parent, String screenName) {
        super(parent, "ChatMe", true);
        setIconImages(vn.chat.common.ui.ChatMeWindowIcon.images());
        setName(screenName); setUndecorated(true); setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1024, 720); setMinimumSize(new Dimension(860, 480)); setLocationRelativeTo(parent);
        setLayout(new BorderLayout()); add(titleBar(), BorderLayout.NORTH);
        setGlassPane(new LoginResizeOverlay(this)); getGlassPane().setVisible(true);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_F4,
                InputEvent.ALT_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private JPanel titleBar() {
        JPanel bar = new JPanel(new BorderLayout()); bar.setBackground(Color.WHITE); bar.setPreferredSize(new Dimension(0, 44));
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
        JLabel title = label("ChatMe", 13, true, INK); title.setIcon(new LoginIcon(LoginIcon.Kind.CHAT, 18, INK));
        title.setIconTextGap(9); title.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0)); bar.add(title);
        JPanel actions = new JPanel(new GridLayout(1, 3)); actions.setOpaque(false);
        actions.add(windowButton("Thu nhỏ", LoginIcon.Kind.MINIMIZE, () -> {
            if (getOwner() instanceof JFrame frame) frame.setExtendedState(frame.getExtendedState() | JFrame.ICONIFIED);
        }));
        actions.add(windowButton("Phóng to / Khôi phục", LoginIcon.Kind.MAXIMIZE, this::toggleMaximized));
        actions.add(windowButton("Đóng", LoginIcon.Kind.CLOSE, this::dispose)); bar.add(actions, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point offset;
            @Override public void mousePressed(MouseEvent e) { offset = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), bar); }
            @Override public void mouseDragged(MouseEvent e) {
                if (offset != null && restoreBounds == null) setLocation(e.getXOnScreen() - offset.x, e.getYOnScreen() - offset.y);
            }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) toggleMaximized();
            }
        };
        bar.addMouseListener(drag); bar.addMouseMotionListener(drag);
        title.addMouseListener(drag); title.addMouseMotionListener(drag); return bar;
    }

    private JButton windowButton(String name, LoginIcon.Kind icon, Runnable action) {
        JButton button = new JButton(new LoginIcon(icon, 18, MUTED)); button.setPreferredSize(new Dimension(44, 43));
        button.setBorder(BorderFactory.createEmptyBorder()); button.setContentAreaFilled(false); button.setFocusable(false);
        button.setToolTipText(name); button.getAccessibleContext().setAccessibleName(name);
        button.addActionListener(e -> action.run()); return button;
    }

    private void toggleMaximized() {
        if (restoreBounds == null) {
            restoreBounds = getBounds(); Rectangle area = getGraphicsConfiguration().getBounds();
            Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
            setBounds(area.x + insets.left, area.y + insets.top, area.width - insets.left - insets.right, area.height - insets.top - insets.bottom);
        } else { setBounds(restoreBounds); restoreBounds = null; }
        getRootPane().putClientProperty("auth.maximized", restoreBounds != null);
    }
}
