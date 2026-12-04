package vn.chat.server.handler.admin;

import com.google.gson.JsonObject;
import org.mindrot.jbcrypt.BCrypt;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.enums.UserRole;
import vn.chat.common.protocol.Events;
import vn.chat.common.protocol.Packet;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.dao.admin.AdminUserRepository;
import vn.chat.server.dao.admin.LoginHistoryRepository;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.auth.AccountJson;
import vn.chat.server.handler.auth.AccountRules;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.net.RequestContext;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;

/**
 * Handler phía Server cho A01 (Quản lý người dùng: ADM-01.01..11) và A02 (Nhật ký đăng nhập: ADM-02.01..02).
 * Mọi thao tác đều kiểm tra quyền UserRole.ADMIN (NFR-12) và chạy trong Transaction Hibernate (NFR-18).
 * Phân công: [TV3].
 */
public final class AdminUserService {

    private final LoginService login;
    private final AccountRepository accounts;
    private final AdminUserRepository adminUsers = new AdminUserRepository();
    private final LoginHistoryRepository loginHistories = new LoginHistoryRepository();
    private BiConsumer<Long, Packet> eventSink = (id, event) -> { };
    private LongConsumer sessionRevoker = id -> { };

    public AdminUserService(LoginService login, AccountRepository accounts) {
        this.login = Objects.requireNonNull(login, "login");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
    }

    public void eventSink(BiConsumer<Long, Packet> sink) {
        this.eventSink = Objects.requireNonNull(sink, "sink");
    }

    public void sessionRevoker(LongConsumer revoker) {
        this.sessionRevoker = Objects.requireNonNull(revoker, "revoker");
    }

