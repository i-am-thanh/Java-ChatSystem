package vn.chat.admin.gui.statistics;

import vn.chat.admin.bus.StatisticsBUS;

import java.util.List;

/**
 * Màn hình A09 - Biểu đồ hoạt động (ADM-09.01, ADM-09.02).
 * Chọn năm, vẽ biểu đồ cột số người dùng có mở ứng dụng theo từng tháng (JFreeChart).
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
    protected ChartData loadData(int year) {
        int[] users = statisticsBUS.getMonthlyActiveUsers(year);
        int[] opens = statisticsBUS.getMonthlyAppOpens(year);
        String[][] tiles = summaryTiles(users, "Tổng lượt mở app", "người", year);
        int totalOpens = 0;
        for (int v : opens) {
            totalOpens += v;
        }
        // Ô đầu tiên hiển thị tổng lượt mở app của năm; hai ô sau tính theo số người hoạt động
        tiles[0] = new String[]{"Tổng lượt mở app", String.valueOf(totalOpens), "Năm " + year};
        tiles[2][0] = "Người hoạt động trung bình";
        return new ChartData(users, tiles);
    }

    @Override
    protected String seriesName() {
        return "Người dùng mở ứng dụng";
    }

    @Override
    protected String chartTitle(int year) {
        return "Số người dùng có mở ứng dụng theo tháng - năm " + year;
    }

    @Override
    protected String axisHint() {
        return "Trục ngang: tháng · Trục dọc: số người dùng có mở ứng dụng";
    }

    @Override
    protected boolean useBars() {
        return true;
    }
}
