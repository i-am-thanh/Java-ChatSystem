package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;
import vn.chat.common.enums.Gender;

import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.time.LocalDateTime;
import java.time.LocalDate;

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

    public enum InsertResult { INSERTED, USERNAME_EXISTS, EMAIL_EXISTS }

    /** V1: kiểm tra và thêm trong cùng khóa, tránh hai lần đăng ký trùng nhau. */
    public InsertResult insertUserIfUnique(User user) {
        synchronized (db) {
            if (db.getUsers().stream().anyMatch(u -> u.getUsername().equalsIgnoreCase(user.getUsername()))) {
                return InsertResult.USERNAME_EXISTS;
            }
            if (db.getUsers().stream().anyMatch(u -> u.getEmail().equalsIgnoreCase(user.getEmail()))) {
                return InsertResult.EMAIL_EXISTS;
            }
            user.setId(db.nextUserId());
            db.getUsers().add(user);
            return InsertResult.INSERTED;
        }
    }

    public boolean insertUser(User user) {
        return insertUserIfUnique(user) == InsertResult.INSERTED;
    }

    public Optional<User> findByEmail(String email) {
        return db.getUsers().stream().filter(u -> u.getEmail().equalsIgnoreCase(email)).findFirst();
    }

    public enum ResetResult { UPDATED, EMAIL_NOT_FOUND, DELIVERY_FAILED }

    /** V1: mail mock đồng bộ trong khóa dữ liệu; chỉ đổi mật khẩu khi gửi thành công. */
    public ResetResult resetPasswordAfterDelivery(String email, String password, BooleanSupplier delivery) {
        synchronized (db) {
            Optional<User> user = findByEmail(email);
            if (user.isEmpty()) return ResetResult.EMAIL_NOT_FOUND;
            if (Thread.currentThread().isInterrupted() || !delivery.getAsBoolean()) return ResetResult.DELIVERY_FAILED;
            user.get().setPassword(password);
            user.get().setUpdatedAt(LocalDateTime.now());
            return ResetResult.UPDATED;
        }
    }

    public Optional<User> findById(Long id) {
        return db.getUsers().stream().filter(u -> java.util.Objects.equals(u.getId(), id)).findFirst();
    }

    public enum UpdateResult { UPDATED, NOT_FOUND, DUPLICATE_EMAIL, DUPLICATE_USERNAME, WRONG_PASSWORD, UNCHANGED }

    public UpdateResult updateProfile(Long id, String fullName, String email, String address, LocalDate birthDate, Gender gender) {
        synchronized (db) {
            Optional<User> found = findById(id);
            if (found.isEmpty() || Thread.currentThread().isInterrupted()) return UpdateResult.NOT_FOUND;
            if (db.getUsers().stream().anyMatch(u -> !u.getId().equals(id) && u.getEmail().equalsIgnoreCase(email))) return UpdateResult.DUPLICATE_EMAIL;
            User user = found.get();
            user.setFullName(fullName); user.setEmail(email); user.setAddress(address);
            user.setDateOfBirth(birthDate); user.setGender(gender); user.setUpdatedAt(LocalDateTime.now());
            return UpdateResult.UPDATED;
        }
    }

    /** Tra cứu và ghi username cùng khóa; bước kiểm tra trước xác nhận chỉ đọc. */
    public UpdateResult changeUsername(Long id, String username, String currentPassword, boolean commit) {
        synchronized (db) {
            Optional<User> found = findById(id);
            if (found.isEmpty() || Thread.currentThread().isInterrupted()) return UpdateResult.NOT_FOUND;
            User user = found.get();
            if (!user.getPassword().equals(currentPassword)) return UpdateResult.WRONG_PASSWORD;
            if (user.getUsername().equalsIgnoreCase(username)) return UpdateResult.UNCHANGED;
            if (db.getUsers().stream().anyMatch(u -> !u.getId().equals(id) && u.getUsername().equalsIgnoreCase(username))) return UpdateResult.DUPLICATE_USERNAME;
            if (commit) { user.setUsername(username); user.setUpdatedAt(LocalDateTime.now()); }
            return UpdateResult.UPDATED;
        }
    }

    public UpdateResult changePassword(Long id, String currentPassword, String newPassword) {
        synchronized (db) {
            Optional<User> found = findById(id);
            if (found.isEmpty() || Thread.currentThread().isInterrupted()) return UpdateResult.NOT_FOUND;
            User user = found.get();
            if (!user.getPassword().equals(currentPassword)) return UpdateResult.WRONG_PASSWORD;
            user.setPassword(newPassword); user.setUpdatedAt(LocalDateTime.now());
            return UpdateResult.UPDATED;
        }
    }

    /** Contract cũ chỉ cập nhật trường hồ sơ, không ghi username/mật khẩu/trạng thái. */
    public boolean updateProfile(User user) {
        return updateProfile(user.getId(), user.getFullName(), user.getEmail(), user.getAddress(), user.getDateOfBirth(), user.getGender()) == UpdateResult.UPDATED;
    }
}
