package vn.chat.admin.gui.statistics;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.labels.StandardCategoryItemLabelGenerator;
import org.jfree.chart.labels.StandardCategoryToolTipGenerator;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.LineAndShapeRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.data.category.DefaultCategoryDataset;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Khung chung cho biểu đồ theo 12 tháng (A06, A09): chọn năm, ba ô tóm tắt và biểu đồ JFreeChart.
 * Trục hoành luôn đủ 12 tháng, tháng không có dữ liệu vẫn hiển thị giá trị 0.
 * Phân công: [TV3]
 */
abstract class MonthlyChartPanel extends JPanel {

    static final String[] MONTH_LABELS = {"T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "T9", "T10", "T11", "T12"};

    /** Dữ liệu hiển thị cho một năm. */
    static final class ChartData {
        final int[] values;
        final String[][] tiles; // mỗi phần tử {nhãn, giá trị, ghi chú}

        ChartData(int[] values, String[][] tiles) {
            this.values = values;
            this.tiles = tiles;
        }
    }

    private final JComboBox<Integer> cboYear;
    private final JPanel tilesRow = new JPanel(new GridLayout(1, 3, 16, 0));
    private final ChartPanel chartPanel;
    private final JLabel lblChartTitle = new JLabel();

    MonthlyChartPanel(String pageTitle) {
        setLayout(new BorderLayout());
        JPanel page = AdminUi.page();

        JPanel north = new JPanel();
        north.setOpaque(false);
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        JPanel header = AdminUi.header(pageTitle, this::reloadYears);
        header.setAlignmentX(LEFT_ALIGNMENT);
        north.add(header);
        north.add(Box.createVerticalStrut(30));

        // Thẻ chọn năm (ADM-06.01, ADM-09.01)
        AdminUi.RoundedPanel filter = AdminUi.card(new BorderLayout());
        filter.setBorder(new EmptyBorder(14, 16, 14, 16));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel lblYear = AdminUi.fieldLabel("Năm thống kê");
        lblYear.setBorder(new EmptyBorder(0, 0, 0, 18));
        cboYear = AdminUi.combo(new Integer[0]);
        cboYear.setPreferredSize(new Dimension(160, AdminUi.FIELD_HEIGHT));
        cboYear.addActionListener(e -> render());
        left.add(lblYear);
        left.add(cboYear);
        JLabel hint = AdminUi.mutedLabel(axisHint());
        filter.add(left, BorderLayout.WEST);
        filter.add(hint, BorderLayout.EAST);
        filter.setAlignmentX(LEFT_ALIGNMENT);
        filter.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
        north.add(filter);
        north.add(Box.createVerticalStrut(16));

        tilesRow.setOpaque(false);
        tilesRow.setAlignmentX(LEFT_ALIGNMENT);
        tilesRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 92));
        tilesRow.setPreferredSize(new Dimension(10, 92));
        north.add(tilesRow);
        page.add(north, BorderLayout.NORTH);

        // Thẻ biểu đồ
        AdminUi.RoundedPanel chartCard = AdminUi.card(new BorderLayout(0, 8));
        chartCard.setBorder(new EmptyBorder(14, 16, 12, 16));
        lblChartTitle.setFont(AdminUi.bold(13.5f));
        lblChartTitle.setForeground(AdminUi.TEXT);
        chartCard.add(lblChartTitle, BorderLayout.NORTH);
        chartPanel = new ChartPanel(buildChart(new int[12]));
        chartPanel.setBackground(AdminUi.CARD);
        chartPanel.setPopupMenu(null);
        chartPanel.setDomainZoomable(false);
        chartPanel.setRangeZoomable(false);
        chartPanel.setMinimumDrawWidth(200);
        chartPanel.setMinimumDrawHeight(160);
        chartPanel.setMaximumDrawWidth(2400);
        chartPanel.setMaximumDrawHeight(1600);
        chartCard.add(chartPanel, BorderLayout.CENTER);
        page.add(chartCard, BorderLayout.CENTER);

