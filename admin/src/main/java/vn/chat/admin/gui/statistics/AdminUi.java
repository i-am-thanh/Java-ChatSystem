package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;
import vn.chat.common.ui.AppFont;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Bộ thành phần giao diện dùng chung cho các màn hình của TV3 (A04 - A09), dựng theo Figma ChatMe Quản trị.
 * Đặt trong thư mục của TV3 để không phải sửa {@code common/ui/AppTheme} (thuộc TV2).
 * Phân công: [TV3]
 */
public final class AdminUi {

    // ===== Bảng màu lấy trực tiếp từ Figma =====
    public static final Color BG = Color.WHITE;
    public static final Color CARD = Color.WHITE;
    public static final Color BORDER = new Color(0xE9DCD4);
    public static final Color LINE = new Color(0xF3EEEB);
    public static final Color PRIMARY = new Color(0xEDB48C);
    public static final Color PRIMARY_HOVER = new Color(0xE6A578);
    public static final Color PRIMARY_SOFT = new Color(0xFCF0E6);
    public static final Color ACCENT = new Color(0xA64418);
    public static final Color TEXT = new Color(0x332821);
    public static final Color MUTED = new Color(0x826F65);
    public static final Color PLACEHOLDER = new Color(0x9A8D84);
    public static final Color HEADER_BG = new Color(0xF9F4F0);
    public static final Color AVATAR_BG = new Color(0xF9E2D1);
    public static final Color SUCCESS_BG = new Color(0xF0F8F3);
    public static final Color SUCCESS_TEXT = new Color(0x24704D);
    public static final Color DANGER_BG = new Color(0xFEF3F2);
    public static final Color DANGER_TEXT = new Color(0xB42318);
    public static final Color MESSAGE_BG = new Color(0xFFFCFA);
    public static final Color DISABLED_BG = new Color(0xF4F0ED);

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");

    public static final int FIELD_HEIGHT = 44;

    private AdminUi() {
    }

