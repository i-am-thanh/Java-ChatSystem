package vn.chat.common.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;

public final class AppTheme {

    // Primary & Accent Colors
    public static final Color PRIMARY = new Color(37, 99, 235);       // Blue 600
    public static final Color PRIMARY_DARK = new Color(29, 78, 216);  // Blue 700
    public static final Color PRIMARY_LIGHT = new Color(239, 246, 255);// Blue 50
    public static final Color ACCENT = new Color(79, 70, 229);        // Indigo 600

    // Semantic Colors
    public static final Color SUCCESS = new Color(16, 185, 129);      // Emerald 500
    public static final Color SUCCESS_LIGHT = new Color(236, 253, 245);
    public static final Color WARNING = new Color(245, 158, 11);      // Amber 500
    public static final Color WARNING_LIGHT = new Color(254, 243, 199);
    public static final Color DANGER = new Color(239, 68, 68);        // Red 500
    public static final Color DANGER_LIGHT = new Color(254, 242, 242);
    public static final Color INFO = new Color(14, 165, 233);         // Sky 500

    // Neutral & Surface Colors
    public static final Color BACKGROUND = new Color(248, 250, 252);  // Slate 50
    public static final Color SURFACE = Color.WHITE;
    public static final Color SIDEBAR_BG = new Color(241, 245, 249);  // Slate 100
    public static final Color BORDER = new Color(226, 232, 240);      // Slate 200
    public static final Color BORDER_FOCUS = new Color(59, 130, 246); // Blue 500

    // Text Colors
    public static final Color TEXT_PRIMARY = new Color(15, 23, 42);   // Slate 900
    public static final Color TEXT_SECONDARY = new Color(100, 116, 139);// Slate 500
    public static final Color TEXT_MUTED = new Color(148, 163, 184);  // Slate 400

    private AppTheme() {}

    public static void setup() {
        try {
            FlatLightLaf.setup();
            UIManager.put("defaultFont", AppFont.body());
            UIManager.put("Button.arc", 10);
            UIManager.put("Component.arc", 10);
            UIManager.put("TextComponent.arc", 10);
            UIManager.put("ScrollBar.showButtons", false);
            UIManager.put("ScrollBar.width", 10);
            UIManager.put("Table.showHorizontalLines", true);
            UIManager.put("Table.showVerticalLines", false);
            UIManager.put("Table.intercellSpacing", new Dimension(0, 1));
            UIManager.put("Table.selectionBackground", PRIMARY_LIGHT);
            UIManager.put("Table.selectionForeground", PRIMARY_DARK);
        } catch (Exception e) {
            System.err.println("Could not initialize FlatLaf theme: " + e.getMessage());
        }
    }

    public static Border createCardBorder() {
        return BorderFactory.createCompoundBorder(
                new LineBorder(BORDER, 1, true),
                new EmptyBorder(16, 16, 16, 16)
        );
    }

    public static Border createPanelPadding() {
        return new EmptyBorder(16, 16, 16, 16);
    }

    public static JPanel createCardPanel() {
        JPanel card = new JPanel();
        card.setBackground(SURFACE);
        card.setBorder(createCardBorder());
        return card;
    }

    public static JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(AppFont.bodyBold());
        btn.setBackground(PRIMARY);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT);
        return btn;
    }

    public static JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(AppFont.body());
        btn.setBackground(Color.WHITE);
        btn.setForeground(TEXT_PRIMARY);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER, 1, true),
                new EmptyBorder(6, 14, 6, 14)
        ));
        return btn;
    }

    public static JButton createDangerButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(AppFont.bodyBold());
        btn.setBackground(DANGER);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT);
        return btn;
    }

    public static JLabel createBadge(String text, Color bg, Color fg) {
        JLabel badge = new JLabel(text);
        badge.setFont(AppFont.smallBold());
        badge.setForeground(fg);
        badge.setBackground(bg);
        badge.setOpaque(true);
        badge.setBorder(new EmptyBorder(3, 8, 3, 8));
        badge.putClientProperty(FlatClientProperties.STYLE, "arc: 12");
        return badge;
    }

    public static JLabel createStatusBadge(boolean online) {
        if (online) {
            return createBadge("● Trực tuyến", SUCCESS_LIGHT, SUCCESS);
        } else {
            return createBadge("○ Ngoại tuyến", new Color(241, 245, 249), TEXT_MUTED);
        }
    }
}

