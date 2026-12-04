package vn.chat.admin.dao;

import com.google.gson.JsonObject;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Friendship;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Tầng truy xuất dữ liệu Quản lý người dùng phía Admin (A01).
 * Khi {@link AdminRuntime#enabled()} (Mốc 1 V2): gọi các lệnh ADMIN_USER_* trên server PostgreSQL;
 * ngược lại dùng MockDatabase như V1 (xem trước giao diện, kiểm thử).
 * Phân công: [TV1] - Hỗ trợ hoàn thiện: [TV3]
 */
public class AdminUserDAO {

    /** Bộ nhớ đệm ngắn cho danh sách người dùng để một thao tác không gọi lặp lại server nhiều lần. */
    private static final long CACHE_MILLIS = 2_000;
    private static volatile List<User> remoteCache;
    private static volatile long remoteCacheAt;

    private final MockDatabase db = MockDatabase.getInstance();

    private static boolean remote() {
        return AdminRuntime.enabled();
    }

    /** Xóa bộ nhớ đệm sau mọi thao tác ghi (thêm, sửa, khóa, xóa...). */
    public static void invalidateCache() {
        remoteCache = null;
    }

    private List<User> users() {
        if (!remote()) {
            return db.getUsers();
        }
        List<User> cached = remoteCache;
        if (cached != null && System.currentTimeMillis() - remoteCacheAt < CACHE_MILLIS) {
            return cached;
        }
        List<User> fetched = new ArrayList<>();
        for (JsonObject item : AdminRuntime.allPages("ADMIN_USER_LIST", AdminRuntime.data("sort", "CREATED_DESC"), "users")) {
            fetched.add(AdminRuntime.toUser(item));
        }
        remoteCache = Collections.unmodifiableList(fetched);
        remoteCacheAt = System.currentTimeMillis();
        return remoteCache;
    }

    public List<User> findAllUsers() {
        return remote() ? new ArrayList<>(users()) : db.getUsers();
    }

    public Optional<User> findUserById(long userId) {
        return users().stream()
                .filter(u -> u.getId() != null && u.getId() == userId)
                .findFirst();
    }

    public Optional<User> findByUsername(String username) {
        if (username == null) return Optional.empty();
        return users().stream()
                .filter(u -> u.getUsername() != null && u.getUsername().equalsIgnoreCase(username.trim()))
                .findFirst();
    }

    public Optional<User> findByEmail(String email) {
        if (email == null) return Optional.empty();
        return users().stream()
                .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email.trim()))
                .findFirst();
    }

    public synchronized boolean insertUser(User user) {
        if (user == null || user.getUsername() == null || user.getEmail() == null) {
            return false;
        }
        if (remote()) {
            JsonObject result = AdminRuntime.call("ADMIN_USER_CREATE", AdminRuntime.data(
                    "username", user.getUsername(), "fullName", user.getFullName(), "email", user.getEmail(),
                    "password", user.getPassword(), "address", blankToNull(user.getAddress()),
                    "birthDate", user.getDateOfBirth(), "gender", user.getGender() == null ? null : user.getGender().name(),
                    "role", user.getRole() == null ? null : user.getRole().name()));
            invalidateCache();
            User created = AdminRuntime.toUser(result.getAsJsonObject("user"));
            user.setId(created.getId());
            user.setCreatedAt(created.getCreatedAt());
            user.setUpdatedAt(created.getUpdatedAt());
            user.setStatus(created.getStatus());
            user.setPassword(null);
            return true;
        }
        if (findByUsername(user.getUsername()).isPresent() || findByEmail(user.getEmail()).isPresent()) {
            return false;
        }
        user.setId(db.nextUserId());
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(LocalDateTime.now());
        }
        if (user.getUpdatedAt() == null) {
            user.setUpdatedAt(LocalDateTime.now());
        }
        if (user.getStatus() == null) {
            user.setStatus(AccountStatus.ACTIVE);
        }
        return db.getUsers().add(user);
    }

    public synchronized boolean updateUser(User user) {
        if (user == null || user.getId() == null) return false;
        if (remote()) {
            AdminRuntime.call("ADMIN_USER_UPDATE", AdminRuntime.data(
                    "userId", user.getId(), "fullName", user.getFullName(), "email", user.getEmail(),
                    "address", blankToNull(user.getAddress()), "birthDate", user.getDateOfBirth(),
                    "gender", user.getGender() == null ? null : user.getGender().name()));
            invalidateCache();
            return true;
        }
        Optional<User> found = findUserById(user.getId());
        if (found.isEmpty()) return false;

        User existing = found.get();
        // Kiểm tra trùng email với tài khoản khác
        if (user.getEmail() != null && !user.getEmail().equalsIgnoreCase(existing.getEmail())) {
            boolean emailTaken = db.getUsers().stream()
                    .anyMatch(u -> !Objects.equals(u.getId(), user.getId()) && u.getEmail() != null
                            && u.getEmail().equalsIgnoreCase(user.getEmail().trim()));
            if (emailTaken) return false;
        }

        existing.setFullName(user.getFullName());
        existing.setEmail(user.getEmail());
        existing.setAddress(user.getAddress());
        existing.setDateOfBirth(user.getDateOfBirth());
        existing.setGender(user.getGender());
        existing.setUpdatedAt(LocalDateTime.now());
        return true;
    }

    public synchronized boolean updateUserStatus(long userId, boolean lock) {
        if (remote()) {
            AdminRuntime.call("ADMIN_USER_SET_STATUS", AdminRuntime.data("userId", userId, "status", lock ? "LOCKED" : "ACTIVE"));
            invalidateCache();
            return true;
        }
        return db.getUsers().stream()
                .filter(u -> u.getId() != null && u.getId() == userId)
                .findFirst()
                .map(u -> {
                    u.setStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                    u.setUpdatedAt(LocalDateTime.now());
                    return true;
                }).orElse(false);
    }

    public synchronized boolean resetPassword(long userId, String newPassword) {
        if (newPassword == null || newPassword.isBlank()) return false;
        if (remote()) {
            AdminRuntime.call("ADMIN_USER_RESET_PASSWORD", AdminRuntime.data("userId", userId, "newPassword", newPassword));
            invalidateCache();
            return true;
        }
        return db.getUsers().stream()
                .filter(u -> u.getId() != null && u.getId() == userId)
                .findFirst()
                .map(u -> {
                    u.setPassword(newPassword);
                    u.setUpdatedAt(LocalDateTime.now());
                    return true;
                }).orElse(false);
    }

    public synchronized boolean deleteUser(long userId) {
        // Không cho phép xóa tài khoản admin hệ thống
        if (remote()) {
            // Server tự chặn xóa chính mình và xóa quản trị viên cuối cùng.
            AdminRuntime.call("ADMIN_USER_DELETE", AdminRuntime.data("userId", userId));
            invalidateCache();
            return true;
        }
        if (userId == 1L) return false;
        return db.getUsers().removeIf(u -> u.getId() != null && u.getId() == userId);
    }

    public List<User> findFriendsOfUser(long userId) {
        if (remote()) {
            List<User> friends = new ArrayList<>();
            for (JsonObject item : AdminRuntime.allPages("ADMIN_USER_FRIENDS", AdminRuntime.data("userId", userId), "friends")) {
                friends.add(AdminRuntime.toUser(item));
            }
            return friends;
        }
        List<Long> friendIds = db.getFriendships().stream()
                .filter(f -> f.contains(userId))
                .map(f -> f.getOtherUserId(userId))
                .filter(Objects::nonNull)
                .toList();

        return db.getUsers().stream()
                .filter(u -> friendIds.contains(u.getId()))
                .toList();
    }

    public List<LoginHistory> findLoginHistoriesOfUser(long userId) {
        if (remote()) {
            List<LoginHistory> histories = new ArrayList<>();
            for (JsonObject item : AdminRuntime.allPages("ADMIN_USER_LOGIN_HISTORY", AdminRuntime.data("userId", userId), "histories")) {
                histories.add(AdminRuntime.toLoginHistory(item));
            }
            return histories;
        }
        return db.getLoginHistories().stream()
                .filter(lh -> lh.getUserId() != null && lh.getUserId().equals(userId))
                .sorted((a, b) -> b.getLoginTime().compareTo(a.getLoginTime()))
                .toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
