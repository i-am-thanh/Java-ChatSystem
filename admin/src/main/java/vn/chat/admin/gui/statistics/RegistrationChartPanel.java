package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;

import java.util.List;

/**
 * Màn hình A06 - Biểu đồ đăng ký (ADM-06.01, ADM-06.02).
 * Chọn năm, vẽ biểu đồ đường số người đăng ký mới theo 12 tháng (JFreeChart).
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
    protected ChartData loadData(int year) {
        int[] values = statisticsBUS.getMonthlyRegistrations(year);
        return new ChartData(values, summaryTiles(values, "Tổng đăng ký mới", "người", year));
    }

    @Override
    protected String seriesName() {
        return "Người đăng ký mới";
    }

    @Override
    protected String chartTitle(int year) {
        return "Số người đăng ký mới theo tháng - năm " + year;
    }

    @Override
    protected String axisHint() {
        return "Trục ngang: 12 tháng · Trục dọc: số người đăng ký mới";
    }

    @Override
    protected boolean useBars() {
        return false;
    }
}
