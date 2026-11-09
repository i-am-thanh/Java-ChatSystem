package vn.chat.admin.bus;

import vn.chat.admin.dao.StatisticsDAO;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * StatisticsBUS - Xử lý nghiệp vụ thống kê đăng ký, bạn bè, hoạt động (A05-A09).
 * Phân công: [TV3] Phụ trách chính
 */
public class StatisticsBUS {

    private final StatisticsDAO statisticsDAO = new StatisticsDAO();

    public List<User> getNewRegistrations(LocalDate from, LocalDate to) {
        // TODO: [TV3] Danh sách người dùng đăng ký mới trong khoảng thời gian (A05)
        return statisticsDAO.findNewUsers(from, to);
    }

    public Map<LocalDate, Integer> getRegistrationChartData(LocalDate from, LocalDate to) {
        // TODO: [TV3] Dữ liệu biểu đồ đăng ký mới theo ngày (A06)
        return statisticsDAO.countRegistrationsByDay(from, to);
    }

    public Map<String, Integer> getFriendDistribution(long userId) {
        // TODO: [TV3] Thống kê bạn bè trực tiếp và bạn của bạn 2-step (A07)
        return statisticsDAO.calculateFriendDistribution(userId);
    }

    public Map<Integer, Integer> getActivityByHour(LocalDate date) {
        // TODO: [TV3] Thống kê số lượng hoạt động theo từng giờ trong ngày (A08, A09)
        return statisticsDAO.countActivityByHour(date);
    }
}
