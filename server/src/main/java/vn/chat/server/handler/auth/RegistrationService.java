package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import org.mindrot.jbcrypt.BCrypt;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.entity.AccountEntity;
import java.util.Locale;

public final class RegistrationService {
    public JsonObject register(JsonObject payload) {
        String username=AccountRules.required(payload,"username",50);
        String fullName=AccountRules.required(payload,"fullName",100);
        String email=AccountRules.email(payload);
        String password=AccountRules.password(payload,"password");
        if(!password.equals(AccountJson.text(payload,"confirmation")))throw new BusinessError("INVALID_REQUEST","Mật khẩu xác nhận chưa khớp.");
        var terms=payload.get("acceptedTerms");
        if(terms==null||!terms.isJsonPrimitive()||!terms.getAsJsonPrimitive().isBoolean()||!terms.getAsBoolean())
            throw new BusinessError("INVALID_REQUEST","Vui lòng đồng ý điều khoản sử dụng.");
        AccountEntity account=new AccountEntity();
        account.username=username;account.fullName=fullName;account.email=email;
        account.address=AccountRules.address(payload);account.birthDate=AccountRules.birthDate(payload);
        account.gender=AccountRules.gender(payload);account.passwordHash=BCrypt.hashpw(password,BCrypt.gensalt(12));
        try {
            return HibernateUtil.inTransaction(session->{
                if(session.createSelectionQuery("select count(id) from AccountEntity where lower(username)=:value",Long.class)
                        .setParameter("value",username.toLowerCase(Locale.ROOT)).getSingleResult()>0)
                    throw new BusinessError("DUPLICATE_USERNAME","Username đã được sử dụng.");
                if(session.createSelectionQuery("select count(id) from AccountEntity where lower(email)=:value",Long.class)
                        .setParameter("value",email.toLowerCase(Locale.ROOT)).getSingleResult()>0)
                    throw new BusinessError("DUPLICATE_EMAIL","Email đã được sử dụng.");
                session.persist(account);session.flush();
                JsonObject result=new JsonObject();result.add("user",AccountJson.user(account));return result;
            });
        } catch(RuntimeException error){throw IdentityConstraints.translate(error);}
    }
}
