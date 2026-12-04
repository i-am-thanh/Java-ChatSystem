package vn.chat.admin.dao;

import com.google.gson.JsonObject;
import vn.chat.admin.net.AdminRuntime;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tầng truy xuất dữ liệu Lịch sử đăng nhập toàn hệ thống phía Admin (A02).
 * Khi {@link AdminRuntime#enabled()}: đọc từ server (ADMIN_LOGIN_HISTORY_LIST, ADMIN_USER_LOGIN_HISTORY).
 * Phân công: [TV1] - Hỗ trợ hoàn thiện: [TV3]
 */
public class LoginHistoryDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<LoginHistory> findAll() {
        if (AdminRuntime.enabled()) {
            return fetchAll(null, null);
        }
        return new ArrayList<>(db.getLoginHistories());
    }

    /** Lấy toàn bộ nhật ký từ server; khoảng ngày (nếu có) được lọc ngay trên server. */
    private List<LoginHistory> fetchAll(LocalDateTime from, LocalDateTime to) {
        JsonObject payload = AdminRuntime.data("sort", "TIME_DESC",
                "fromDate", from == null ? null : from.toLocalDate(),
                "toDate", to == null ? null : to.toLocalDate());
        List<LoginHistory> result = new ArrayList<>();
        for (JsonObject item : AdminRuntime.allPages("ADMIN_LOGIN_HISTORY_LIST", payload, "histories")) {
            result.add(AdminRuntime.toLoginHistory(item));
        }
        return result;
    }

    public List<LoginHistory> findLoginHistories(Long userId, LocalDateTime from, LocalDateTime to) {
        List<LoginHistory> source;
        if (AdminRuntime.enabled()) {
            if (userId != null) {
                source = new ArrayList<>();
                for (JsonObject item : AdminRuntime.allPages("ADMIN_USER_LOGIN_HISTORY", AdminRuntime.data("userId", userId), "histories")) {
                    source.add(AdminRuntime.toLoginHistory(item));
                }
            } else {
                source = fetchAll(from, to);
            }
        } else {
            source = db.getLoginHistories();
        }
        return source.stream()
                .filter(lh -> userId == null || (lh.getUserId() != null && lh.getUserId().equals(userId)))
                .filter(lh -> from == null || (lh.getLoginTime() != null && !lh.getLoginTime().isBefore(from)))
                .filter(lh -> to == null || (lh.getLoginTime() != null && !lh.getLoginTime().isAfter(to)))
                .toList();
    }

    public synchronized boolean addLoginHistory(LoginHistory history) {
        if (history == null) return false;
        if (AdminRuntime.enabled()) {
            return false; // Server tự ghi login_history khi người dùng đăng nhập.
        }
        if (history.getId() == null) {
            history.setId(db.nextLoginHistoryId());
        }
        if (history.getLoginTime() == null) {
            history.setLoginTime(LocalDateTime.now());
        }
        return db.getLoginHistories().add(history);
    }
}
