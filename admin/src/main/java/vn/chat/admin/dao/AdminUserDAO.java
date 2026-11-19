package vn.chat.admin.dao;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Friendship;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Tầng truy xuất dữ liệu Quản lý người dùng phía Admin (A01).
 * Phân công: [TV1] - Hỗ trợ hoàn thiện: [TV3]
 */
public class AdminUserDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findAllUsers() {
        return db.getUsers();
    }

    public Optional<User> findUserById(long userId) {
        return db.getUsers().stream()
                .filter(u -> u.getId() != null && u.getId() == userId)
                .findFirst();
    }

    public Optional<User> findByUsername(String username) {
        if (username == null) return Optional.empty();
        return db.getUsers().stream()
                .filter(u -> u.getUsername() != null && u.getUsername().equalsIgnoreCase(username.trim()))
                .findFirst();
    }

    public Optional<User> findByEmail(String email) {
        if (email == null) return Optional.empty();
        return db.getUsers().stream()
                .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email.trim()))
                .findFirst();
    }

    public synchronized boolean insertUser(User user) {
        if (user == null || user.getUsername() == null || user.getEmail() == null) {
            return false;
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
        // Không cho phép khóa tài khoản admin tối cao
        if (userId == 1L && lock) {
            return false;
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
        if (userId == 1L) return false;
        return db.getUsers().removeIf(u -> u.getId() != null && u.getId() == userId);
    }

    public List<User> findFriendsOfUser(long userId) {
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
        return db.getLoginHistories().stream()
                .filter(lh -> lh.getUserId() != null && lh.getUserId().equals(userId))
                .sorted((a, b) -> b.getLoginTime().compareTo(a.getLoginTime()))
                .toList();
    }
}
