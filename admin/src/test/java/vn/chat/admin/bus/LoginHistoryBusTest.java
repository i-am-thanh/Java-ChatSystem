package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("A02 - LoginHistoryBUS Unit Tests")
class LoginHistoryBusTest {

    private LoginHistoryBUS loginHistoryBUS;

    @BeforeEach
    void setUp() {
        MockDataSeeder.seedIfEmpty();
        loginHistoryBUS = new LoginHistoryBUS();
    }

    @Test
    @DisplayName("Lấy toàn bộ lịch sử đăng nhập thành công")
    void testGetAllLoginHistories() {
        List<LoginHistory> all = loginHistoryBUS.getAllLoginHistories();
        assertNotNull(all);
        assertFalse(all.isEmpty(), "Mock database phải có sẵn dữ liệu lịch sử đăng nhập");
    }

    @Test
    @DisplayName("Tìm kiếm lịch sử đăng nhập theo username, họ tên hoặc IP")
    void testSearchByKeyword() {
        List<LoginHistory> byAdmin = loginHistoryBUS.searchLoginHistories("admin", null, null, null);
        assertFalse(byAdmin.isEmpty());
        assertTrue(byAdmin.stream().allMatch(h -> h.getUsername().contains("admin") || h.getFullName().toLowerCase().contains("quản trị viên")));

        List<LoginHistory> byIp = loginHistoryBUS.searchLoginHistories("127.0.0.1", null, null, null);
        assertNotNull(byIp);
    }

    @Test
    @DisplayName("Lọc lịch sử đăng nhập theo khoảng thời gian hợp lệ")
    void testFilterByDateRange() {
        LocalDate today = LocalDate.now();
        LocalDate past = today.minusMonths(3);
        List<LoginHistory> inRange = loginHistoryBUS.searchLoginHistories("", past, today.plusDays(1), null);
        assertNotNull(inRange);
    }

    @Test
    @DisplayName("Khoảng thời gian sai (ngày bắt đầu lớn hơn ngày kết thúc) phải ném ngoại lệ")
    void testInvalidDateRangeThrows() {
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);
        assertThrows(IllegalArgumentException.class, () ->
                loginHistoryBUS.searchLoginHistories("", tomorrow, today, null));
    }

    @Test
    @DisplayName("Sắp xếp lịch sử đăng nhập theo thời gian mới nhất / cũ nhất")
    void testSorting() {
        List<LoginHistory> desc = loginHistoryBUS.searchLoginHistories("", null, null, LoginHistoryBUS.SortOption.TIME_DESC);
        assertFalse(desc.isEmpty());
        if (desc.size() > 1) {
            assertTrue(desc.get(0).getLoginTime().isAfter(desc.get(desc.size() - 1).getLoginTime())
                    || desc.get(0).getLoginTime().isEqual(desc.get(desc.size() - 1).getLoginTime()));
        }

        List<LoginHistory> asc = loginHistoryBUS.searchLoginHistories("", null, null, LoginHistoryBUS.SortOption.TIME_ASC);
        assertFalse(asc.isEmpty());
        if (asc.size() > 1) {
            assertTrue(asc.get(0).getLoginTime().isBefore(asc.get(asc.size() - 1).getLoginTime())
                    || asc.get(0).getLoginTime().isEqual(asc.get(asc.size() - 1).getLoginTime()));
        }
    }
}
