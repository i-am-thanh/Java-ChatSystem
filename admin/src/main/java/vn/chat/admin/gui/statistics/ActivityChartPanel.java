package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;

import java.util.List;

/**
 * Màn hình A09 - Biểu đồ hoạt động (ADM-09.01, ADM-09.02).
 * Chọn năm, vẽ biểu đồ cột số người dùng có mở ứng dụng theo từng tháng (JFreeChart), dựng theo Figma A09.
 * Phân công: [TV3]
 */
public class ActivityChartPanel extends MonthlyChartPanel {

    private final StatisticsBUS statisticsBUS = new StatisticsBUS();

    public ActivityChartPanel() {
        super("Biểu đồ hoạt động");
        init();
    }

    @Override
    protected List<Integer> loadYears() {
        return statisticsBUS.getActivityYears();
    }

    @Override
    protected int[] loadValues(int year) {
        return statisticsBUS.getMonthlyActiveUsers(year);
    }

    @Override
    protected String summaryText(int year, int[] values) {
        // Một người mở app nhiều tháng chỉ tính một lần trong năm
        return "Trong năm: " + statisticsBUS.getYearlyActiveUsers(year) + " người";
    }

    @Override
    protected String axisCaption() {
        return "Số người mở app";
    }

    @Override
    protected String axisInfo() {
        return "Số người dùng khác nhau có mở ứng dụng trong tháng; mỗi người chỉ tính một lần mỗi tháng.";
    }

    @Override
    protected String valueText(int value) {
        return value + " người";
    }
}
