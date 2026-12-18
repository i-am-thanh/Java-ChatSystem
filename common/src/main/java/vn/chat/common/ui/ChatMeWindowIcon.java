package vn.chat.common.ui;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Icon cửa sổ/taskbar dùng chung cho User và Admin, không phụ thuộc icon mặc định Java. */
public final class ChatMeWindowIcon {
    private static final List<Image> IMAGES = createImages();
    private ChatMeWindowIcon() { }

    public static List<Image> images() { return IMAGES; }

    private static List<Image> createImages() {
        List<Image> icons = new ArrayList<>();
        for (int size : new int[]{16, 20, 24, 32, 48, 64, 128, 256}) {
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            float scale = size / 16f;
            g.scale(scale, scale);
            g.setColor(new Color(0x332821));
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D bubble = new Path2D.Float();
            bubble.moveTo(3.5f, 2.5f); bubble.lineTo(12.5f, 2.5f);
            bubble.quadTo(14f, 2.5f, 14f, 4f); bubble.lineTo(14f, 10f);
            bubble.quadTo(14f, 11.5f, 12.5f, 11.5f); bubble.lineTo(6.5f, 11.5f);
            bubble.lineTo(3.5f, 14f); bubble.lineTo(3.5f, 11.5f);
            bubble.quadTo(2f, 11.5f, 2f, 10f); bubble.lineTo(2f, 4f);
            bubble.quadTo(2f, 2.5f, 3.5f, 2.5f); bubble.closePath();
            g.draw(bubble);
            g.dispose();
            icons.add(image);
        }
        return List.copyOf(icons);
    }
}
