package vn.chat.admin.bus;

import vn.chat.admin.dao.LoginHistoryDAO;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LoginHistoryBUS - Xử lý nghiệp vụ tra cứu lịch sử đăng nhập hệ thống (A02).
 * Phân công: [TV1] Phụ trách chính
 */
public class LoginHistoryBUS {

    private final LoginHistoryDAO loginHistoryDAO = new LoginHistoryDAO();

    public List<LoginHistory> getLoginHistories(Long userId, LocalDateTime from, LocalDateTime to) {
        // TODO: [TV1] Lọc lịch sử đăng nhập theo người dùng và khoảng thời gian (A02)
        return loginHistoryDAO.findLoginHistories(userId, from, to);
    }
}
