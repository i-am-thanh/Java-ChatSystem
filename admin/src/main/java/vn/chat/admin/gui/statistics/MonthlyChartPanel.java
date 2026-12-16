package vn.chat.admin.gui.statistics;

import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.AxisLabelLocation;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.NumberTickUnit;
import org.jfree.chart.axis.ValueAxis;
import org.jfree.chart.labels.StandardCategoryItemLabelGenerator;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.renderer.category.BarPainter;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.CategoryItemRendererState;
import org.jfree.chart.ui.RectangleEdge;
import org.jfree.data.category.CategoryDataset;
import org.jfree.data.category.DefaultCategoryDataset;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.LayerUI;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RectangularShape;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.List;

/**
 * Khung chung cho biểu đồ theo 12 tháng (A06, A09), dựng theo Figma ChatMe Quản trị:
 * thẻ chọn năm (nhãn "Năm thống kê" + nút "Xem biểu đồ") và thẻ biểu đồ cột JFreeChart.
 * Trục hoành luôn đủ 12 tháng, tháng không có dữ liệu vẫn hiển thị giá trị 0.
 * Tháng hiện tại được in đậm; rê chuột vào một cột sẽ hiện thẻ thông tin của tháng đó.
 * Phân công: [TV3]
 */
abstract class MonthlyChartPanel extends JPanel {

