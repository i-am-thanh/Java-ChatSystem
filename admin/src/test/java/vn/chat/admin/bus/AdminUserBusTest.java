package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("A01 - AdminUserBUS Unit Tests")
class AdminUserBusTest {

    private AdminUserBUS adminUserBUS;

    @BeforeEach
    void setUp() {
        MockDataSeeder.seedIfEmpty();
        adminUserBUS = new AdminUserBUS();
    }

    @Test
    @DisplayName("Lấy toàn bộ danh sách người dùng thành công")
    void testGetAllUsers() {
        List<User> list = adminUserBUS.getAllUsers();
        assertNotNull(list);
        assertTrue(list.size() >= 26, "Hệ thống phải có ít nhất 26 người dùng khởi tạo ban đầu");
    }

    @Test
    @DisplayName("Tìm kiếm người dùng theo username và họ tên không phân biệt hoa thường và dấu tiếng Việt")
    void testSearchUsers() {
        List<User> result = adminUserBUS.searchUsers("nguyen", null, AdminUserBUS.SortOption.NAME_ASC);
        assertFalse(result.isEmpty(), "Phải tìm thấy người dùng có họ Nguyễn");
        assertTrue(result.stream().anyMatch(u -> u.getUsername().contains("nguyen") || u.getFullName().toLowerCase().contains("nguyễn")));

        List<User> byEmail = adminUserBUS.searchUsers("admin@chat.vn", null, null);
        assertEquals(1, byEmail.size());
        assertEquals("admin", byEmail.get(0).getUsername());
    }

    @Test
    @DisplayName("Tìm riêng theo họ tên hoặc riêng theo username")
    void testSearchBySingleField() {
        // "admin" chỉ có trong username / email của tài khoản quản trị, họ tên là "Quản Trị Viên ..."
        assertTrue(adminUserBUS.searchUsers("admin", AdminUserBUS.SearchField.FULL_NAME, null, null).isEmpty());
        List<User> byUsername = adminUserBUS.searchUsers("admin", AdminUserBUS.SearchField.USERNAME, null, null);
        assertTrue(byUsername.stream().anyMatch(u -> u.getUsername().equals("admin")));
        assertTrue(byUsername.stream().allMatch(u -> u.getUsername().toLowerCase().contains("admin")));

        List<User> byName = adminUserBUS.searchUsers("nguyen van", AdminUserBUS.SearchField.FULL_NAME, null, null);
        assertFalse(byName.isEmpty());
        assertTrue(byName.stream().allMatch(u -> u.getFullName().startsWith("Nguyễn Văn")));
    }

    @Test
    @DisplayName("Lọc người dùng theo trạng thái hoạt động và bị khóa")
    void testFilterByStatus() {
        List<User> activeList = adminUserBUS.searchUsers("", AccountStatus.ACTIVE, null);
        assertFalse(activeList.isEmpty());
        assertTrue(activeList.stream().allMatch(u -> u.getStatus() == AccountStatus.ACTIVE));

        List<User> lockedList = adminUserBUS.searchUsers("", AccountStatus.LOCKED, null);
        assertNotNull(lockedList);
        assertTrue(lockedList.stream().allMatch(u -> u.getStatus() == AccountStatus.LOCKED));
    }

    @Test
    @DisplayName("Sắp xếp người dùng theo họ tên A-Z và Z-A")
    void testSortByName() {
        List<User> asc = adminUserBUS.searchUsers("", null, AdminUserBUS.SortOption.NAME_ASC);
        assertFalse(asc.isEmpty());

        List<User> desc = adminUserBUS.searchUsers("", null, AdminUserBUS.SortOption.NAME_DESC);
        assertFalse(desc.isEmpty());
        assertNotEquals(asc.get(0).getFullName(), desc.get(0).getFullName());
    }

