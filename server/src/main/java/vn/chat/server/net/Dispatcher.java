package vn.chat.server.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.chat.common.enums.UserRole;
import vn.chat.common.protocol.*;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.session.SessionManager;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bộ điều phối request tập trung của Server V2:
 * - Định tuyến theo command tới handler của TV1, TV2, TV3.
 * - Kiểm tra phiên đăng nhập (NFR-11) và quyền Quản trị viên (NFR-12) trước khi gọi handler.
 * - Chuẩn hóa response lỗi, không để rò rỉ stack trace hay thông tin nhạy cảm.
 * Phân công: [TV3].
 */
public final class Dispatcher {

    public enum Access {
        PUBLIC,
        AUTHENTICATED,
        ADMIN
    }

    private record Route(Access access, RequestHandler handler) {
    }

    private final Map<String, Route> routes = new ConcurrentHashMap<>();

    public void registerPublic(String command, RequestHandler handler) {
        register(command, Access.PUBLIC, handler);
    }

    public void registerAuthenticated(String command, RequestHandler handler) {
        register(command, Access.AUTHENTICATED, handler);
    }

    public void registerAdmin(String command, RequestHandler handler) {
        register(command, Access.ADMIN, handler);
    }

    public void register(String command, Access access, RequestHandler handler) {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("Command must not be blank");
        }
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(handler, "handler");
        routes.put(command, new Route(access, handler));
    }

    public Packet dispatch(RequestContext context, Packet request) {
        Objects.requireNonNull(context, "context");
        if (request == null || request.type() != Packet.Type.REQUEST) {
            throw new IllegalArgumentException("Expected REQUEST packet");
        }
        String id = request.id();
        Route route = routes.get(request.command());
        if (route == null) {
            return Packet.error(id, ErrorCodes.UNKNOWN_COMMAND, "Lệnh không được hỗ trợ: " + request.command());
        }

        // Kiểm tra phiên và quyền ở Server (NFR-11, NFR-12)
        if (route.access() == Access.AUTHENTICATED || route.access() == Access.ADMIN) {
            var session = context.session();
            if (session.isEmpty()) {
                return Packet.error(id, ErrorCodes.UNAUTHENTICATED, "Vui lòng đăng nhập trước khi thực hiện thao tác này.");
            }
            if (route.access() == Access.ADMIN && session.get().role() != UserRole.ADMIN) {
                return Packet.error(id, ErrorCodes.FORBIDDEN, "Chức năng này yêu cầu quyền quản trị viên.");
            }
        }

        try {
            Packet response = route.handler().handle(context, request);
            if (response == null || response.type() != Packet.Type.RESPONSE) {
                return Packet.error(id, ErrorCodes.INTERNAL_ERROR, "Phản hồi nội bộ không hợp lệ.");
            }
            return response;
        } catch (IllegalArgumentException e) {
            return Packet.error(id, ErrorCodes.INVALID_REQUEST, safeMessage(e, "Dữ liệu yêu cầu không hợp lệ."));
        } catch (SecurityException e) {
            return Packet.error(id, ErrorCodes.FORBIDDEN, safeMessage(e, "Không có quyền thực hiện thao tác này."));
        } catch (Exception e) {
            System.err.println("Handler error for " + request.command() + ": " + e.getClass().getSimpleName());
            return Packet.error(id, ErrorCodes.INTERNAL_ERROR, "Lỗi xử lý nội bộ trên server.");
        }
    }

    /**
     * Khởi tạo Dispatcher mặc định Mốc 0: gắn sẵn PING, LOGIN, WHOAMI, LOGOUT (dùng AuthBUS của TV1)
     * và ADMIN_PING để kiểm chứng phân quyền Admin (NFR-12) trên kênh TLS + ServerConnection.
     */
    public static Dispatcher createDefault(AuthBUS auth, SessionManager sessions) {
        Objects.requireNonNull(auth, "auth");
        Objects.requireNonNull(sessions, "sessions");
        Dispatcher dispatcher = new Dispatcher();

        dispatcher.registerPublic(Commands.PING, (ctx, req) -> {
            JsonObject payload = new JsonObject();
            payload.addProperty("pong", true);
            payload.addProperty("serverTime", Instant.now().toString());
            return Packet.ok(req.id(), payload);
        });

        dispatcher.registerPublic(Commands.LOGIN, (ctx, req) -> {
            JsonObject p = req.payload();
            String username = optionalString(p, "username");
            String password = optionalString(p, "password");
            AuthResponse res = auth.handle(ctx.connectionId(), new AuthRequest(Commands.LOGIN, username, password));
            return mapAuthResponse(req.id(), res);
        });

        dispatcher.registerAuthenticated(Commands.WHOAMI, (ctx, req) -> {
            AuthResponse res = auth.handle(ctx.connectionId(), new AuthRequest(Commands.WHOAMI, null, null));
            return mapAuthResponse(req.id(), res);
        });

        dispatcher.registerPublic(Commands.LOGOUT, (ctx, req) -> {
            auth.handle(ctx.connectionId(), new AuthRequest(Commands.LOGOUT, null, null));
            JsonObject payload = new JsonObject();
            payload.addProperty("loggedOut", true);
            return Packet.ok(req.id(), payload);
        });

        dispatcher.registerAdmin(Commands.ADMIN_PING, (ctx, req) -> {
            var identity = ctx.requireSession();
            JsonObject payload = new JsonObject();
            payload.addProperty("ok", true);
            payload.addProperty("role", identity.role().name());
            payload.addProperty("username", identity.username());
            return Packet.ok(req.id(), payload);
        });

        return dispatcher;
    }

    private static Packet mapAuthResponse(String requestId, AuthResponse res) {
        if (res == null || res.code() == null) {
            return Packet.error(requestId, ErrorCodes.INTERNAL_ERROR, "Không nhận được phản hồi xác thực.");
        }
        if (res.code() == AuthResponse.Code.OK) {
            JsonObject payload = new JsonObject();
            if (res.session() != null) {
                JsonObject session = new JsonObject();
                session.addProperty("sessionId", res.session().sessionId());
                session.addProperty("userId", res.session().userId());
                session.addProperty("username", res.session().username());
                session.addProperty("role", res.session().role().name());
                payload.add("session", session);
            }
            return Packet.ok(requestId, payload);
        }
        return Packet.error(requestId, res.code().name(), authErrorMessage(res.code()));
    }

    private static String authErrorMessage(AuthResponse.Code code) {
        return switch (code) {
            case INVALID_REQUEST -> "Thiếu thông tin đăng nhập hợp lệ.";
            case INVALID_CREDENTIALS -> "Tên đăng nhập hoặc mật khẩu không đúng.";
            case LOCKED_ACCOUNT -> "Tài khoản đã bị khóa.";
            case ALREADY_AUTHENTICATED -> "Kết nối này đã đăng nhập.";
            case UNAUTHENTICATED -> "Phiên chưa được xác thực.";
            case UNKNOWN_COMMAND -> "Lệnh không được hỗ trợ.";
            default -> "Yêu cầu xác thực không thành công.";
        };
    }

    private static String optionalString(JsonObject obj, String key) {
        if (obj == null) {
            return null;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) {
            return null;
        }
        return el.getAsString();
    }

    private static String safeMessage(Exception e, String fallback) {
        String msg = e.getMessage();
        return (msg == null || msg.isBlank()) ? fallback : msg;
    }
}
