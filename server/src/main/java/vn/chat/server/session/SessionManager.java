package vn.chat.server.session;

import vn.chat.common.protocol.AuthResponse.Identity;
import vn.chat.common.enums.UserRole;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Khóa là ID kết nối do server tạo, không nhận sessionId/userId từ client. */
public final class SessionManager {
    private final ConcurrentHashMap<UUID, Identity> sessions = new ConcurrentHashMap<>();

    public Identity open(UUID connectionId, long userId, String username, UserRole role) {
        Identity identity = new Identity(UUID.randomUUID().toString(), userId, username, role);
        if (sessions.putIfAbsent(connectionId, identity) != null)
            throw new IllegalStateException("Connection already authenticated");
        return identity;
    }

    public Optional<Identity> find(UUID connectionId) { return Optional.ofNullable(sessions.get(connectionId)); }
    public void remove(UUID connectionId) { sessions.remove(connectionId); }
    public int size() { return sessions.size(); }
}