    @Test
    @DisplayName("Thêm người dùng mới hợp lệ thành công")
    void testCreateUserSuccess() {
        String testUser = "testuser_" + System.currentTimeMillis();
        User user = new User();
        user.setUsername(testUser);
        user.setFullName("Người Dùng Thử Nghiệm");
        user.setEmail(testUser + "@example.com");
        user.setPassword("StrongPass@123");
        user.setAddress("Hà Nội");
        user.setDateOfBirth(LocalDate.of(2000, 5, 20));
        user.setGender(Gender.MALE);

        boolean created = adminUserBUS.createUser(user);
        assertTrue(created);

        Optional<User> found = adminUserBUS.getUserByUsername(testUser);
        assertTrue(found.isPresent());
        assertEquals("Người Dùng Thử Nghiệm", found.get().getFullName());
    }

    @Test
    @DisplayName("Thêm người dùng trùng username hoặc email phải ném ngoại lệ")
    void testCreateUserDuplicateThrows() {
        User user = new User();
        user.setUsername("admin");
        user.setFullName("Admin Trùng");
        user.setEmail("unique_email@chat.vn");
        user.setPassword("Pass@123");

        assertThrows(IllegalArgumentException.class, () -> adminUserBUS.createUser(user));

        User user2 = new User();
        user2.setUsername("unique_user_99");
        user2.setFullName("Admin Trùng Email");
        user2.setEmail("admin@chat.vn");
        user2.setPassword("Pass@123");

        assertThrows(IllegalArgumentException.class, () -> adminUserBUS.createUser(user2));
    }

    @Test
    @DisplayName("Cập nhật thông tin người dùng thành công")
    void testUpdateUser() {
        Optional<User> u2Opt = adminUserBUS.getUserById(2L);
        assertTrue(u2Opt.isPresent());
        User u2 = u2Opt.get();
        String originalName = u2.getFullName();

        u2.setFullName("Tên Đã Cập Nhật");
        boolean ok = adminUserBUS.updateUser(u2);
        assertTrue(ok);

        User updated = adminUserBUS.getUserById(2L).orElseThrow();
        assertEquals("Tên Đã Cập Nhật", updated.getFullName());

        // Khôi phục
        u2.setFullName(originalName);
        adminUserBUS.updateUser(u2);
    }

    @Test
    @DisplayName("Đặt lại mật khẩu cho người dùng thành công")
    void testResetPassword() {
        boolean ok = adminUserBUS.resetPassword(2L, "NewSecret@2026");
        assertTrue(ok);
        User u2 = adminUserBUS.getUserById(2L).orElseThrow();
        assertEquals("NewSecret@2026", u2.getPassword());

        assertThrows(IllegalArgumentException.class, () -> adminUserBUS.resetPassword(2L, "weak"));
    }

    @Test
    @DisplayName("Khóa và mở khóa người dùng")
    void testLockAndUnlock() {
        boolean lockOk = adminUserBUS.lockOrUnlockUser(2L, true);
        assertTrue(lockOk);
        assertEquals(AccountStatus.LOCKED, adminUserBUS.getUserById(2L).orElseThrow().getStatus());

        boolean unlockOk = adminUserBUS.lockOrUnlockUser(2L, false);
        assertTrue(unlockOk);
        assertEquals(AccountStatus.ACTIVE, adminUserBUS.getUserById(2L).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Không cho phép xóa tài khoản Quản trị viên tối cao (ID 1)")
    void testDeleteSuperAdminBlocked() {
        assertThrows(IllegalArgumentException.class, () -> adminUserBUS.deleteUser(1L));
    }

    @Test
    @DisplayName("Lấy danh sách bạn bè và lịch sử đăng nhập của người dùng")
    void testFriendsAndHistory() {
        List<User> friends = adminUserBUS.getUserFriends(1L);
        assertNotNull(friends);

        List<LoginHistory> histories = adminUserBUS.getUserLoginHistories(1L);
        assertNotNull(histories);
        assertFalse(histories.isEmpty(), "Admin phải có ít nhất 1 bản ghi lịch sử đăng nhập được tạo sẵn");
    }
}
