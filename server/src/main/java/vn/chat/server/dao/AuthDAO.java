package vn.chat.server.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;
import java.util.Optional;

/** Adapter mock cho bước dựng TLS. Khi nối PostgreSQL, thay bằng DAO kiểm tra BCrypt. */
public final class AuthDAO {
    private final MockDatabase db;
    public AuthDAO(MockDatabase db) { this.db = db; }

    public Optional<User> authenticate(String username, String password) {
        return db.getUsers().stream()
                .filter(u -> u.getUsername().equalsIgnoreCase(username) && u.getPassword().equals(password))
                .findFirst();
    }
}
