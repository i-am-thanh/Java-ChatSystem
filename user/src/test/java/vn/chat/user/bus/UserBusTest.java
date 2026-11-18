package vn.chat.user.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.model.User;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("User App Starter Smoke Tests")
class UserBusTest {

    private AccountBUS accountBUS;

    @BeforeEach
    void setUp() {
        MockDataSeeder.seedIfEmpty();
        accountBUS = new AccountBUS();
    }

    @Test
    @DisplayName("Khởi tạo AccountBUS và đăng nhập cơ bản thành công")
    void testBasicLogin() {
        Optional<User> user = accountBUS.login("nguyenvana", "Pass@123");
        assertTrue(user.isPresent(), "Người dùng nguyenvana phải tồn tại trong dữ liệu khởi tạo");
    }

    @Test
    @DisplayName("Đăng nhập với mật khẩu sai phải trả về rỗng")
    void testWrongPassword() {
        Optional<User> user = accountBUS.login("nguyenvana", "wrong_password");
        assertFalse(user.isPresent(), "Mật khẩu sai không được phép đăng nhập");
    }

    @Test
    @DisplayName("Tài khoản bị khóa không được chuyển sang màn hình chính")
    void testLockedAccount() {
        assertEquals(AccountBUS.LoginStatus.LOCKED_ACCOUNT,
                accountBUS.authenticate("nguyenlocked", "Pass@123").status());
        assertTrue(accountBUS.login("nguyenlocked", "Pass@123").isEmpty());
    }

    @Test
    @DisplayName("Thông tin không đúng hoặc thiếu không trả về người dùng")
    void testInvalidLoginResult() {
        var wrong = accountBUS.authenticate("nguyenvana", "wrong_password");
        assertEquals(AccountBUS.LoginStatus.INVALID_CREDENTIALS, wrong.status());
        assertNull(wrong.user());
        assertEquals(AccountBUS.LoginStatus.INVALID_CREDENTIALS,
                accountBUS.authenticate(" ", "Pass@123").status());
    }
}
