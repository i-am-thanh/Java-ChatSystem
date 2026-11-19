package vn.chat.admin.bus;

import vn.chat.admin.dao.LoginHistoryDAO;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * LoginHistoryBUS - Xử lý nghiệp vụ tra cứu, tìm kiếm và sắp xếp nhật ký đăng nhập (A02 - ADM-02.01, ADM-02.02).
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class LoginHistoryBUS {

    public enum SortOption {
        TIME_DESC("Thời gian: Mới nhất"),
        TIME_ASC("Thời gian: Cũ nhất"),
        NAME_ASC("Họ tên: A-Z"),
        NAME_DESC("Họ tên: Z-A"),
        USERNAME_ASC("Username: A-Z");

        private final String label;

        SortOption(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final LoginHistoryDAO loginHistoryDAO = new LoginHistoryDAO();

    public List<LoginHistory> getAllLoginHistories() {
        return loginHistoryDAO.findAll();
    }

    public List<LoginHistory> getLoginHistories(Long userId, LocalDateTime from, LocalDateTime to) {
        return loginHistoryDAO.findLoginHistories(userId, from, to);
    }

    /**
     * Tra cứu nhật ký đăng nhập theo từ khóa, khoảng ngày đăng nhập và sắp xếp.
     */
    public List<LoginHistory> searchLoginHistories(String query, LocalDate from, LocalDate to, SortOption sort) {
        LocalDateTime start = from != null ? from.atStartOfDay() : null;
        LocalDateTime end = to != null ? to.atTime(LocalTime.MAX) : null;

        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("Ngày bắt đầu không được lớn hơn ngày kết thúc");
        }

        List<LoginHistory> list = loginHistoryDAO.findLoginHistories(null, start, end);

        // Lọc theo từ khóa (username, họ tên, IP)
        if (query != null && !query.isBlank()) {
            String norm = AdminUi.normalize(query);
            list = list.stream()
                    .filter(h -> (h.getUsername() != null && AdminUi.normalize(h.getUsername()).contains(norm))
                            || (h.getFullName() != null && AdminUi.normalize(h.getFullName()).contains(norm))
                            || (h.getIpAddress() != null && h.getIpAddress().contains(query.trim()))
                            || (h.getDeviceInfo() != null && AdminUi.normalize(h.getDeviceInfo()).contains(norm)))
                    .toList();
        }

        List<LoginHistory> result = new ArrayList<>(list);
        Comparator<LoginHistory> comparator = switch (sort != null ? sort : SortOption.TIME_DESC) {
            case TIME_ASC -> Comparator.comparing(LoginHistory::getLoginTime, Comparator.nullsLast(Comparator.naturalOrder()));
            case NAME_ASC -> Comparator.comparing((LoginHistory h) -> h.getFullName() != null ? AdminUi.normalize(h.getFullName()) : "", String.CASE_INSENSITIVE_ORDER);
            case NAME_DESC -> Comparator.comparing((LoginHistory h) -> h.getFullName() != null ? AdminUi.normalize(h.getFullName()) : "", String.CASE_INSENSITIVE_ORDER).reversed();
            case USERNAME_ASC -> Comparator.comparing((LoginHistory h) -> h.getUsername() != null ? h.getUsername().toLowerCase() : "", String.CASE_INSENSITIVE_ORDER);
            case TIME_DESC -> Comparator.comparing(LoginHistory::getLoginTime, Comparator.nullsLast(Comparator.reverseOrder()));
        };
        result.sort(comparator);
        return result;
    }
}
