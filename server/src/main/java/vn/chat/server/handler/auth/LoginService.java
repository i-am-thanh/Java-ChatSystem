package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import org.mindrot.jbcrypt.BCrypt;
import vn.chat.common.enums.AccountStatus;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.dao.account.LoginAudit;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.net.RequestContext;
import vn.chat.server.session.SessionManager;
import java.nio.charset.StandardCharsets;

public final class LoginService {
    private final AccountRepository accounts;
    private final SessionManager sessions;
    private java.util.function.BiConsumer<Long,Boolean> presence=(id,online)->{};
    public void presence(java.util.function.BiConsumer<Long,Boolean> listener){presence=java.util.Objects.requireNonNull(listener);}
    private void publishPresence(long id,boolean online){
        try{presence.accept(id,online);}catch(RuntimeException e){System.err.println("Presence delivery failed: "+e.getClass().getSimpleName());}
    }

    public LoginService(AccountRepository accounts, SessionManager sessions) {
        this.accounts = accounts; this.sessions = sessions;
        sessions.onRemoval(identity -> {
            if (sessions.countForUser(identity.userId()) == 0) {
                accounts.setOnline(identity.userId(), false);
                publishPresence(identity.userId(),false);
            }
        });
    }

    public JsonObject login(RequestContext context, JsonObject payload) {
        if (context.isAuthenticated()) throw new BusinessError("ALREADY_AUTHENTICATED", "Kết nối đã đăng nhập.");
        String username = AccountJson.text(payload, "username");
        String password = AccountJson.text(payload, "password");
        String requestedDevice = AccountJson.text(payload, "deviceInfo");
        String device = requestedDevice == null || requestedDevice.isBlank() ? "ChatMe TLS client" : requestedDevice.trim();
        if (device.length() > 255) throw new BusinessError("INVALID_REQUEST", "Thông tin thiết bị quá dài.");
        if (username == null || username.isBlank() || username.trim().length() > 50 || password == null || password.isEmpty())
            throw new BusinessError("INVALID_REQUEST", "Vui lòng nhập tên đăng nhập và mật khẩu.");
        AccountEntity candidate = accounts.byUsername(username.trim());
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 || candidate == null || !BCrypt.checkpw(password, candidate.passwordHash))
            throw new BusinessError("INVALID_CREDENTIALS", "Tên đăng nhập hoặc mật khẩu không đúng.");
        return sessions.withUserLock(candidate.id, () -> {
            boolean first=sessions.countForUser(candidate.id)==0;
            AccountEntity authenticated = HibernateUtil.inTransaction(session -> {
                AccountEntity account = accounts.locked(session, candidate.id);
                if (account == null || !account.passwordHash.equals(candidate.passwordHash))
                    throw new BusinessError("INVALID_CREDENTIALS", "Thông tin đăng nhập đã thay đổi. Vui lòng thử lại.");
                requireActive(account);
                account.online = true;
                LoginAudit.record(session, account, context.remoteAddress(), device);
                return account;
            });
            var identity = sessions.open(context.connectionId(), authenticated.id, authenticated.username, authenticated.role);
            if(first)publishPresence(authenticated.id,true);
            return AccountJson.session(identity, authenticated);
        });
    }

    public AccountEntity current(RequestContext context) {
        var identity = context.session().orElseThrow(() -> new BusinessError("UNAUTHENTICATED", "Vui lòng đăng nhập."));
        AccountEntity account = accounts.byId(identity.userId());
        if (account == null || account.status != AccountStatus.ACTIVE) {
            sessions.remove(context.connectionId());
            throw new BusinessError("LOCKED_ACCOUNT", "Tài khoản hiện không thể thực hiện thao tác này.");
        }
        return account;
    }

    public static void requireActive(AccountEntity account) {
        if (account == null || account.status != AccountStatus.ACTIVE)
            throw new BusinessError("LOCKED_ACCOUNT", "Tài khoản đã bị khóa.");
    }
}
