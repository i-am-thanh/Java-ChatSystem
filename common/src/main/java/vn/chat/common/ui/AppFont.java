package vn.chat.common.ui;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class AppFont {
    private static final String FONT_FAMILY;

    static {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()
        ));
        if (available.contains("Segoe UI")) {
            FONT_FAMILY = "Segoe UI";
        } else if (available.contains("Inter")) {
            FONT_FAMILY = "Inter";
        } else if (available.contains("Roboto")) {
            FONT_FAMILY = "Roboto";
        } else if (available.contains("Arial")) {
            FONT_FAMILY = "Arial";
        } else {
            FONT_FAMILY = Font.SANS_SERIF;
        }
    }

    private AppFont() {}

    public static Font regular(float size) {
        return new Font(FONT_FAMILY, Font.PLAIN, Math.round(size));
    }

    public static Font bold(float size) {
        return new Font(FONT_FAMILY, Font.BOLD, Math.round(size));
    }

    public static Font italic(float size) {
        return new Font(FONT_FAMILY, Font.ITALIC, Math.round(size));
    }

    public static Font h1() {
        return bold(22f);
    }

    public static Font h2() {
        return bold(18f);
    }

    public static Font h3() {
        return bold(15f);
    }

    public static Font body() {
        return regular(13f);
    }

    public static Font bodyBold() {
        return bold(13f);
    }

    public static Font small() {
        return regular(11f);
    }

    public static Font smallBold() {
        return bold(11f);
    }

    public static String getFontFamily() {
        return FONT_FAMILY;
    }
}

