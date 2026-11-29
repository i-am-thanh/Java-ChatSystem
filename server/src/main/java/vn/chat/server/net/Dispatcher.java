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
            return Packet.error(id, ErrorCodes.UNKNOWN_COMMAND, "Lenh khong duoc ho tro: " + request.command());
        }

        // Kiểm tra phiên và quyền ở Server (NFR-11, NFR-12)
        if (route.access() == Access.AUTHENTICATED || route.access() == Access.ADMIN) {
            var session = context.session();
            if (session.isEmpty()) {
                return Packet.error(id, ErrorCodes.UNAUTHENTICATED, "Vui long dang nhap truoc khi thuc hien thao tac nay.");
            }
            if (route.access() == Access.ADMIN && session.get().role() != UserRole.ADMIN) {
                return Packet.error(id, ErrorCodes.FORBIDDEN, "Chuc nang nay yeu cau quyen quan tri vien.");
            }
        }

        try {
            Packet response = route.handler().handle(context, request);
            if (response == null || response.type() != Packet.Type.RESPONSE) {
                return Packet.error(id, ErrorCodes.INTERNAL_ERROR, "Phan hoi noi bo khong hop le.");
            }
            return response;
        } catch (IllegalArgumentException e) {
            return Packet.error(id, ErrorCodes.INVALID_REQUEST, safeMessage(e, "Du lieu yeu cau khong hop le."));
        } catch (SecurityException e) {
            return Packet.error(id, ErrorCodes.FORBIDDEN, safeMessage(e, "Khong co quyen thuc hien thao tac nay."));
        } catch (Exception e) {
            System.err.println("Handler error for " + request.command() + ": " + e.getClass().getSimpleName());
            return Packet.error(id, ErrorCodes.INTERNAL_ERROR, "Loi xu ly noi bo tren server.");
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
            return Packet.error(requestId, ErrorCodes.INTERNAL_ERROR, "Khong nhan duoc phan hoi xac thuc.");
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
            case INVALID_REQUEST -> "Thieu thong tin dang nhap hop le.";
            case INVALID_CREDENTIALS -> "Ten dang nhap hoac mat khau khong dung.";
            case LOCKED_ACCOUNT -> "Tai khoan da bi khoa.";
            case ALREADY_AUTHENTICATED -> "Ket noi nay da dang nhap.";
            case UNAUTHENTICATED -> "Phien chua duoc xac thuc.";
            case UNKNOWN_COMMAND -> "Lenh khong duoc ho tro.";
            default -> "Yeu cau xac thuc khong thanh cong.";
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
