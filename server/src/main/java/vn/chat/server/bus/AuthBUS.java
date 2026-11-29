package vn.chat.server.bus;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.protocol.AuthRequest;
import vn.chat.common.protocol.AuthResponse;
import vn.chat.server.dao.AuthDAO;
import vn.chat.server.session.SessionManager;
import java.util.UUID;
import static vn.chat.common.protocol.AuthResponse.Code.*;

public final class AuthBUS {
    private final AuthDAO accounts;
    private final SessionManager sessions;

    public AuthBUS(AuthDAO accounts, SessionManager sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    public AuthResponse handle(UUID connectionId, AuthRequest request) {
        if (request == null || request.command() == null) return AuthResponse.of(INVALID_REQUEST);
        return switch (request.command()) {
            case "LOGIN" -> login(connectionId, request);
            case "WHOAMI" -> sessions.find(connectionId)
                    .map(s -> new AuthResponse(OK, s)).orElseGet(() -> AuthResponse.of(UNAUTHENTICATED));
            case "LOGOUT" -> {
                sessions.remove(connectionId);
                yield AuthResponse.of(OK);
            }
            default -> AuthResponse.of(UNKNOWN_COMMAND);
        };
    }

    private AuthResponse login(UUID connectionId, AuthRequest request) {
        if (sessions.find(connectionId).isPresent()) return AuthResponse.of(ALREADY_AUTHENTICATED);
        if (request.username() == null || request.username().isBlank() || request.username().length() > 50
                || request.password() == null || request.password().isEmpty() || request.password().length() > 1024)
            return AuthResponse.of(INVALID_REQUEST);
        var account = accounts.authenticate(request.username().trim(), request.password());
        if (account.isEmpty()) return AuthResponse.of(INVALID_CREDENTIALS);
        var user = account.get();
        if (user.getStatus() != AccountStatus.ACTIVE) return AuthResponse.of(LOCKED_ACCOUNT);
        return new AuthResponse(OK, sessions.open(connectionId, user.getId(), user.getUsername(), user.getRole()));
    }
}
