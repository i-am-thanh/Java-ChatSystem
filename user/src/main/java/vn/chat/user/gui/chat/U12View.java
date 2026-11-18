package vn.chat.user.gui.chat;

import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;

/** Thành phần trình bày chỉ dùng bởi hai dialog U12; không chứa xử lý dữ liệu. */
final class U12View {
    static final Color PLACEHOLDER = new Color(0xF7F4F1);
    static final Color ERROR_FILL = new Color(0xFEF3F2);

    private U12View() {}

    static void configure(JDialog dialog, JFrame parent, int width, int height, int offsetX, int offsetY) {
        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));
        dialog.setResizable(false);
        position(dialog, parent, width, height, offsetX, offsetY);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) { restoreOverlay(dialog); }
        });
    }

    /** Cài một lần cho mỗi lần mở modal; không dựa vào componentShown/componentHidden. */
    static void showOverlay(JDialog dialog) {
        JRootPane dialogRoot = dialog.getRootPane();
        if (dialogRoot == null || dialogRoot.getClientProperty("u12.overlay") != null) return;
        if (!(dialog.getOwner() instanceof RootPaneContainer owner)) return;
        JRootPane root = owner.getRootPane();
        Component oldGlass = root.getGlassPane();
        JComponent shade = new JComponent() {
            @Override protected void paintComponent(Graphics graphics) {
                graphics.setColor(new Color(48, 37, 31, 55));
                graphics.fillRect(0, 44, getWidth(), Math.max(0, getHeight() - 44));
            }
        };
        dialogRoot.putClientProperty("u12.overlay", new Overlay(root, oldGlass, oldGlass.isVisible(), shade));
        root.setGlassPane(shade); shade.setVisible(true);
    }

    /** Gỡ đồng bộ, gọi được nhiều lần an toàn từ X/Hủy/Esc/dispose và finally của modal. */
    static void restoreOverlay(JDialog dialog) {
        JRootPane dialogRoot = dialog.getRootPane();
        if (dialogRoot == null || !(dialogRoot.getClientProperty("u12.overlay") instanceof Overlay state)) return;
        dialogRoot.putClientProperty("u12.overlay", null);
        state.shade().setVisible(false);
        if (state.root().getGlassPane() == state.shade()) {
            state.root().setGlassPane(state.previous());
            state.previous().setVisible(state.previousVisible());
            state.root().revalidate(); state.root().repaint();
        }
    }

    private record Overlay(JRootPane root, Component previous, boolean previousVisible, JComponent shade) {}

    static void position(JDialog dialog, JFrame parent, int width, int height, int offsetX, int offsetY) {
        dialog.setSize(width, height);
        if (parent == null) dialog.setLocationRelativeTo(null);
        else {
            int left = Math.max(16, Math.min((parent.getWidth() - width) / 2 + offsetX, parent.getWidth() - width - 16));
            int top = 44 + (parent.getHeight() - 44 - height) / 2 + offsetY;
            dialog.setLocation(parent.getX() + left, parent.getY() + Math.max(16, top));
        }
    }

    static JPanel surface() {
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new BorderLayout(), ChatStyles.WHITE, true, 32);
        panel.setBorder(BorderFactory.createEmptyBorder(24, 28, 32, 28));
        return panel;
    }

    static JPanel heading(JDialog dialog, String title, String asset) {
        JPanel heading = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
        JLabel label = ChatStyles.label(title, 22, true, ChatStyles.TEXT);
        label.setIcon(UserDesignAssets.icon(asset)); label.setIconTextGap(16);
        heading.add(label, BorderLayout.CENTER);
        JButton close = ChatStyles.iconButton("close", 20, 24, "Đóng", ChatStyles.WHITE);
        close.addActionListener(event -> dialog.dispose());
        heading.add(close, BorderLayout.EAST);
        return heading;
    }

    static JPanel column() {
        JPanel panel = new JPanel() {
            @Override protected void addImpl(Component component, Object constraints, int index) {
                if (component instanceof JComponent child) child.setAlignmentX(Component.LEFT_ALIGNMENT);
                super.addImpl(component, constraints, index);
            }
        };
        panel.setBackground(ChatStyles.WHITE);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        return panel;
    }

    static JPanel fixed(JComponent component, int height) {
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        row.setOpaque(false); row.add(component, BorderLayout.CENTER);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(0, height));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return row;
    }

    static JPanel banner(String message, boolean error) {
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new BorderLayout(10, 0),
                error ? ERROR_FILL : ChatStyles.SOFT, false);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        panel.add(new JLabel(UserDesignAssets.icon(error ? "u12-error" : "u12-notice")), BorderLayout.WEST);
        panel.add(ChatStyles.label(message, 11, false, error ? ChatStyles.ERROR : ChatStyles.ACCENT), BorderLayout.CENTER);
        return panel;
    }

    static JButton button(String text, boolean primary, int width) {
        JButton button = ChatStyles.button(text, primary);
        button.setFont(AppFont.bold(12));
        button.setForeground(ChatStyles.TEXT);
        button.setPreferredSize(new Dimension(width, 36));
        button.putClientProperty("chat.disabledFill", new Color(0xF2EFEC));
        return button;
    }

    static JToggleButton tone(String text) {
        JToggleButton button = new JToggleButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(isSelected() ? ChatStyles.SOFT : ChatStyles.WHITE);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g.setColor(isSelected() || hasFocus() ? ChatStyles.ACCENT : ChatStyles.LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g.setColor(isSelected() ? ChatStyles.ACCENT : ChatStyles.MUTED);
                g.setFont(getFont()); FontMetrics metrics = g.getFontMetrics();
                g.drawString(getText(), (getWidth() - metrics.stringWidth(getText())) / 2,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                g.dispose();
            }
        };
        button.setFont(AppFont.bold(12));
        button.setOpaque(false); button.setContentAreaFilled(false); button.setBorderPainted(false);
        button.setPreferredSize(new Dimension(124, 34));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static JTextArea area(String value, String placeholder) {
        JTextArea area = new JTextArea(value == null ? "" : value) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (!getText().isEmpty() || placeholder.isEmpty()) return;
                Graphics2D g = (Graphics2D) graphics.create();
                g.setFont(getFont()); g.setColor(ChatStyles.MUTED);
                FontMetrics metrics = g.getFontMetrics();
                int y = metrics.getAscent(), width = Math.max(1, getWidth());
                String line = "";
                for (String word : placeholder.split(" ")) {
                    String next = line.isEmpty() ? word : line + " " + word;
                    if (!line.isEmpty() && metrics.stringWidth(next) > width) {
                        g.drawString(line, 0, y); y += metrics.getHeight() + 4; line = word;
                    } else line = next;
                }
                g.drawString(line, 0, y); g.dispose();
            }
        };
        area.setFont(AppFont.regular(12));
        area.setForeground(ChatStyles.TEXT); area.setOpaque(false);
        area.setLineWrap(true); area.setWrapStyleWord(true); area.setBorder(null);
        return area;
    }

    static JPanel textBox(JTextArea area, Color fill, boolean error) {
        ChatStyles.RoundedPanel box = new ChatStyles.RoundedPanel(new BorderLayout(), fill, true);
        javax.swing.border.Border padding = BorderFactory.createEmptyBorder(16, 14, 14, 14);
        if (error) {
            box.setBorder(BorderFactory.createCompoundBorder(new javax.swing.border.AbstractBorder() {
                @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(ChatStyles.ERROR); g.drawRoundRect(x, y, width - 1, height - 1, 16, 16); g.dispose();
                }
            }, padding));
        } else box.setBorder(padding);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(null); scroll.setOpaque(false); scroll.getViewport().setBackground(fill);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        box.add(scroll, BorderLayout.CENTER);
        return box;
    }
}
