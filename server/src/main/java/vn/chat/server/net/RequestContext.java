package vn.chat.server.net;

import vn.chat.common.enums.UserRole;
import vn.chat.common.protocol.AuthResponse.Identity;
import vn.chat.common.protocol.Packet;
import vn.chat.server.session.SessionManager;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ngữ cảnh của một yêu cầu client gửi lên Server (kết nối, phiên hiện tại và đầu đẩy event).
 * Phân công: [TV3].
 */
public final class RequestContext {

    private final UUID connectionId;
    private final SessionManager sessions;
    private final Consumer<Packet> eventSender;
    private final String remoteAddress;

    public RequestContext(UUID connectionId, SessionManager sessions, Consumer<Packet> eventSender) {
        this(connectionId, sessions, eventSender, "127.0.0.1");
    }

    public RequestContext(UUID connectionId, SessionManager sessions, Consumer<Packet> eventSender, String remoteAddress) {
        this.connectionId = Objects.requireNonNull(connectionId, "connectionId");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.eventSender = eventSender == null ? ignored -> { } : eventSender;
        this.remoteAddress = Objects.requireNonNull(remoteAddress);
    }

    public UUID connectionId() {
        return connectionId;
    }

    public String remoteAddress() { return remoteAddress; }

    public SessionManager sessions() {
        return sessions;
    }

    public Optional<Identity> session() {
        return sessions.find(connectionId);
    }

    public boolean isAuthenticated() {
        return session().isPresent();
    }

    public boolean isAdmin() {
        return session().map(s -> s.role() == UserRole.ADMIN).orElse(false);
    }

    public Identity requireSession() {
        return session().orElseThrow(() -> new IllegalStateException("UNAUTHENTICATED"));
    }

    public long userId() {
        return requireSession().userId();
    }

    /** Đẩy một Packet.event(...) trực tiếp xuống kết nối này. */
    public void sendEvent(Packet event) {
        Objects.requireNonNull(event, "event");
        if (event.type() != Packet.Type.EVENT) {
            throw new IllegalArgumentException("Only EVENT packets can be pushed");
        }
        eventSender.accept(event);
    }
}
