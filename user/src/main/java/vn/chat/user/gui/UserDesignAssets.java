package vn.chat.user.gui;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Icon từ U09.svg và logo do Trang cung cấp; không cần thêm dependency. */
public final class UserDesignAssets {
    private static final String ROOT = "/vn/chat/user/ui/";
    private static final Map<String, Icon> ICONS = new ConcurrentHashMap<>();
    private static final Pattern TOKEN = Pattern.compile("[MLHVCZ]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?\\d*)(?:[eE][-+]?\\d+)?");

    private UserDesignAssets() {}

    public static Icon icon(String name) {
        return ICONS.computeIfAbsent(name, UserDesignAssets::readIcon);
    }

    public static Icon logo() {
        return ICONS.computeIfAbsent("chatme-logo", ignored -> {
            try (InputStream input = resource("chatme-logo.png")) {
                BufferedImage image = ImageIO.read(input);
                if (image == null) throw new IllegalStateException("Logo ChatMe không hợp lệ.");
                // Giữ tỉ lệ ảnh logo Trang cung cấp, căn giữa trong ô sidebar 64 x 58.
                double scale = Math.min(64.0 / image.getWidth(), 58.0 / image.getHeight());
                int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
                int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
                return new Icon() {
                    public int getIconWidth() { return 64; }
                    public int getIconHeight() { return 58; }
                    public void paintIcon(Component component, Graphics graphics, int x, int y) {
                        Graphics2D g = (Graphics2D) graphics.create();
                        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                        g.drawImage(image, x + (64 - width) / 2, y + (58 - height) / 2, width, height, null);
                        g.dispose();
                    }
                };
            } catch (Exception exception) {
                throw new IllegalStateException("Không đọc được logo ChatMe.", exception);
            }
        });
    }

    private static InputStream resource(String file) {
        InputStream stream = UserDesignAssets.class.getResourceAsStream(ROOT + file);
        if (stream == null) throw new IllegalStateException("Thiếu tài nguyên giao diện: " + file);
        return stream;
    }

    private static Icon readIcon(String name) {
        try (InputStream input = resource(name + ".svg")) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            Element root = factory.newDocumentBuilder().parse(input).getDocumentElement();
            String[] bounds = root.getAttribute("viewBox").trim().split("\\s+");
            double x = Double.parseDouble(bounds[0]), y = Double.parseDouble(bounds[1]);
            int width = Integer.parseInt(root.getAttribute("width"));
            int height = Integer.parseInt(root.getAttribute("height"));
            List<Layer> layers = new ArrayList<>();
            NodeList paths = root.getElementsByTagName("path");
            for (int index = 0; index < paths.getLength(); index++) {
                Element element = (Element) paths.item(index);
                String strokeWidth = element.getAttribute("stroke-width");
                int cap = "round".equals(element.getAttribute("stroke-linecap")) ? BasicStroke.CAP_ROUND : BasicStroke.CAP_BUTT;
                int join = "round".equals(element.getAttribute("stroke-linejoin")) ? BasicStroke.JOIN_ROUND : BasicStroke.JOIN_MITER;
                layers.add(new Layer(path(element.getAttribute("d")), color(element.getAttribute("fill")),
                        color(element.getAttribute("stroke")), new BasicStroke(strokeWidth.isBlank() ? 1f : Float.parseFloat(strokeWidth), cap, join)));
            }
            return new Icon() {
                public int getIconWidth() { return width; }
                public int getIconHeight() { return height; }
                public void paintIcon(Component component, Graphics graphics, int left, int top) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.translate(left - x, top - y);
                    for (Layer layer : layers) {
                        if (layer.fill() != null) { g.setColor(layer.fill()); g.fill(layer.path()); }
                        if (layer.stroke() != null) {
                            g.setColor(layer.stroke()); g.setStroke(layer.pen()); g.draw(layer.path());
                        }
                    }
                    g.dispose();
                }
            };
        } catch (Exception exception) {
            throw new IllegalStateException("Không đọc được icon: " + name, exception);
        }
    }

    private static Color color(String value) {
        return value.isBlank() || "none".equals(value) ? null : Color.decode(value);
    }

    /** Các icon gốc chỉ dùng các lệnh tuyệt đối M/L/H/V/C/Z. */
    private static Path2D path(String data) {
        if (!TOKEN.matcher(data).replaceAll("").replaceAll("[\\s,]", "").isEmpty()) {
            throw new IllegalArgumentException("Lệnh SVG chưa được hỗ trợ.");
        }
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(data);
        while (matcher.find()) tokens.add(matcher.group());
        Path2D result = new Path2D.Double();
        int index = 0;
        char command = 0;
        while (index < tokens.size()) {
            String token = tokens.get(index);
            if (token.length() == 1 && Character.isLetter(token.charAt(0))) {
                command = token.charAt(0); index++;
                if (command == 'Z') { result.closePath(); command = 0; continue; }
            }
            switch (command) {
                case 'M', 'L' -> {
                    double x = Double.parseDouble(tokens.get(index++)), y = Double.parseDouble(tokens.get(index++));
                    if (command == 'M') result.moveTo(x, y); else result.lineTo(x, y);
                    command = 'L';
                }
                case 'H', 'V' -> {
                    Point2D point = result.getCurrentPoint();
                    double value = Double.parseDouble(tokens.get(index++));
                    result.lineTo(command == 'H' ? value : point.getX(), command == 'V' ? value : point.getY());
                }
                case 'C' -> result.curveTo(Double.parseDouble(tokens.get(index++)), Double.parseDouble(tokens.get(index++)),
                        Double.parseDouble(tokens.get(index++)), Double.parseDouble(tokens.get(index++)),
                        Double.parseDouble(tokens.get(index++)), Double.parseDouble(tokens.get(index++)));
                default -> throw new IllegalArgumentException("Path SVG không hợp lệ.");
            }
        }
        return result;
    }

    private record Layer(Path2D path, Color fill, Color stroke, BasicStroke pen) {}
}
