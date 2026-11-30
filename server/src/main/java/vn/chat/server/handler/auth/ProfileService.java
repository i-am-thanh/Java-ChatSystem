package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.net.RequestContext;
import vn.chat.server.session.SessionManager;
import vn.chat.server.entity.AccountEntity;
import java.time.Instant;
import java.util.Locale;

public final class ProfileService {
    private final AccountRepository accounts;
    private final LoginService login;
    private final SessionManager sessions;
    public ProfileService(AccountRepository accounts,LoginService login,SessionManager sessions){
        this.accounts=accounts;this.login=login;this.sessions=sessions;
    }
    private static JsonObject result(AccountEntity account){
        JsonObject result=new JsonObject();result.add("user",AccountJson.user(account));return result;
    }
    public JsonObject get(RequestContext context){return result(login.current(context));}
    public JsonObject password(RequestContext context,JsonObject payload){
        long id=login.current(context).id;
        String current=AccountJson.text(payload,"currentPassword");
        String next=AccountRules.password(payload,"newPassword");
        if(!next.equals(AccountJson.text(payload,"confirmation")))throw new BusinessError("INVALID_REQUEST","Mật khẩu xác nhận chưa khớp.");
        String hash=org.mindrot.jbcrypt.BCrypt.hashpw(next,org.mindrot.jbcrypt.BCrypt.gensalt(12));
        return HibernateUtil.inTransaction(session->{
            AccountEntity account=accounts.locked(session,id);LoginService.requireActive(account);
            if(!AccountRules.matches(current,account.passwordHash))throw new BusinessError("WRONG_PASSWORD","Mật khẩu hiện tại không đúng.");
            account.passwordHash=hash;account.updatedAt=Instant.now();session.flush();return result(account);
        });
    }
    public JsonObject update(RequestContext context,JsonObject payload){
        long id=login.current(context).id;
        String name=AccountRules.required(payload,"fullName",100),email=AccountRules.email(payload);
        String address=AccountRules.address(payload);var birthDate=AccountRules.birthDate(payload);var gender=AccountRules.gender(payload);
        try {
            return HibernateUtil.inTransaction(session->{
                AccountEntity account=accounts.locked(session,id);LoginService.requireActive(account);
                if(session.createSelectionQuery("select count(id) from AccountEntity where id<>:id and lower(email)=:email",Long.class)
                        .setParameter("id",id).setParameter("email",email.toLowerCase(Locale.ROOT)).getSingleResult()>0)
                    throw new BusinessError("DUPLICATE_EMAIL","Email đã được sử dụng.");
                account.fullName=name;account.email=email;account.address=address;account.birthDate=birthDate;account.gender=gender;
                account.updatedAt=Instant.now();session.flush();return result(account);
            });
        }catch(RuntimeException error){throw IdentityConstraints.translate(error);}
    }
    public JsonObject username(RequestContext context,JsonObject payload){
        long id=login.current(context).id;
        String username=AccountRules.required(payload,"username",50);
        String password=AccountJson.text(payload,"currentPassword");
        boolean commit=true;
        if(payload.has("commit")){
            var value=payload.get("commit");
            if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isBoolean())throw new BusinessError("INVALID_REQUEST","commit phải là boolean.");
            commit=value.getAsBoolean();
        }
        final boolean write=commit;
        try {
            return sessions.withUserLock(id,()->{
                JsonObject response=HibernateUtil.inTransaction(session->{
                    AccountEntity account=accounts.locked(session,id);LoginService.requireActive(account);
                    if(!AccountRules.matches(password,account.passwordHash))throw new BusinessError("WRONG_PASSWORD","Mật khẩu hiện tại không đúng.");
                    if(account.username.equalsIgnoreCase(username))throw new BusinessError("UNCHANGED","Username mới cần khác username hiện tại.");
                    if(session.createSelectionQuery("select count(id) from AccountEntity where id<>:id and lower(username)=:username",Long.class)
                            .setParameter("id",id).setParameter("username",username.toLowerCase(Locale.ROOT)).getSingleResult()>0)
                        throw new BusinessError("DUPLICATE_USERNAME","Username đã được sử dụng.");
                    if(write){account.username=username;account.updatedAt=Instant.now();session.flush();}
                    return result(account);
                });
                if(write)sessions.updateUsername(id,username);
                return response;
            });
        }catch(RuntimeException error){throw IdentityConstraints.translate(error);}
    }
}