    public JsonObject listUsers(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        String query = AdminJson.optionalString(payload, "query");
        String field = AdminJson.optionalString(payload, "field");
        String statusRaw = AdminJson.optionalString(payload, "status");
        AccountStatus status = null;
        if (statusRaw != null && !statusRaw.isBlank() && !"ALL".equalsIgnoreCase(statusRaw)) {
            try {
                status = AccountStatus.valueOf(statusRaw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BusinessError("INVALID_REQUEST", "Trạng thái lọc không hợp lệ.");
            }
        }
        String sort = AdminJson.optionalString(payload, "sort");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", AdminUserRepository.DEFAULT_PAGE_SIZE);

        AccountStatus finalStatus = status;
        return HibernateUtil.inTransaction(s -> adminUsers.searchUsers(s, query, field, finalStatus, sort, offset, limit));
    }

    public JsonObject createUser(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        String username = AccountRules.required(payload, "username", 50);
        if (!username.matches("[A-Za-z0-9_]{3,30}")) {
            throw new BusinessError("INVALID_REQUEST", "Username gồm 3–30 ký tự chữ, số hoặc dấu gạch dưới.");
        }
        String fullName = AccountRules.required(payload, "fullName", 100);
        String email = AccountRules.email(payload);
        String password = AccountRules.password(payload, "password");
        String address = AccountRules.address(payload);
        LocalDate birthDate = AccountRules.birthDate(payload);
        Gender gender = AccountRules.gender(payload);

        String roleRaw = AdminJson.optionalString(payload, "role");
        UserRole role = UserRole.USER;
        if (roleRaw != null && !roleRaw.isBlank()) {
            try {
                role = UserRole.valueOf(roleRaw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BusinessError("INVALID_REQUEST", "Vai trò tài khoản không hợp lệ.");
            }
        }

        String hash = BCrypt.hashpw(password, BCrypt.gensalt(12));
        UserRole finalRole = role;
        try {
            AccountEntity created = HibernateUtil.inTransaction(session -> {
                AccountEntity entity = new AccountEntity();
                entity.username = username;
                entity.passwordHash = hash;
                entity.fullName = fullName;
                entity.email = email;
                entity.address = address;
                entity.birthDate = birthDate;
                entity.gender = gender;
                entity.status = AccountStatus.ACTIVE;
                entity.role = finalRole;
                entity.online = false;
                entity.createdAt = Instant.now();
                entity.updatedAt = entity.createdAt;
                session.persist(entity);
                session.flush();
                return entity;
            });
            JsonObject result = new JsonObject();
            result.add("user", AccountJson.user(created));
            return result;
        } catch (RuntimeException e) {
            throw AdminJson.translateConstraint(e);
        }
    }

    public JsonObject updateUser(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        String fullName = AccountRules.required(payload, "fullName", 100);
        String email = AccountRules.email(payload);
        String address = AccountRules.address(payload);
        LocalDate birthDate = AccountRules.birthDate(payload);
        Gender gender = AccountRules.gender(payload);

        try {
            AccountEntity updated = HibernateUtil.inTransaction(session -> {
                AccountEntity target = accounts.locked(session, userId);
                if (target == null) {
                    throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
                }
                target.fullName = fullName;
                target.email = email;
                target.address = address;
                target.birthDate = birthDate;
                target.gender = gender;
                target.updatedAt = Instant.now();
                session.flush();
                return target;
            });
            JsonObject result = new JsonObject();
            result.add("user", AccountJson.user(updated));
            return result;
        } catch (RuntimeException e) {
            throw AdminJson.translateConstraint(e);
        }
    }

    public JsonObject deleteUser(RequestContext ctx, JsonObject payload) {
        AccountEntity actor = AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        if (userId == actor.id) {
            throw new BusinessError("FORBIDDEN", "Không thể tự xóa tài khoản quản trị đang đăng nhập.");
        }

        HibernateUtil.inTransactionVoid(session -> {
            AccountEntity target = accounts.locked(session, userId);
            if (target == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
            }
            if (target.role == UserRole.ADMIN && adminUsers.countActiveAdmins(session) <= 1) {
                throw new BusinessError("FORBIDDEN", "Không thể xóa quản trị viên cuối cùng của hệ thống.");
            }
            session.remove(target);
        });

        pushAccountLockedAndRevoke(userId, "Tài khoản của bạn đã bị xóa bởi quản trị viên.");
        JsonObject result = new JsonObject();
        result.addProperty("deleted", true);
        result.addProperty("userId", userId);
        return result;
    }

    public JsonObject setUserStatus(RequestContext ctx, JsonObject payload) {
        AccountEntity actor = AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        String statusRaw = AccountRules.required(payload, "status", 20);
        AccountStatus nextStatus;
        try {
            nextStatus = AccountStatus.valueOf(statusRaw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessError("INVALID_REQUEST", "Trạng thái phải là ACTIVE hoặc LOCKED.");
        }
        if (userId == actor.id && nextStatus == AccountStatus.LOCKED) {
            throw new BusinessError("FORBIDDEN", "Không thể tự khóa tài khoản quản trị đang đăng nhập.");
        }

        AccountEntity updated = HibernateUtil.inTransaction(session -> {
            AccountEntity target = accounts.locked(session, userId);
            if (target == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
            }
            if (nextStatus == AccountStatus.LOCKED && target.role == UserRole.ADMIN
                    && adminUsers.countActiveAdmins(session) <= 1) {
                throw new BusinessError("FORBIDDEN", "Không thể khóa quản trị viên cuối cùng.");
            }
            target.status = nextStatus;
            if (nextStatus == AccountStatus.LOCKED) {
                target.online = false;
            }
            target.updatedAt = Instant.now();
            return target;
        });

        if (nextStatus == AccountStatus.LOCKED) {
            pushAccountLockedAndRevoke(userId, "Tài khoản của bạn đã bị quản trị viên khóa.");
        }
        JsonObject result = new JsonObject();
        result.add("user", AccountJson.user(updated));
        return result;
    }

    public JsonObject resetPassword(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        String newPassword = AccountRules.password(payload, "newPassword");
        String hash = BCrypt.hashpw(newPassword, BCrypt.gensalt(12));

        AccountEntity updated = HibernateUtil.inTransaction(session -> {
            AccountEntity target = accounts.locked(session, userId);
            if (target == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
            }
            target.passwordHash = hash;
            target.updatedAt = Instant.now();
            return target;
        });

        JsonObject result = new JsonObject();
        result.addProperty("updated", true);
        result.add("user", AccountJson.user(updated));
        return result;
    }

    public JsonObject userFriends(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", AdminUserRepository.DEFAULT_PAGE_SIZE);
        return HibernateUtil.inTransaction(session -> {
            if (session.find(AccountEntity.class, userId) == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
            }
            return adminUsers.userFriends(session, userId, offset, limit);
        });
    }

    public JsonObject userLoginHistory(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long userId = AdminJson.requireLong(payload, "userId");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", LoginHistoryRepository.DEFAULT_PAGE_SIZE);
        return HibernateUtil.inTransaction(session -> {
            if (session.find(AccountEntity.class, userId) == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng #" + userId);
            }
            return adminUsers.userLoginHistory(session, userId, offset, limit);
        });
    }

    public JsonObject listLoginHistories(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        String query = AdminJson.optionalString(payload, "query");
        LocalDate from = AdminJson.optionalDate(payload, "fromDate");
        LocalDate to = AdminJson.optionalDate(payload, "toDate");
        AdminJson.validateDateRange(from, to);
        String sort = AdminJson.optionalString(payload, "sort");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", LoginHistoryRepository.DEFAULT_PAGE_SIZE);

        return HibernateUtil.inTransaction(session -> loginHistories.search(session, query, from, to, sort, offset, limit));
    }

    private void pushAccountLockedAndRevoke(long userId, String reason) {
        try {
            JsonObject ev = new JsonObject();
            ev.addProperty("userId", userId);
            ev.addProperty("reason", reason);
            eventSink.accept(userId, Packet.event(Events.ACCOUNT_LOCKED, ev));
        } catch (RuntimeException ignored) {
        }
        try {
            sessionRevoker.accept(userId);
        } catch (RuntimeException ignored) {
        }
    }
}
