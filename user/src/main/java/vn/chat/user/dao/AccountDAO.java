package vn.chat.user.dao;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;

import java.util.Optional;

/**
 * AccountDAO - Tầng truy xuất dữ liệu tài khoản người dùng.
 * Phân công: [TV1] Phụ trách chính
 */
public class AccountDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public Optional<User> findByUsernameAndPassword(String username, String password) {
        // TODO: [TV1] Kết nối MockDatabase hoặc cơ sở dữ liệu PostgreSQL
        return db.getUsers().stream()
                .filter(u -> u.getUsername().equalsIgnoreCase(username) && u.getPassword().equals(password))
                .findFirst();
    }

    public boolean insertUser(User user) {
        // TODO: [TV1] Thêm người dùng mới vào database
        user.setId(db.nextUserId());
        return db.getUsers().add(user);
    }

    public boolean resetPassword(String email) {
        // TODO: [TV1] Reset mật khẩu người dùng
        return db.getUsers().stream()
                .filter(u -> u.getEmail().equalsIgnoreCase(email))
                .findFirst()
                .map(u -> {
                    u.setPassword("Reset@123");
                    return true;
                }).orElse(false);
    }

    public boolean updateProfile(User user) {
        // TODO: [TV1] Cập nhật thông tin người dùng
        return true;
    }
}
