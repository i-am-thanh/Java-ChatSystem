package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.model.User;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Admin App Starter Smoke Tests")
class AdminBusTest {

    private AdminUserBUS adminUserBUS;

    @BeforeEach
    void setUp() {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        adminUserBUS = new AdminUserBUS();
    }

    @Test
    @DisplayName("Khởi tạo AdminUserBUS và lấy danh sách người dùng thành công")
    void testGetAllUsers() {
        List<User> users = adminUserBUS.getAllUsers();
        assertNotNull(users, "Danh sách người dùng không được null");
        assertFalse(users.isEmpty(), "Danh sách người dùng ban đầu phải có dữ liệu khởi tạo");
    }

    @Test
    @DisplayName("Khóa tài khoản người dùng thường")
    void testLockUser() {
        User target = adminUserBUS.getAllUsers().stream()
                .filter(u -> u.getUsername().equals("nguyenvana")).findFirst().orElseThrow();
        boolean ok = adminUserBUS.lockOrUnlockUser(target.getId(), true);
        assertTrue(ok, "Thao tác khóa user phải thành công");
        assertEquals(AccountStatus.LOCKED, target.getStatus());
    }
}
