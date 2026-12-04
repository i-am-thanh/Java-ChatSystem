package vn.chat.server.handler.admin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.hibernate.exception.ConstraintViolationException;
import vn.chat.common.enums.UserRole;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.auth.AccountJson;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.net.RequestContext;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Tiện ích đọc tham số JSON, kiểm tra quyền Admin sống từ DB (NFR-12) và dịch lỗi ràng buộc PostgreSQL.
 * Phân công: [TV3].
 */
public final class AdminJson {

    private AdminJson() {
    }

    /** Kiểm tra quyền ADMIN từ DB thực tại thời điểm gọi (chặn cả trường hợp vừa bị hạ quyền hoặc khóa). */
    public static AccountEntity requireAdmin(LoginService login, RequestContext ctx) {
        AccountEntity actor = login.current(ctx);
        if (actor.role != UserRole.ADMIN) {
            throw new BusinessError("FORBIDDEN", "Chức năng này yêu cầu quyền quản trị viên.");
        }
        return actor;
    }

    public static String optionalString(JsonObject payload, String key) {
        return AccountJson.text(payload, key);
    }

    public static long requireLong(JsonObject payload, String key) {
        Long val = optionalLong(payload, key);
        if (val == null || val <= 0) {
            throw new BusinessError("INVALID_REQUEST", "Thiếu hoặc sai định dạng trường " + key + ".");
        }
        return val;
    }

    public static Long optionalLong(JsonObject payload, String key) {
        if (payload == null) {
            return null;
        }
        JsonElement el = payload.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            return el.getAsLong();
        }
        throw new BusinessError("INVALID_REQUEST", "Trường " + key + " phải là số nguyên.");
    }

    public static int optionalInt(JsonObject payload, String key, int defaultValue) {
        if (payload == null) {
            return defaultValue;
        }
        JsonElement el = payload.get(key);
        if (el == null || el.isJsonNull()) {
            return defaultValue;
        }
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            return el.getAsInt();
        }
        throw new BusinessError("INVALID_REQUEST", "Trường " + key + " phải là số nguyên.");
    }

    public static Integer optionalInteger(JsonObject payload, String key) {
        if (payload == null) {
            return null;
        }
        JsonElement el = payload.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            return el.getAsInt();
        }
        throw new BusinessError("INVALID_REQUEST", "Trường " + key + " phải là số nguyên.");
    }

    public static LocalDate optionalDate(JsonObject payload, String key) {
        String raw = optionalString(payload, key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (RuntimeException e) {
            throw new BusinessError("INVALID_REQUEST", "Ngày " + key + " phải có định dạng yyyy-MM-dd.");
        }
    }

    public static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessError("INVALID_REQUEST", "\"Từ ngày\" phải trước hoặc bằng \"Đến ngày\".");
        }
    }

    public static RuntimeException translateConstraint(RuntimeException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String name = String.valueOf(violation.getConstraintName()).toLowerCase(Locale.ROOT);
                if (name.contains("username")) {
                    return new BusinessError("DUPLICATE_USERNAME", "Username đã được sử dụng.");
                }
                if (name.contains("email")) {
                    return new BusinessError("DUPLICATE_EMAIL", "Email đã được sử dụng.");
                }
                if (name.contains("spam")) {
                    return new BusinessError("CONFLICT", "Bạn đã báo cáo người dùng này và báo cáo đang chờ xử lý.");
                }
                return new BusinessError("CONFLICT", "Dữ liệu xung đột ràng buộc cơ sở dữ liệu.");
            }
        }
        return error;
    }
}