    static final String[] MONTH_LABELS = {"T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "T9", "T10", "T11", "T12"};

    private static final Color BAR_HOVER = new Color(0xDE9E72);
    private static final Color GRID = new Color(0xEFE8E3);
    private static final int TIP_WIDTH = 200;
    private static final int TIP_HEIGHT = 96;

    private final JComboBox<Integer> cboYear;
    private final JButton btnView;
    private final JLabel lblYearTitle = new JLabel();
    private final JLabel lblSummary = new JLabel();
    private final JLabel lblUntil = new JLabel();
    private final MonthBarRenderer renderer = new MonthBarRenderer();
    private final ChartPanel chartPanel;
    private final JLayer<JComponent> chartLayer;

    /** Năm và số liệu đang hiển thị trên biểu đồ. */
    private int shownYear;
    private int[] shownValues = new int[12];
    /** Số thứ tự lần tải gần nhất; kết quả về muộn của lần cũ bị bỏ qua. */
    private int loadSeq;

    /** Kết quả một lần tải: danh sách năm (null nếu không tải lại) và số liệu 12 tháng của năm. */
    private record Snapshot(List<Integer> years, int year, int[] values) { }

    MonthlyChartPanel(String pageTitle) {
        setLayout(new BorderLayout());
        JPanel page = AdminUi.page();

        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        JPanel header = AdminUi.header(pageTitle, this::reloadYears);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(53));

        // Thẻ chọn năm (ADM-06.01, ADM-09.01): nhãn ở trên, ô chọn năm và nút "Xem biểu đồ"
        AdminUi.RoundedPanel filter = AdminUi.card(new GridBagLayout());
        filter.setBorder(new EmptyBorder(14, 16, 16, 16));
        cboYear = AdminUi.combo(new Integer[0]);
        cboYear.setPreferredSize(new Dimension(200, AdminUi.FIELD_HEIGHT));
        btnView = AdminUi.primaryButton("Xem biểu đồ");
        btnView.setPreferredSize(new Dimension(176, AdminUi.FIELD_HEIGHT));
        btnView.addActionListener(e -> render());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.insets = new Insets(0, 0, 8, 0);
        filter.add(AdminUi.fieldLabel("Năm thống kê"), c);
        c.gridy = 1;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 0, 16);
        filter.add(cboYear, c);
        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 0, 0);
        filter.add(btnView, c);
        filter.setAlignmentX(LEFT_ALIGNMENT);
        filter.setMaximumSize(new Dimension(Integer.MAX_VALUE, 88));
        north.add(filter);
        north.add(Box.createVerticalStrut(8));
        page.add(north, BorderLayout.NORTH);

        // Thẻ biểu đồ: "Năm 2026" + tổng bên phải, dòng chú thích trục dọc + "Đến ngày", rồi biểu đồ
        AdminUi.RoundedPanel chartCard = AdminUi.card(new BorderLayout(0, 6));
        chartCard.setBorder(new EmptyBorder(14, 16, 14, 16));
        JPanel cardHead = new JPanel(new GridLayout(2, 1, 0, 8));
        cardHead.setOpaque(false);
        JPanel row1 = new JPanel(new BorderLayout());
        row1.setOpaque(false);
        lblYearTitle.setFont(AdminUi.bold(16));
        lblYearTitle.setForeground(AdminUi.TEXT);
        lblSummary.setFont(AdminUi.bold(12.5f));
        lblSummary.setForeground(AdminUi.TEXT);
        row1.add(lblYearTitle, BorderLayout.WEST);
        row1.add(lblSummary, BorderLayout.EAST);
        JPanel row2 = new JPanel(new BorderLayout());
        row2.setOpaque(false);
        JLabel caption = new JLabel(axisCaption());
        caption.setFont(AdminUi.font(12));
        caption.setForeground(AdminUi.MUTED);
        if (axisInfo() != null) {
            caption.setIcon(new AdminUi.LineIcon(AdminUi.LineIcon.Kind.INFO, AdminUi.MUTED, 14));
            caption.setHorizontalTextPosition(SwingConstants.LEADING);
            caption.setIconTextGap(14);
            caption.setToolTipText(axisInfo());
        }
        lblUntil.setFont(AdminUi.font(11.5f));
        lblUntil.setForeground(AdminUi.MUTED);
        lblUntil.setBorder(new EmptyBorder(0, 0, 0, 8));
        row2.add(caption, BorderLayout.WEST);
        row2.add(lblUntil, BorderLayout.EAST);
        cardHead.add(row1);
        cardHead.add(row2);
        chartCard.add(cardHead, BorderLayout.NORTH);

        chartPanel = new ChartPanel(buildChart(new int[12]));
        chartPanel.setOpaque(false);
        chartPanel.setBackground(AdminUi.CARD);
        chartPanel.setPopupMenu(null);
        chartPanel.setDisplayToolTips(false);
        chartPanel.setDomainZoomable(false);
        chartPanel.setRangeZoomable(false);
        chartPanel.setMinimumDrawWidth(200);
        chartPanel.setMinimumDrawHeight(160);
        chartPanel.setMaximumDrawWidth(2400);
        chartPanel.setMaximumDrawHeight(1600);
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setHovered(columnAt(e.getX()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHovered(-1);
            }
        };
        chartPanel.addMouseMotionListener(hover);
        chartPanel.addMouseListener(hover);
        chartCard.add(chartPanel, BorderLayout.CENTER);

        // Lớp phủ vẽ thẻ thông tin tháng đang rê chuột, được phép đè lên phần đầu thẻ biểu đồ
        chartLayer = new JLayer<>(chartCard, new TooltipLayer());
        page.add(chartLayer, BorderLayout.CENTER);

        add(page, BorderLayout.CENTER);
    }

    /** Gọi ở cuối constructor của lớp con, sau khi BUS đã sẵn sàng. */
    protected final void init() {
        reloadYears();
    }

    protected abstract List<Integer> loadYears();

    protected abstract int[] loadValues(int year);

    /** Chữ bên phải tiêu đề "Năm ...", ví dụ "Tổng: 12". */
    protected abstract String summaryText(int year, int[] values);

    /** Chú thích trục dọc ở góc trên bên trái biểu đồ. */
    protected abstract String axisCaption();

    /** Giải thích cho icon (i) cạnh chú thích trục dọc; null nếu không cần. */
    protected abstract String axisInfo();

    /** Dòng số liệu trong thẻ thông tin, ví dụ "12 đăng ký". */
    protected abstract String valueText(int value);

    /** Nút làm mới: tải lại danh sách năm (dữ liệu có thể đã sang năm mới) rồi vẽ năm đang chọn. */
    private void reloadYears() {
        load(true);
    }

    /** Nút "Xem biểu đồ": vẽ năm đang chọn. */
    private void render() {
        load(false);
    }

    /** Gọi BUS ngoài EDT (chế độ server có thể chậm), rồi cập nhật giao diện trên EDT. */
    private void load(boolean withYears) {
        Integer selected = (Integer) cboYear.getSelectedItem();
        if (!withYears && selected == null) {
            return;
        }
        int request = ++loadSeq;
        setLoading(true);
        BackgroundLoad.run(() -> {
            List<Integer> years = withYears ? loadYears() : null;
            int year = withYears ? pickYear(years, selected) : selected;
            return new Snapshot(years, year, loadValues(year));
        }, snapshot -> {
            if (request != loadSeq) {
                return;
            }
            setLoading(false);
            if (snapshot.years() != null) {
                applyYears(snapshot.years(), snapshot.year());
            }
            showYear(snapshot.year(), snapshot.values());
        }, error -> {
            if (request != loadSeq) {
                return;
            }
            setLoading(false);
            lblSummary.setText("Không tải được dữ liệu");
            AdminUi.showError(this, BackgroundLoad.message(error));
        });
    }

    /** Giữ năm đang chọn nếu còn trong danh sách, nếu không chọn năm hiện tại, cuối cùng là năm mới nhất. */
    private static int pickYear(List<Integer> years, Integer current) {
        int thisYear = LocalDate.now().getYear();
        if (years == null || years.isEmpty()) {
            return current != null ? current : thisYear;
        }
        if (current != null && years.contains(current)) {
            return current;
        }
        return years.contains(thisYear) ? thisYear : years.get(years.size() - 1);
    }

    private void applyYears(List<Integer> years, int selectedYear) {
        DefaultComboBoxModel<Integer> model = new DefaultComboBoxModel<>();
        for (int i = years.size() - 1; i >= 0; i--) {
            model.addElement(years.get(i));
        }
        if (model.getIndexOf(selectedYear) < 0) {
            model.insertElementAt(selectedYear, 0);
        }
        cboYear.setModel(model);
        cboYear.setSelectedItem(selectedYear);
    }

    private void setLoading(boolean loading) {
        btnView.setEnabled(!loading);
        cboYear.setEnabled(!loading);
        if (loading) {
            lblSummary.setText("Đang tải...");
        }
    }

    private void showYear(int year, int[] values) {
        shownYear = year;
        shownValues = values;
        lblYearTitle.setText("Năm " + year);
        lblSummary.setText(summaryText(year, shownValues));
        LocalDate today = LocalDate.now();
        if (year == today.getYear()) {
            lblUntil.setText("Đến " + AdminUi.formatDate(today));
        } else if (year < today.getYear()) {
            lblUntil.setText("Đủ 12 tháng");
        } else {
            lblUntil.setText("Chưa diễn ra");
        }
        renderer.hovered = -1;
        chartPanel.setChart(buildChart(shownValues));
        chartLayer.repaint();
    }

    /** Tháng đang diễn ra của năm đang xem (0 - 11), -1 nếu không thuộc năm hiện tại. */
    private int currentMonthIndex() {
        LocalDate today = LocalDate.now();
        return shownYear == today.getYear() ? today.getMonthValue() - 1 : -1;
    }

    private boolean isFutureMonth(int index) {
        LocalDate today = LocalDate.now();
        return shownYear > today.getYear() || (shownYear == today.getYear() && index > today.getMonthValue() - 1);
    }

    private JFreeChart buildChart(int[] values) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        int max = 0;
        for (int i = 0; i < 12; i++) {
            dataset.addValue(Integer.valueOf(values[i]), "value", MONTH_LABELS[i]);
            max = Math.max(max, values[i]);
        }

        CategoryAxis x = new CategoryAxis("Tháng");
        x.setTickLabelFont(AdminUi.font(12));
        x.setTickLabelPaint(AdminUi.MUTED);
        x.setLabelFont(AdminUi.font(11.5f));
        x.setLabelPaint(AdminUi.MUTED);
        x.setLabelLocation(AxisLabelLocation.HIGH_END);
        x.setAxisLineVisible(false);
        x.setTickMarksVisible(false);
        x.setLowerMargin(0.021);
        x.setUpperMargin(0.021);
        x.setCategoryMargin(0.45);
        int current = currentMonthIndex();
        if (current >= 0) {
            x.setTickLabelFont(MONTH_LABELS[current], AdminUi.bold(12));
            x.setTickLabelPaint(MONTH_LABELS[current], AdminUi.ACCENT);
        }

        // Trục dọc chia 5 khoảng đều, bước là số nguyên (vd. 0-15 bước 3, 0-10 bước 2)
        int step = Math.max(1, (int) Math.ceil(max * 1.1 / 5.0));
        NumberAxis y = new NumberAxis(null);
        y.setRange(0, step * 5.0);
        y.setTickUnit(new NumberTickUnit(step));
        y.setTickLabelFont(AdminUi.font(11.5f));
        y.setTickLabelPaint(AdminUi.MUTED);
        y.setAxisLineVisible(false);
        y.setTickMarksVisible(false);

        renderer.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
        renderer.setDefaultItemLabelsVisible(true);
        renderer.setShadowVisible(false);
        renderer.setDrawBarOutline(false);
        renderer.setBarPainter(new RoundedBarPainter());
        renderer.setItemLabelAnchorOffset(5);

        CategoryPlot plot = new CategoryPlot(dataset, x, y, renderer);
        plot.setBackgroundPaint(AdminUi.CARD);
        plot.setOutlineVisible(false);
        plot.setRangeGridlinesVisible(true);
        plot.setRangeGridlinePaint(GRID);
        plot.setRangeGridlineStroke(new BasicStroke(1f));
        plot.setDomainGridlinesVisible(false);
        plot.setAxisOffset(new org.jfree.chart.ui.RectangleInsets(0, 0, 0, 0));

        JFreeChart chart = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, plot, false);
        chart.setBackgroundPaint(AdminUi.CARD);
        chart.setBorderVisible(false);
        chart.setAntiAlias(true);
        chart.setTextAntiAlias(true);
        chart.setPadding(new org.jfree.chart.ui.RectangleInsets(10, 0, 0, 8));
        return chart;
    }

    /** Cột (0 - 11) nằm dưới tọa độ x của chuột trên ChartPanel, -1 nếu ở ngoài. */
    private int columnAt(int mouseX) {
        Rectangle2D area = chartPanel.getScreenDataArea();
        if (area == null || chartPanel.getChart() == null) {
            return -1;
        }
        CategoryPlot plot = chartPanel.getChart().getCategoryPlot();
        CategoryAxis axis = plot.getDomainAxis();
        for (int i = 0; i < 12; i++) {
            double mid = axis.getCategoryMiddle(i, 12, area, plot.getDomainAxisEdge());
            double half = area.getWidth() / 24.0;
            if (mouseX >= mid - half && mouseX < mid + half) {
                return i;
            }
        }
        return -1;
    }

    private void setHovered(int index) {
        if (renderer.hovered == index) {
            return;
        }
        renderer.hovered = index;
        chartPanel.getChart().fireChartChanged();
        chartLayer.repaint();
    }

    /** Hình chữ nhật (tọa độ ChartPanel) của dải nền tháng đang rê chuột; null nếu không có. */
    private Rectangle2D hoverBand() {
        int i = renderer.hovered;
        Rectangle2D area = chartPanel.getScreenDataArea();
        if (i < 0 || area == null) {
            return null;
        }
        CategoryPlot plot = chartPanel.getChart().getCategoryPlot();
        double mid = plot.getDomainAxis().getCategoryMiddle(i, 12, area, plot.getDomainAxisEdge());
        double top = plot.getRangeAxis().valueToJava2D(shownValues[i], area, plot.getRangeAxisEdge()) - 32;
        return new Rectangle2D.Double(mid - 23, top, 46, area.getMaxY() + 10 - top);
    }

    /** Bộ vẽ cột: nền dải cho tháng đang rê chuột, vạch mảnh cho tháng bằng 0, tháng tương lai nhạt màu. */
    private final class MonthBarRenderer extends BarRenderer {
        int hovered = -1;

        @Override
        public Paint getItemPaint(int row, int column) {
            if (column == hovered) {
                return BAR_HOVER;
            }
            return isFutureMonth(column) ? AdminUi.BORDER : AdminUi.PRIMARY;
        }

        @Override
        public Paint getItemLabelPaint(int row, int column) {
            if (isFutureMonth(column)) {
                return AdminUi.PLACEHOLDER;
            }
            return shownValues[column] > 0 ? AdminUi.TEXT : AdminUi.MUTED;
        }

        @Override
        public Font getItemLabelFont(int row, int column) {
            return shownValues[column] > 0 ? AdminUi.bold(12) : AdminUi.font(11.5f);
        }

        @Override
        public void drawItem(Graphics2D g2, CategoryItemRendererState state, Rectangle2D dataArea,
                             CategoryPlot plot, CategoryAxis domainAxis, ValueAxis rangeAxis,
                             CategoryDataset dataset, int row, int column, int pass) {
            Graphics2D g = (Graphics2D) g2.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double mid = domainAxis.getCategoryMiddle(column, 12, dataArea, plot.getDomainAxisEdge());
            double base = rangeAxis.valueToJava2D(0, dataArea, plot.getRangeAxisEdge());
            if (column == hovered) {
                double top = rangeAxis.valueToJava2D(shownValues[column], dataArea, plot.getRangeAxisEdge()) - 32;
                g.setColor(AdminUi.PRIMARY_SOFT);
                g.fill(new RoundRectangle2D.Double(mid - 23, top, 46, base + 10 - top, 8, 8));
            }
            if (shownValues[column] == 0) {
                double w = state.getBarWidth();
                g.setColor(isFutureMonth(column) ? AdminUi.BORDER : AdminUi.PRIMARY);
                if (isFutureMonth(column)) {
                    g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
                            new float[]{3f, 3f}, 0f));
                    g.draw(new Line2D.Double(mid - w / 2, base - 1, mid + w / 2, base - 1));
                } else {
                    g.fill(new Rectangle2D.Double(mid - w / 2, base - 2, w, 2));
                }
            }
            g.dispose();
            super.drawItem(g2, state, dataArea, plot, domainAxis, rangeAxis, dataset, row, column, pass);
        }
    }

    /** Cột bo tròn hai góc trên như Figma. */
    private static final class RoundedBarPainter implements BarPainter {
        @Override
        public void paintBar(Graphics2D g2, BarRenderer renderer, int row, int column,
                             RectangularShape bar, RectangleEdge base) {
            if (bar.getHeight() <= 0) {
                return;
            }
            Graphics2D g = (Graphics2D) g2.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(renderer.getItemPaint(row, column));
            double r = Math.min(5, bar.getHeight() / 2);
            Path2D p = new Path2D.Double();
            p.moveTo(bar.getMinX(), bar.getMaxY());
            p.lineTo(bar.getMinX(), bar.getMinY() + r);
            p.quadTo(bar.getMinX(), bar.getMinY(), bar.getMinX() + r, bar.getMinY());
            p.lineTo(bar.getMaxX() - r, bar.getMinY());
            p.quadTo(bar.getMaxX(), bar.getMinY(), bar.getMaxX(), bar.getMinY() + r);
            p.lineTo(bar.getMaxX(), bar.getMaxY());
            p.closePath();
            g.fill(p);
            g.dispose();
        }

        @Override
        public void paintBarShadow(Graphics2D g2, BarRenderer renderer, int row, int column,
                                   RectangularShape bar, RectangleEdge base, boolean pegShadow) {
            // Không vẽ bóng
        }
    }

    /** Thẻ thông tin của tháng đang rê chuột: "Tháng 11/2026", số liệu, trạng thái của tháng. */
    private final class TooltipLayer extends LayerUI<JComponent> {
        @Override
        public void paint(Graphics g, JComponent c) {
            super.paint(g, c);
            int i = renderer.hovered;
            Rectangle2D band = hoverBand();
            if (i < 0 || band == null) {
                return;
            }
            Point tip = SwingUtilities.convertPoint(chartPanel, (int) Math.round(band.getCenterX()),
                    (int) Math.round(band.getMinY()), c);
            int x = Math.max(16, Math.min(tip.x - TIP_WIDTH / 2, c.getWidth() - 16 - TIP_WIDTH));
            int y = Math.max(4, tip.y - TIP_HEIGHT - 6);
            int arrowY = y + TIP_HEIGHT;

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            // Bóng mờ và nền thẻ
            g2.setColor(new Color(0x30, 0x25, 0x1F, 22));
            g2.fill(new RoundRectangle2D.Float(x + 2, y + 4, TIP_WIDTH, TIP_HEIGHT, 20, 20));
            Path2D shape = new Path2D.Float();
            shape.append(new RoundRectangle2D.Float(x, y, TIP_WIDTH, TIP_HEIGHT, 20, 20), false);
            Path2D arrow = new Path2D.Float();
            arrow.moveTo(tip.x - 7, arrowY - 1);
            arrow.lineTo(tip.x, arrowY + 6);
            arrow.lineTo(tip.x + 7, arrowY - 1);
            arrow.closePath();
            g2.setColor(AdminUi.CARD);
            g2.fill(shape);
            g2.fill(arrow);
            g2.setColor(AdminUi.BORDER);
            g2.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, TIP_WIDTH - 1, TIP_HEIGHT - 1, 20, 20));
            g2.drawLine(tip.x - 7, arrowY - 1, tip.x, arrowY + 6);
            g2.drawLine(tip.x, arrowY + 6, tip.x + 7, arrowY - 1);
            g2.setColor(AdminUi.CARD);
            g2.drawLine(tip.x - 6, arrowY - 1, tip.x + 6, arrowY - 1);

            String status;
            if (isFutureMonth(i)) {
                status = "Chưa diễn ra";
            } else if (i == currentMonthIndex()) {
                status = "Đang diễn ra";
            } else {
                status = "Đã kết thúc";
            }
            g2.setColor(AdminUi.TEXT);
            g2.setFont(AdminUi.bold(12.5f));
            g2.drawString("Tháng " + (i + 1) + "/" + shownYear, x + 14, y + 25);
            g2.setFont(AdminUi.bold(18));
            g2.drawString(valueText(shownValues[i]), x + 14, y + 54);
            g2.setColor(AdminUi.MUTED);
            g2.setFont(AdminUi.font(12));
            g2.drawString(status, x + 14, y + 81);
            g2.dispose();
        }
    }
}
