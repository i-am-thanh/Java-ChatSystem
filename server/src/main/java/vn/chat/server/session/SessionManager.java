package vn.chat.server.session;

import vn.chat.common.protocol.AuthResponse.Identity;
import vn.chat.common.enums.UserRole;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Khóa là ID kết nối do server tạo, không nhận sessionId/userId từ client. */
public final class SessionManager {
    private final ConcurrentHashMap<UUID, Identity> sessions = new ConcurrentHashMap<>();
    private final Object[] userLocks = java.util.stream.IntStream.range(0, 64).mapToObj(i -> new Object()).toArray();
    private volatile Consumer<Identity> onRemoval = ignored -> { };

    public void onRemoval(Consumer<Identity> listener) { onRemoval = java.util.Objects.requireNonNull(listener); }
    public <T> T withUserLock(long userId, Supplier<T> action) {
        synchronized (userLocks[Math.floorMod(Long.hashCode(userId), userLocks.length)]) { return action.get(); }
    }

    public Identity open(UUID connectionId, long userId, String username, UserRole role) {
        Identity identity = new Identity(UUID.randomUUID().toString(), userId, username, role);
        if (sessions.putIfAbsent(connectionId, identity) != null)
            throw new IllegalStateException("Connection already authenticated");
        return identity;
    }

    public Optional<Identity> find(UUID connectionId) { return Optional.ofNullable(sessions.get(connectionId)); }
    public void remove(UUID connectionId) {
        Identity current = sessions.get(connectionId);
        if (current == null) return;
        withUserLock(current.userId(), () -> {
            Identity removed = sessions.remove(connectionId);
            if (removed != null) {
                try { onRemoval.accept(removed); }
                catch (RuntimeException e) { System.err.println("Session cleanup failed: " + e.getClass().getSimpleName()); }
            }
            return null;
        });
    }
    public long countForUser(long userId) { return sessions.values().stream().filter(s -> s.userId() == userId).count(); }
    public void updateUsername(long userId, String username) {
        withUserLock(userId, () -> {
            sessions.replaceAll((id, identity) -> identity.userId() == userId
                    ? new Identity(identity.sessionId(), identity.userId(), username, identity.role()) : identity);
            return null;
        });
    }
    public void removeUserSessions(long userId) {
        for (UUID connId : sessions.keySet()) {
            Identity id = sessions.get(connId);
            if (id != null && id.userId() == userId) {
                remove(connId);
            }
        }
    }
    public int size() { return sessions.size(); }
}