        add(page, BorderLayout.CENTER);
    }

    /** Gọi ở cuối constructor của lớp con, sau khi BUS đã sẵn sàng. */
    protected final void init() {
        reloadYears();
    }

    protected abstract List<Integer> loadYears();

    protected abstract ChartData loadData(int year);

    protected abstract String seriesName();

    protected abstract String chartTitle(int year);

    protected abstract String axisHint();

    /** true: biểu đồ cột; false: biểu đồ đường. */
    protected abstract boolean useBars();

    private void reloadYears() {
        Integer current = (Integer) cboYear.getSelectedItem();
        List<Integer> years = loadYears();
        DefaultComboBoxModel<Integer> model = new DefaultComboBoxModel<>();
        for (int i = years.size() - 1; i >= 0; i--) {
            model.addElement(years.get(i));
        }
        cboYear.setModel(model);
        int thisYear = LocalDate.now().getYear();
        cboYear.setSelectedItem(current != null && years.contains(current) ? current
                : (years.contains(thisYear) ? thisYear : model.getElementAt(0)));
        render();
    }

    private void render() {
        Integer year = (Integer) cboYear.getSelectedItem();
        if (year == null) {
            return;
        }
        ChartData data = loadData(year);
        lblChartTitle.setText(chartTitle(year));
        chartPanel.setChart(buildChart(data.values));
        tilesRow.removeAll();
        for (String[] t : data.tiles) {
            tilesRow.add(tile(t[0], t[1], t[2]));
        }
        tilesRow.revalidate();
        tilesRow.repaint();
    }

    private JPanel tile(String label, String value, String note) {
        AdminUi.RoundedPanel p = AdminUi.card(new BorderLayout(0, 4));
        p.setBorder(new EmptyBorder(12, 16, 12, 16));
        JLabel l = AdminUi.mutedLabel(label);
        JLabel v = new JLabel(value);
        v.setFont(AdminUi.bold(22));
        v.setForeground(AdminUi.TEXT);
        JLabel n = new JLabel(note);
        n.setFont(AdminUi.font(11.5f));
        n.setForeground(AdminUi.ACCENT);
        p.add(l, BorderLayout.NORTH);
        p.add(v, BorderLayout.CENTER);
        p.add(n, BorderLayout.SOUTH);
        return p;
    }

    private JFreeChart buildChart(int[] values) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (int i = 0; i < 12; i++) {
            dataset.addValue(Integer.valueOf(values[i]), seriesName(), MONTH_LABELS[i]);
        }
        JFreeChart chart = useBars()
                ? ChartFactory.createBarChart(null, "Tháng", seriesName(), dataset, PlotOrientation.VERTICAL, false, true, false)
                : ChartFactory.createLineChart(null, "Tháng", seriesName(), dataset, PlotOrientation.VERTICAL, false, true, false);
        chart.setBackgroundPaint(AdminUi.CARD);
        chart.setBorderVisible(false);
        chart.setAntiAlias(true);
        chart.setTextAntiAlias(true);

        CategoryPlot plot = chart.getCategoryPlot();
        plot.setBackgroundPaint(AdminUi.CARD);
        plot.setOutlineVisible(false);
        plot.setRangeGridlinesVisible(true);
        plot.setRangeGridlinePaint(AdminUi.LINE);
        plot.setRangeGridlineStroke(new BasicStroke(1f));
        plot.setDomainGridlinesVisible(false);

        Font tickFont = AdminUi.font(12);
        Font labelFont = AdminUi.bold(12);
        CategoryAxis x = plot.getDomainAxis();
        x.setTickLabelFont(tickFont);
        x.setTickLabelPaint(AdminUi.MUTED);
        x.setLabelFont(labelFont);
        x.setLabelPaint(AdminUi.MUTED);
        x.setAxisLinePaint(AdminUi.BORDER);
        x.setTickMarksVisible(false);
        x.setLowerMargin(0.02);
        x.setUpperMargin(0.02);
        x.setCategoryMargin(0.25);

        NumberAxis y = (NumberAxis) plot.getRangeAxis();
        y.setStandardTickUnits(NumberAxis.createIntegerTickUnits());
        y.setAutoRangeIncludesZero(true);
        y.setAutoRangeMinimumSize(5);
        y.setUpperMargin(0.15);
        y.setTickLabelFont(tickFont);
        y.setTickLabelPaint(AdminUi.MUTED);
        y.setLabelFont(labelFont);
        y.setLabelPaint(AdminUi.MUTED);
        y.setAxisLineVisible(false);
        y.setTickMarksVisible(false);

        StandardCategoryToolTipGenerator tooltip = new StandardCategoryToolTipGenerator(
                "{1}: {2}", NumberFormat.getIntegerInstance(new Locale("vi", "VN")));
        if (useBars()) {
            BarRenderer r = new BarRenderer();
            r.setBarPainter(new StandardBarPainter());
            r.setShadowVisible(false);
            r.setDrawBarOutline(false);
            r.setMaximumBarWidth(0.06);
            r.setItemMargin(0);
            r.setSeriesPaint(0, AdminUi.PRIMARY);
            r.setDefaultItemLabelsVisible(true);
            r.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
            r.setDefaultItemLabelFont(AdminUi.bold(11.5f));
            r.setDefaultItemLabelPaint(AdminUi.ACCENT);
            r.setDefaultToolTipGenerator(tooltip);
            plot.setRenderer(r);
        } else {
            LineAndShapeRenderer r = new LineAndShapeRenderer(true, true);
            r.setSeriesPaint(0, AdminUi.PRIMARY);
            r.setSeriesStroke(0, new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            r.setSeriesShape(0, new Ellipse2D.Double(-4.5, -4.5, 9, 9));
            r.setUseFillPaint(true);
            r.setDefaultFillPaint(AdminUi.CARD);
            r.setDefaultShapesFilled(true);
            r.setDrawOutlines(true);
            r.setUseOutlinePaint(false);
            r.setDefaultItemLabelsVisible(true);
            r.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
            r.setDefaultItemLabelFont(AdminUi.bold(11.5f));
            r.setDefaultItemLabelPaint(AdminUi.ACCENT);
            r.setDefaultToolTipGenerator(tooltip);
            plot.setRenderer(r);
        }
        return chart;
    }

    /** Ba ô tóm tắt dùng chung: tổng, tháng cao nhất, trung bình theo tháng. */
    static String[][] summaryTiles(int[] values, String totalLabel, String unit, int year) {
        int total = 0;
        int peak = 0;
        for (int i = 0; i < values.length; i++) {
            total += values[i];
            if (values[i] > values[peak]) {
                peak = i;
            }
        }
        int monthsCounted = year == LocalDate.now().getYear() ? LocalDate.now().getMonthValue() : 12;
        if (year > LocalDate.now().getYear()) {
            monthsCounted = 12;
        }
        double avg = monthsCounted == 0 ? 0 : (double) total / monthsCounted;
        String peakText = values[peak] == 0 ? "Chưa có" : "Tháng " + (peak + 1);
        String peakNote = values[peak] == 0 ? "Không có dữ liệu" : values[peak] + " " + unit;
        return new String[][]{
                {totalLabel, String.valueOf(total), "Năm " + year},
                {"Tháng cao nhất", peakText, peakNote},
                {"Trung bình mỗi tháng", String.format(new Locale("vi", "VN"), "%.1f", avg),
                        "Tính trên " + monthsCounted + " tháng"}
        };
    }
}
