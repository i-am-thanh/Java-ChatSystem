package vn.chat.admin.dao;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;

import java.util.List;

public class AdminUserDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findAllUsers() {
        return db.getUsers();
    }

    public boolean updateUserStatus(long userId, boolean lock) {
        return db.getUsers().stream()
                .filter(u -> u.getId() == userId)
                .findFirst()
                .map(u -> {
                    u.setStatus(lock ? AccountStatus.LOCKED : AccountStatus.ACTIVE);
                    return true;
                }).orElse(false);
    }

    public boolean resetPassword(long userId, String newPassword) {
        return db.getUsers().stream()
                .filter(u -> u.getId() == userId)
                .findFirst()
                .map(u -> {
                    u.setPassword(newPassword);
                    return true;
                }).orElse(false);
    }
}
