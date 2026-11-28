package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;

import java.util.List;

/**
 * Màn hình A06 - Biểu đồ đăng ký (ADM-06.01, ADM-06.02).
 * Chọn năm, vẽ biểu đồ cột số người đăng ký mới theo 12 tháng (JFreeChart), dựng theo Figma A06.
 * Phân công: [TV3]
 */
public class RegistrationChartPanel extends MonthlyChartPanel {

    private final StatisticsBUS statisticsBUS = new StatisticsBUS();

    public RegistrationChartPanel() {
        super("Biểu đồ đăng ký");
        init();
    }

    @Override
    protected List<Integer> loadYears() {
        return statisticsBUS.getRegistrationYears();
    }

    @Override
    protected int[] loadValues(int year) {
        return statisticsBUS.getMonthlyRegistrations(year);
    }

    @Override
    protected String summaryText(int year, int[] values) {
        int total = 0;
        for (int v : values) {
            total += v;
        }
        return "Tổng: " + total;
    }

    @Override
    protected String axisCaption() {
        return "Số người đăng ký";
    }

    @Override
    protected String axisInfo() {
        return null;
    }

    @Override
    protected String valueText(int value) {
        return value + " đăng ký";
    }
}