    public static JPanel loadingState() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setName("adminDataLoading"); panel.setBackground(CARD);
        panel.add(mutedLabel("Đang tải dữ liệu…"));
        return panel;
    }

    public static JPanel loadErrorState(Throwable error, Runnable retry) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setName("adminDataLoadError"); panel.setBackground(CARD);
        JPanel content = new JPanel(new BorderLayout(0, 12)); content.setOpaque(false);
        JTextArea text = new JTextArea(BackgroundLoad.message(error), 3, 32);
        text.setEditable(false); text.setOpaque(false); text.setLineWrap(true); text.setWrapStyleWord(true);
        text.setFont(font(12)); text.setForeground(DANGER_TEXT);
        content.add(text);
        JButton button = secondaryButton("Thử lại");
        button.addActionListener(event -> retry.run()); content.add(button, BorderLayout.SOUTH);
        panel.add(content);
        return panel;
    }

    // ===== Font =====

    public static Font font(float size) {
        return AppFont.regular(size);
    }

    public static Font bold(float size) {
        return AppFont.bold(size);
    }

    // ===== Chuỗi =====

    /** Bỏ dấu tiếng Việt và chuyển về chữ thường để tìm kiếm không phân biệt dấu. */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }

    /** Chữ cái viết tắt cho avatar: chữ đầu của từ đầu tiên và từ cuối cùng. */
    public static String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        // Bỏ qua từ không bắt đầu bằng chữ cái/chữ số, ví dụ "(Trống)"
        List<String> parts = new ArrayList<>();
        for (String word : fullName.trim().split("\\s+")) {
            if (!word.isEmpty() && Character.isLetterOrDigit(word.codePointAt(0))) {
                parts.add(word);
            }
        }
        if (parts.isEmpty()) {
            return "?";
        }
        String first = parts.get(0).substring(0, 1);
        String last = parts.size() > 1 ? parts.get(parts.size() - 1).substring(0, 1) : "";
        return (first + last).toUpperCase(new Locale("vi"));
    }

    public static String formatDate(LocalDate d) {
        return d == null ? "" : d.format(DATE);
    }

    // ===== Khung trang =====

    /** Nền trang với lề như Figma (24px trái/phải). */
    public static JPanel page() {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setBackground(BG);
        p.setBorder(new EmptyBorder(40, 40, 36, 40));
        return p;
    }

    /** Dòng tiêu đề trang + nút "Làm mới" bên phải. */
    public static JPanel header(String title, Runnable onRefresh) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        JLabel lbl = new JLabel(title);
        lbl.setFont(bold(28));
        lbl.setForeground(TEXT);
        bar.add(lbl, BorderLayout.WEST);
        if (onRefresh != null) {
            JButton refresh = secondaryButton("Làm mới");
            refresh.setIcon(new LineIcon(LineIcon.Kind.REFRESH, ACCENT, 16));
            refresh.setIconTextGap(10);
            refresh.setPreferredSize(new Dimension(176, 42));
            refresh.addActionListener(e -> onRefresh.run());
            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            right.setOpaque(false);
            right.add(refresh);
            bar.add(right, BorderLayout.EAST);
        }
        return bar;
    }

    public static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(bold(12.5f));
        l.setForeground(TEXT);
        return l;
    }

    public static JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(font(12.5f));
        l.setForeground(MUTED);
        return l;
    }

    public static JLabel sectionLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(bold(13));
        l.setForeground(TEXT);
        return l;
    }

    /**
     * Một hàng ô lọc có độ rộng theo tỉ lệ đo từ Figma (px trên khung 1024), tự co giãn theo cửa sổ.
     * labels (có thể null, phần tử null = không có nhãn) nằm phía trên từng ô; gaps[i] là khoảng cách
     * giữa ô i và ô i + 1. Phần tử widths bằng 0 nghĩa là giữ nguyên độ rộng ưa thích của ô.
     */
    public static JPanel filterRow(Component[] fields, int[] widths, int[] gaps, String[] labels) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < fields.length; i++) {
            int gap = i < gaps.length ? gaps[i] : 0;
            boolean flexible = widths[i] > 0;
            c.gridx = i;
            c.weightx = widths[i];
            if (labels != null) {
                c.gridy = 0;
                c.insets = new Insets(0, 0, 8, gap);
                JLabel l = fieldLabel(labels[i] == null ? " " : labels[i]);
                if (flexible) {
                    l.setPreferredSize(new Dimension(1, l.getPreferredSize().height));
                }
                p.add(l, c);
            }
            c.gridy = 1;
            c.insets = new Insets(0, 0, 0, gap);
            if (flexible) {
                fields[i].setPreferredSize(new Dimension(1, FIELD_HEIGHT));
                fields[i].setMinimumSize(new Dimension(1, FIELD_HEIGHT));
            }
            p.add(fields[i], c);
        }
        return p;
    }

    // ===== Thẻ bo góc =====

    public static RoundedPanel card(LayoutManager layout) {
        RoundedPanel p = new RoundedPanel(12, CARD, BORDER);
        p.setLayout(layout);
        return p;
    }

    /** Panel vẽ nền và viền bo góc. */
    public static class RoundedPanel extends JPanel {
        private final int radius;
        private Color fill;
        private Color stroke;

        public RoundedPanel(int radius, Color fill, Color stroke) {
            this.radius = radius;
            this.fill = fill;
            this.stroke = stroke;
            setOpaque(false);
        }

        public void setColors(Color fill, Color stroke) {
            this.fill = fill;
            this.stroke = stroke;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (fill != null) {
                g2.setColor(fill);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1f, getHeight() - 1f, radius * 2f, radius * 2f));
            }
            if (stroke != null) {
                g2.setColor(stroke);
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1.5f, getHeight() - 1.5f, radius * 2f, radius * 2f));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Viền bo góc dùng cho ô nhập, có đổi màu khi focus. */
    public static class RoundedBorder extends AbstractBorder {
        private Color color;
        private final int radius;
        private final Insets pad;

        public RoundedBorder(Color color, int radius, Insets pad) {
            this.color = color;
            this.radius = radius;
            this.pad = pad;
        }

        public void setColor(Color color) {
            this.color = color;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1.5f, h - 1.5f, radius * 2f, radius * 2f));
            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(pad.top, pad.left, pad.bottom, pad.right);
        }

        @Override
        public Insets getBorderInsets(Component c, Insets insets) {
            insets.set(pad.top, pad.left, pad.bottom, pad.right);
            return insets;
        }
    }

    // ===== Nút =====

    /** Nút bo góc tự vẽ, không phụ thuộc màu mặc định của FlatLaf. */
    public static class FlatButton extends JButton {
        private Color base;
        private Color hover;
        private Color stroke;
        private boolean over;

        public FlatButton(String text, Color base, Color hover, Color stroke, Color fg) {
            super(text);
            this.base = base;
            this.hover = hover;
            this.stroke = stroke;
            setForeground(fg);
            setFont(bold(13.5f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 18, 8, 18));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        public void setColors(Color base, Color hover, Color stroke, Color fg) {
            this.base = base;
            this.hover = hover;
            this.stroke = stroke;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color bg = !isEnabled() ? DISABLED_BG : (over || getModel().isPressed() ? hover : base);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1f, getHeight() - 1f, 16, 16));
            if (stroke != null) {
                g2.setColor(stroke);
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1.5f, getHeight() - 1.5f, 16, 16));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static FlatButton primaryButton(String text) {
        FlatButton b = new FlatButton(text, PRIMARY, PRIMARY_HOVER, null, TEXT);
        b.setPreferredSize(new Dimension(136, FIELD_HEIGHT + 2));
        return b;
    }

    public static FlatButton secondaryButton(String text) {
        FlatButton b = new FlatButton(text, CARD, HEADER_BG, BORDER, TEXT);
        b.setPreferredSize(new Dimension(136, FIELD_HEIGHT + 2));
        return b;
    }

    /** Nút nhỏ "Xem" trong bảng (chỉ dùng để vẽ trong renderer). */
    public static FlatButton smallButton(String text) {
        FlatButton b = new FlatButton(text, CARD, HEADER_BG, BORDER, TEXT);
        b.setFont(bold(12.5f));
        b.setBorder(new EmptyBorder(6, 8, 6, 8));
        return b;
    }

    // ===== Ô nhập =====

    private static void applyFieldBorder(JComponent c, int leftPad) {
        RoundedBorder border = new RoundedBorder(BORDER, 9, new Insets(6, leftPad, 6, 10));
        c.setBorder(border);
        c.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                border.setColor(PRIMARY);
                c.repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                border.setColor(BORDER);
                c.repaint();
            }
        });
    }

    public static JTextField textField(String placeholder) {
        JTextField f = new JTextField();
        f.setFont(font(13));
        f.setForeground(TEXT);
        f.setBackground(CARD);
        f.putClientProperty("JTextField.placeholderText", placeholder);
        applyFieldBorder(f, 12);
        f.setPreferredSize(new Dimension(160, FIELD_HEIGHT));
        return f;
    }

    /** Ô mật khẩu cùng kiểu với {@link #textField(String)}, có nút hiện/ẩn mật khẩu của FlatLaf. */
    public static JPasswordField passwordField(String placeholder) {
        JPasswordField f = new JPasswordField();
        f.setFont(font(13));
        f.setForeground(TEXT);
        f.setBackground(CARD);
        f.putClientProperty("JTextField.placeholderText", placeholder);
        f.putClientProperty("JPasswordField.showRevealButton", true);
        applyFieldBorder(f, 12);
        f.setPreferredSize(new Dimension(160, FIELD_HEIGHT));
        return f;
    }

    /** Ô tìm kiếm có icon kính lúp bên trái. */
    public static JTextField searchField(String placeholder) {
        JTextField f = textField(placeholder);
        f.putClientProperty("JTextField.leadingIcon", new LineIcon(LineIcon.Kind.SEARCH, MUTED, 15));
        return f;
    }

    /** Ô chỉ nhận số nguyên không âm. */
    public static JTextField numberField(String placeholder) {
        JTextField f = textField(placeholder);
        ((javax.swing.text.AbstractDocument) f.getDocument()).setDocumentFilter(new javax.swing.text.DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String text, javax.swing.text.AttributeSet attr)
                    throws javax.swing.text.BadLocationException {
                if (text != null && text.matches("\\d*") && fb.getDocument().getLength() + text.length() <= 6) {
                    super.insertString(fb, offset, text, attr);
                }
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String text, javax.swing.text.AttributeSet attrs)
                    throws javax.swing.text.BadLocationException {
                if (text == null || (text.matches("\\d*") && fb.getDocument().getLength() - length + text.length() <= 6)) {
                    super.replace(fb, offset, length, text, attrs);
                }
            }
        });
        return f;
    }

    public static void setFieldEnabled(JTextField f, boolean enabled) {
        f.setEnabled(enabled);
        f.setBackground(enabled ? CARD : DISABLED_BG);
    }

    /** Combo box theo phong cách Figma: viền nhạt, danh sách có dấu tích ở mục đang chọn. */
    public static <T> JComboBox<T> combo(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setFont(font(13));
        cb.setForeground(TEXT);
        cb.setBackground(CARD);
        cb.setPreferredSize(new Dimension(160, FIELD_HEIGHT));
        cb.setMaximumRowCount(8);
        cb.putClientProperty("JComponent.outline", new Color[]{PRIMARY, BORDER});
        cb.setRenderer(new ComboRenderer<>(cb));
        return cb;
    }

    private static final class ComboRenderer<T> extends DefaultListCellRenderer {
        private final JComboBox<T> owner;
        private final Icon check = new LineIcon(LineIcon.Kind.CHECK, ACCENT, 14);

        ComboRenderer(JComboBox<T> owner) {
            this.owner = owner;
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            l.setFont(font(13));
            boolean current = index >= 0 && value != null && value.equals(owner.getSelectedItem());
            if (index < 0) {
                // Ô đang hiển thị trên combo box
                l.setBorder(new EmptyBorder(0, 4, 0, 0));
                l.setIcon(null);
                l.setBackground(CARD);
                l.setForeground(TEXT);
                return l;
            }
            l.setBorder(new EmptyBorder(9, 12, 9, 12));
            l.setHorizontalTextPosition(SwingConstants.LEADING);
            l.setIconTextGap(24);
            l.setIcon(current ? check : null);
            l.setBackground(isSelected || current ? PRIMARY_SOFT : CARD);
            l.setForeground(current ? ACCENT : TEXT);
            if (current) {
                l.setFont(bold(13));
            }
            return l;
        }
    }

    // ===== Ô chọn ngày có lịch bật lên =====

    /** Ô ngày dd/mm/yyyy, gõ tay hoặc bấm icon lịch để chọn. */
    public static class DateField extends JPanel {
        private final JTextField text;
        private final JButton calendarButton;
        private Consumer<LocalDate> onPicked;

        public DateField() {
            super(new BorderLayout());
            setOpaque(false);
            text = textField("dd/mm/yyyy");
            calendarButton = new JButton(new LineIcon(LineIcon.Kind.CALENDAR, MUTED, 15));
            calendarButton.setContentAreaFilled(false);
            calendarButton.setBorderPainted(false);
            calendarButton.setFocusPainted(false);
            calendarButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            calendarButton.setMargin(new Insets(0, 0, 0, 0));
            calendarButton.setPreferredSize(new Dimension(24, 24));
            calendarButton.setToolTipText("Chọn ngày");
            calendarButton.addActionListener(e -> showCalendar());
            text.putClientProperty("JTextField.trailingComponent", calendarButton);
            add(text, BorderLayout.CENTER);
            setPreferredSize(new Dimension(150, FIELD_HEIGHT));
        }

        public JTextField getTextField() {
            return text;
        }

        public void setOnPicked(Consumer<LocalDate> onPicked) {
            this.onPicked = onPicked;
        }

        /** Trả về null nếu trống. Ném IllegalArgumentException nếu sai định dạng. */
        public LocalDate getDate() {
            String s = text.getText().trim();
            if (s.isEmpty()) {
                return null;
            }
            try {
                return LocalDate.parse(s, DATE);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Ngày \"" + s + "\" không hợp lệ. Nhập theo dạng dd/mm/yyyy.");
            }
        }

        public void setDate(LocalDate d) {
            text.setText(d == null ? "" : d.format(DATE));
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setFieldEnabled(text, enabled);
            calendarButton.setEnabled(enabled);
        }

        private void showCalendar() {
            LocalDate initial;
            try {
                initial = getDate();
            } catch (IllegalArgumentException ex) {
                initial = null;
            }
            JPopupMenu popup = new JPopupMenu();
            popup.setBorder(new RoundedBorder(BORDER, 10, new Insets(4, 4, 4, 4)));
            popup.setBackground(CARD);
            CalendarView view = new CalendarView(initial, picked -> {
                setDate(picked);
                popup.setVisible(false);
                if (onPicked != null) {
                    onPicked.accept(picked);
                }
            });
            popup.add(view);
            popup.show(this, Math.min(0, getWidth() - view.getPreferredSize().width), getHeight() + 4);
        }
    }

    /**
     * Bộ chọn "Khoảng thời gian" + "Từ ngày" + "Đến ngày" (A05, A08).
     * Chọn nhanh sẽ tự điền ngày; người dùng tự sửa ngày thì chuyển sang "Tùy chọn".
     */
    public static class RangeFilter {
        private final JComboBox<StatisticsBUS.RangePreset> preset = combo(StatisticsBUS.RangePreset.values());
        private final DateField from = new DateField();
        private final DateField to = new DateField();
        private boolean updating;

        public RangeFilter() {
            preset.addActionListener(e -> {
                if (!updating) {
                    fillDates();
                }
            });
            watch(from);
            watch(to);
            fillDates();
        }

        public JComboBox<StatisticsBUS.RangePreset> getPresetCombo() {
            return preset;
        }

        public DateField getFromField() {
            return from;
        }

        public DateField getToField() {
            return to;
        }

        /** @throws IllegalArgumentException nếu ngày gõ sai định dạng */
        public LocalDate getFrom() {
            return from.getDate();
        }

        /** @throws IllegalArgumentException nếu ngày gõ sai định dạng */
        public LocalDate getTo() {
            return to.getDate();
        }

        public void reset() {
            updating = true;
            preset.setSelectedItem(StatisticsBUS.RangePreset.THIS_MONTH);
            updating = false;
            fillDates();
        }

        /** Mô tả khoảng đang lọc, ví dụ "01/11/2026 – 17/11/2026". */
        public static String describe(LocalDate f, LocalDate t) {
            if (f == null && t == null) {
                return "Tất cả thời gian";
            }
            if (f == null) {
                return "Đến " + formatDate(t);
            }
            if (t == null) {
                return "Từ " + formatDate(f);
            }
            return formatDate(f) + " – " + formatDate(t);
        }

        private void fillDates() {
            LocalDate[] range = StatisticsBUS.resolveRange(
                    (StatisticsBUS.RangePreset) preset.getSelectedItem(), LocalDate.now());
            if (range == null) {
                return; // Tùy chọn: giữ ngày đang nhập
            }
            updating = true;
            from.setDate(range[0]);
            to.setDate(range[1]);
            updating = false;
        }

        private void watch(DateField field) {
            field.getTextField().getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                private void changed() {
                    if (!updating && preset.getSelectedItem() != StatisticsBUS.RangePreset.CUSTOM) {
                        updating = true;
                        preset.setSelectedItem(StatisticsBUS.RangePreset.CUSTOM);
                        updating = false;
                    }
                }

                @Override
                public void insertUpdate(javax.swing.event.DocumentEvent e) {
                    changed();
                }

                @Override
                public void removeUpdate(javax.swing.event.DocumentEvent e) {
                    changed();
                }

                @Override
                public void changedUpdate(javax.swing.event.DocumentEvent e) {
                    changed();
                }
            });
        }
    }

    /** Lịch tháng: tiêu đề "Tháng 11, 2026", mũi tên chuyển tháng, tuần bắt đầu từ T2. */
    private static class CalendarView extends JPanel {
        private static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        private final LocalDate selected;
        private final Consumer<LocalDate> onPick;
        private YearMonth month;
        private final JLabel title = new JLabel("", SwingConstants.CENTER);
        private final JPanel grid = new JPanel(new GridLayout(0, 7, 2, 2));

        CalendarView(LocalDate selected, Consumer<LocalDate> onPick) {
            super(new BorderLayout(0, 8));
            this.selected = selected;
            this.onPick = onPick;
            this.month = YearMonth.from(selected != null ? selected : LocalDate.now());
            setBackground(CARD);
            setBorder(new EmptyBorder(12, 12, 12, 12));

            JPanel nav = new JPanel(new BorderLayout());
            nav.setOpaque(false);
            JButton prev = navButton(LineIcon.Kind.ARROW_LEFT);
            JButton next = navButton(LineIcon.Kind.ARROW_RIGHT);
            prev.addActionListener(e -> {
                month = month.minusMonths(1);
                rebuild();
            });
            next.addActionListener(e -> {
                month = month.plusMonths(1);
                rebuild();
            });
            nav.add(prev, BorderLayout.WEST);
            title.setFont(bold(14));
            title.setForeground(TEXT);
            nav.add(title, BorderLayout.CENTER);
            nav.add(next, BorderLayout.EAST);
            add(nav, BorderLayout.NORTH);

            grid.setOpaque(false);
            add(grid, BorderLayout.CENTER);
            rebuild();
        }

        private JButton navButton(LineIcon.Kind kind) {
            JButton b = new JButton(new LineIcon(kind, MUTED, 16));
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setPreferredSize(new Dimension(30, 28));
            return b;
        }

        private void rebuild() {
            title.setText("Tháng " + month.getMonthValue() + ", " + month.getYear());
            grid.removeAll();
            for (String d : DOW) {
                JLabel l = new JLabel(d, SwingConstants.CENTER);
                l.setFont(font(12));
                l.setForeground(MUTED);
                l.setPreferredSize(new Dimension(38, 26));
                grid.add(l);
            }
            int offset = month.atDay(1).getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
            for (int i = 0; i < offset; i++) {
                grid.add(new JLabel());
            }
            LocalDate today = LocalDate.now();
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                LocalDate date = month.atDay(day);
                boolean isSelected = date.equals(selected);
                DayButton b = new DayButton(String.valueOf(day), isSelected, date.equals(today));
                b.addActionListener(e -> onPick.accept(date));
                grid.add(b);
            }
            grid.revalidate();
            grid.repaint();
        }
    }

    private static class DayButton extends JButton {
        private final boolean selected;

        DayButton(String text, boolean selected, boolean today) {
            super(text);
            this.selected = selected;
            setFont(selected || today ? bold(12.5f) : font(12.5f));
            setForeground(selected ? TEXT : (today ? ACCENT : TEXT));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setMargin(new Insets(0, 0, 0, 0));
            setPreferredSize(new Dimension(38, 30));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int d = Math.min(getWidth(), getHeight()) - 2;
            int x = (getWidth() - d) / 2;
            int y = (getHeight() - d) / 2;
            if (selected) {
                g2.setColor(PRIMARY);
                g2.fillOval(x, y, d, d);
            } else if (getModel().isRollover()) {
                g2.setColor(PRIMARY_SOFT);
                g2.fillOval(x, y, d, d);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // ===== Tab trạng thái (A04) =====

    /** Thanh tab chia đều chiều ngang; tab đang chọn có nền cam nhạt và gạch chân. */
    public static class TabBar extends JPanel {
        private final List<Tab> tabs = new ArrayList<>();
        private int selected;
        private final Consumer<Integer> onChange;

        public TabBar(String[] labels, Consumer<Integer> onChange) {
            super(new GridLayout(1, labels.length, 12, 0));
            this.onChange = onChange;
            setOpaque(false);
            for (int i = 0; i < labels.length; i++) {
                Tab t = new Tab(labels[i], i);
                tabs.add(t);
                add(t);
            }
            setPreferredSize(new Dimension(600, 40));
        }

        public void setLabel(int index, String text) {
            tabs.get(index).setText(text);
        }

        public int getSelectedIndex() {
            return selected;
        }

        public void setSelectedIndex(int index) {
            selected = index;
            repaint();
        }

        private class Tab extends JLabel {
            private final int index;

            Tab(String text, int index) {
                super(text, SwingConstants.CENTER);
                this.index = index;
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (selected != index) {
                            selected = index;
                            TabBar.this.repaint();
                            onChange.accept(index);
                        }
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                boolean active = selected == index;
                setFont(active ? bold(13) : font(13));
                setForeground(active ? ACCENT : MUTED);
                if (active) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(PRIMARY_SOFT);
                    g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight() - 2, 18, 18));
                    g2.setColor(PRIMARY);
                    g2.fill(new RoundRectangle2D.Float(14, getHeight() - 3, getWidth() - 28, 3, 3, 3));
                    g2.dispose();
                }
                super.paintComponent(g);
            }
        }
    }

    // ===== Nhãn trạng thái (badge) =====

    public static JLabel badge(String text, Color bg, Color fg) {
        JLabel l = new JLabel(text, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setFont(bold(12));
        l.setForeground(fg);
        l.setBorder(new EmptyBorder(5, 16, 5, 16));
        return l;
    }

    /** Avatar tròn với chữ viết tắt. */
    public static class Avatar extends JComponent {
        private String text;
        private final int size;

        public Avatar(String text, int size) {
            this.text = text;
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
        }

        public void setText(String text) {
            this.text = text;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int y0 = (getHeight() - size) / 2;
            g2.setColor(AVATAR_BG);
            g2.fillOval(0, y0, size, size);
            g2.setColor(ACCENT);
            g2.setFont(bold(size * 0.32f));
            FontMetrics fm = g2.getFontMetrics();
            int tx = (size - fm.stringWidth(text)) / 2;
            int ty = y0 + (size - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(text, tx, ty);
            g2.dispose();
        }
    }

    // ===== Bảng =====

    /** Định dạng bảng theo Figma: hàng cao, chỉ có kẻ ngang, header nền kem. */
    public static void styleTable(JTable table, int rowHeight) {
        table.setRowHeight(rowHeight);
        table.setFont(font(13));
        table.setForeground(TEXT);
        table.setBackground(CARD);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(LINE);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(PRIMARY_SOFT);
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);
        table.setFocusable(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setResizingAllowed(false);
        header.setPreferredSize(new Dimension(0, 38));
        header.setDefaultRenderer(new HeaderRenderer(SwingConstants.LEFT));
    }

    public static void setHeaderAlignment(JTable table, int column, int alignment) {
        table.getColumnModel().getColumn(column).setHeaderRenderer(new HeaderRenderer(alignment));
    }

    public static void setColumnWidth(JTable table, int column, int width, boolean fixed) {
        javax.swing.table.TableColumn c = table.getColumnModel().getColumn(column);
        c.setPreferredWidth(width);
        if (fixed) {
            c.setMinWidth(width);
            c.setMaxWidth(width);
        } else {
            c.setMinWidth(Math.min(width, 90));
        }
    }

    /** Bọc bảng trong thẻ bo góc, thanh cuộn mảnh. */
    public static JScrollPane tableScroll(JTable table) {
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(CARD);
        sp.setBackground(CARD);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        JPanel corner = new JPanel();
        corner.setBackground(HEADER_BG);
        sp.setCorner(ScrollPaneConstants.UPPER_RIGHT_CORNER, corner);
        return sp;
    }

    public static class HeaderRenderer extends DefaultTableCellRenderer {
        private final int alignment;

        public HeaderRenderer(int alignment) {
            this.alignment = alignment;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, false, false, row, column);
            l.setFont(bold(12));
            l.setForeground(MUTED);
            l.setBackground(HEADER_BG);
            l.setOpaque(true);
            l.setHorizontalAlignment(alignment);
            // Cột căn giữa dùng lề hẹp để tiêu đề dài (vd. "Người đã chat") không bị cắt "..."
            int pad = alignment == SwingConstants.CENTER ? 4 : 16;
            l.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                    new EmptyBorder(0, pad, 0, alignment == SwingConstants.CENTER ? 4 : 12)));
            return l;
        }
    }

    /** Ô văn bản thường, có lề trái 16px; có thể in đậm hoặc căn giữa. */
    public static class TextRenderer extends DefaultTableCellRenderer {
        private final boolean boldText;
        private final int alignment;
        private final Color color;

        public TextRenderer(boolean boldText, int alignment, Color color) {
            this.boldText = boldText;
            this.alignment = alignment;
            this.color = color;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
            l.setFont(boldText ? bold(13) : font(13));
            l.setForeground(color);
            l.setHorizontalAlignment(alignment);
            l.setBorder(new EmptyBorder(0, 16, 0, 12));
            l.setBackground(isSelected ? PRIMARY_SOFT : CARD);
            return l;
        }
    }

    /** Ô ngày giờ hai dòng: ngày ở trên, giờ nhỏ màu nhạt ở dưới (không bị cắt "..."). */
    public static class DateTimeRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel date = new JLabel();
        private final JLabel time = new JLabel();

        public DateTimeRenderer() {
            JPanel stack = new JPanel(new GridLayout(2, 1, 0, 2));
            stack.setOpaque(false);
            date.setFont(font(13));
            date.setForeground(TEXT);
            time.setFont(font(11.5f));
            time.setForeground(MUTED);
            stack.add(date);
            stack.add(time);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.weightx = 1;
            c.insets = new Insets(0, 16, 0, 8);
            panel.add(stack, c);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            LocalDateTime dt = (LocalDateTime) value;
            date.setText(dt == null ? "" : dt.format(DATE));
            time.setText(dt == null ? "" : dt.format(TIME));
            panel.setBackground(isSelected ? PRIMARY_SOFT : CARD);
            return panel;
        }
    }

    /** Ô "Avatar + họ tên in đậm". Giá trị là họ tên; tên dài bị rút gọn "..." thay vì biến mất. */
    public static class AvatarNameRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new BorderLayout(10, 0));
        private final Avatar avatar = new Avatar("", 30);
        private final JLabel name = new JLabel();

        public AvatarNameRenderer() {
            panel.setBorder(new EmptyBorder(0, 16, 0, 8));
            name.setFont(bold(13));
            name.setForeground(TEXT);
            panel.add(avatar, BorderLayout.WEST);
            panel.add(name, BorderLayout.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            String fullName = value == null ? "" : value.toString();
            avatar.setText(initials(fullName));
            name.setText(fullName);
            name.setToolTipText(fullName);
            panel.setBackground(isSelected ? PRIMARY_SOFT : CARD);
            return panel;
        }
    }

    /** Ô số nằm trong viên thuốc màu cam nhạt (cột "Bạn của bạn"). */
    public static class PillNumberRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JLabel pill = badge("", PRIMARY_SOFT, ACCENT);

        public PillNumberRenderer() {
            pill.setBorder(new EmptyBorder(5, 14, 5, 14));
            pill.setPreferredSize(new Dimension(48, 26));
            panel.add(pill);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            pill.setText(value == null ? "" : value.toString());
            panel.setBackground(isSelected ? PRIMARY_SOFT : CARD);
            return panel;
        }
    }

    /** Ô chứa nút nhỏ (vd. "Xem"); chỉ vẽ, sự kiện bấm xử lý bằng MouseListener trên bảng. */
    public static class ButtonRenderer implements TableCellRenderer {
        private final JPanel panel = new JPanel(new GridBagLayout());

        public ButtonRenderer(String text) {
            FlatButton b = smallButton(text);
            b.setPreferredSize(new Dimension(64, 36));
            panel.add(b);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            panel.setBackground(isSelected ? PRIMARY_SOFT : CARD);
            return panel;
        }
    }

    /** Header có icon (i) với tooltip giải thích, như cột "Bạn của bạn" ở A07. */
    public static class InfoHeaderRenderer extends HeaderRenderer {
        private final Icon info = new LineIcon(LineIcon.Kind.INFO, MUTED, 14);

        public InfoHeaderRenderer() {
            super(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            l.setIcon(info);
            l.setHorizontalTextPosition(SwingConstants.LEADING);
            l.setIconTextGap(14);
            return l;
        }
    }

    // ===== Trạng thái rỗng =====

    public static JPanel emptyState(LineIcon.Kind icon, String message) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(CARD);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel i = new JLabel(new LineIcon(icon, MUTED, 30));
        i.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel t = new JLabel(message);
        t.setFont(bold(16));
        t.setForeground(TEXT);
        t.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(i);
        box.add(Box.createVerticalStrut(12));
        box.add(t);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTH;
        c.weighty = 1;
        c.insets = new Insets(36, 0, 0, 0);
        p.add(box, c);
        return p;
    }

    /** Hiển thị lỗi nhập liệu thân thiện. */
    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Dữ liệu không hợp lệ", JOptionPane.WARNING_MESSAGE);
    }

    /** Hiển thị thông báo thành công. */
    public static void showSuccess(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Thành công", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Hiển thị hộp thoại xác nhận Có / Không. */
    public static boolean showConfirm(Component parent, String message) {
        return JOptionPane.showConfirmDialog(parent, message, "Xác nhận", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    public static Border rowDivider() {
        return BorderFactory.createMatteBorder(0, 0, 1, 0, LINE);
    }

    // ===== Icon nét mảnh tự vẽ (không dùng emoji) =====

    public static class LineIcon implements Icon {
        public enum Kind {
            REFRESH, CALENDAR, SEARCH, CHECK, ARROW_LEFT, ARROW_RIGHT, INFO, WARNING, USERS, USER_PLUS,
            LOCK, USER, CHART, ARROW_DOWN, ARROW_UP, MORE, LOGOUT
        }

        private final Kind kind;
        private final Color color;
        private final int size;

        public LineIcon(Kind kind, Color color, int size) {
            this.kind = kind;
            this.color = color;
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            float s = size / 16f;
            g2.scale(s, s);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (kind) {
                case REFRESH: {
                    g2.draw(new Arc2D.Float(2.5f, 2.5f, 11, 11, 70, 290, Arc2D.OPEN));
                    Path2D p = new Path2D.Float();
                    p.moveTo(10.5f, 1.2f);
                    p.lineTo(10.4f, 4.4f);
                    p.lineTo(13.6f, 4.6f);
                    g2.draw(p);
                    break;
                }
                case CALENDAR:
                    g2.draw(new RoundRectangle2D.Float(2, 3, 12, 11, 3, 3));
                    g2.drawLine(2, 7, 14, 7);
                    g2.drawLine(5, 1, 5, 4);
                    g2.drawLine(11, 1, 11, 4);
                    break;
                case SEARCH:
                    g2.drawOval(2, 2, 9, 9);
                    g2.drawLine(10, 10, 14, 14);
                    break;
                case CHECK:
                    g2.drawLine(3, 8, 6, 11);
                    g2.drawLine(6, 11, 13, 4);
                    break;
                case ARROW_LEFT:
                    g2.drawLine(3, 8, 13, 8);
                    g2.drawLine(3, 8, 7, 4);
                    g2.drawLine(3, 8, 7, 12);
                    break;
                case ARROW_RIGHT:
                    g2.drawLine(3, 8, 13, 8);
                    g2.drawLine(13, 8, 9, 4);
                    g2.drawLine(13, 8, 9, 12);
                    break;
                case INFO:
                    g2.drawOval(1, 1, 14, 14);
                    g2.drawLine(8, 7, 8, 11);
                    g2.fillOval(7, 4, 2, 2);
                    break;
                case WARNING: {
                    Path2D p = new Path2D.Float();
                    p.moveTo(8, 1.5f);
                    p.lineTo(15, 14);
                    p.lineTo(1, 14);
                    p.closePath();
                    g2.draw(p);
                    g2.drawLine(8, 6, 8, 9);
                    g2.fillOval(7, 11, 2, 2);
                    break;
                }
                case USERS:
                    // Một người phía trước và một người phía sau bên phải, như icon trong Figma
                    g2.drawOval(2, 2, 6, 6);
                    g2.draw(new Arc2D.Float(0.5f, 10, 9, 8.5f, 0, 180, Arc2D.OPEN));
                    g2.draw(new Arc2D.Float(8, 2, 5.5f, 6, -60, 150, Arc2D.OPEN));
                    g2.draw(new Arc2D.Float(9.5f, 10, 6, 8.5f, 0, 90, Arc2D.OPEN));
                    break;
                case USER_PLUS:
                    g2.drawOval(3, 2, 6, 6);
                    g2.draw(new Arc2D.Float(1, 10, 10, 8, 0, 180, Arc2D.OPEN));
                    g2.drawLine(13, 4, 13, 9);
                    g2.drawLine(11, 6, 15, 6);
                    break;
                case LOCK:
                    g2.draw(new RoundRectangle2D.Float(3, 7, 10, 8, 2, 2));
                    g2.draw(new Arc2D.Float(5, 2, 6, 8, 0, 180, Arc2D.OPEN));
                    g2.drawLine(5, 6, 5, 7);
                    g2.drawLine(11, 6, 11, 7);
                    break;
                case USER:
                    g2.drawOval(5, 2, 6, 6);
                    g2.draw(new Arc2D.Float(2.5f, 10, 11, 9, 0, 180, Arc2D.OPEN));
                    break;
                case ARROW_DOWN:
                    g2.drawLine(8, 3, 8, 13);
                    g2.drawLine(8, 13, 4, 9);
                    g2.drawLine(8, 13, 12, 9);
                    break;
                case ARROW_UP:
                    g2.drawLine(8, 3, 8, 13);
                    g2.drawLine(8, 3, 4, 7);
                    g2.drawLine(8, 3, 12, 7);
                    break;
                case MORE:
                    g2.fill(new java.awt.geom.Ellipse2D.Float(6.8f, 2f, 2.4f, 2.4f));
                    g2.fill(new java.awt.geom.Ellipse2D.Float(6.8f, 6.8f, 2.4f, 2.4f));
                    g2.fill(new java.awt.geom.Ellipse2D.Float(6.8f, 11.6f, 2.4f, 2.4f));
                    break;
                case CHART:
                    // Trục dọc + trục ngang và ba cột như icon biểu đồ trong Figma
                    g2.drawLine(2, 2, 2, 14);
                    g2.drawLine(2, 14, 14, 14);
                    g2.drawLine(6, 11, 6, 8);
                    g2.drawLine(9, 11, 9, 4);
                    g2.drawLine(12, 11, 12, 7);
                    break;
                case LOGOUT: {
                    Path2D door = new Path2D.Float();
                    door.moveTo(7, 2);
                    door.lineTo(3, 2);
                    door.lineTo(3, 14);
                    door.lineTo(7, 14);
                    g2.draw(door);
                    g2.drawLine(7, 8, 14, 8);
                    g2.drawLine(11, 5, 14, 8);
                    g2.drawLine(11, 11, 14, 8);
                    break;
                }
                default:
                    break;
            }
            g2.dispose();
        }
    }
}
