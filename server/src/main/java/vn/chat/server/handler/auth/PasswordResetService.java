package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import vn.chat.common.protocol.Packet;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.mail.PasswordMailer;
import vn.chat.server.net.RequestContext;
import vn.chat.server.session.SessionManager;
import org.mindrot.jbcrypt.BCrypt;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** U03: kiểm tra riêng, xác nhận mới gửi; SQL/SMTP lỗi không thay mật khẩu đang dùng. */
public final class PasswordResetService {
    private final AccountRepository accounts;
    private final SessionManager sessions;
    private final PasswordMailer mail;
    private final Clock clock;
    private final SecureRandom random=new SecureRandom();
    private final Map<Long,Attempts> attempts=new ConcurrentHashMap<>();
    private BiConsumer<Long,Packet> events=(id,event)->{};
    private static final class Attempts {Instant window;Instant sent;int count;Attempts(Instant now){window=now;}}
    public PasswordResetService(AccountRepository accounts,SessionManager sessions,PasswordMailer mail){this(accounts,sessions,mail,Clock.systemUTC());}
    public PasswordResetService(AccountRepository accounts,SessionManager sessions,PasswordMailer mail,Clock clock){
        this.accounts=Objects.requireNonNull(accounts);this.sessions=Objects.requireNonNull(sessions);
        this.mail=Objects.requireNonNull(mail);this.clock=Objects.requireNonNull(clock);
    }
    public void events(BiConsumer<Long,Packet> sink){events=Objects.requireNonNull(sink);}
    public JsonObject reset(RequestContext ctx,JsonObject payload){
        String email=AccountRules.email(payload);boolean check=false;
        if(payload.has("checkOnly")){
            var value=payload.get("checkOnly");
            if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isBoolean())throw new BusinessError("INVALID_REQUEST","checkOnly phải là boolean.");
            check=value.getAsBoolean();
        }
        var candidate=accounts.byEmail(email);
        if(candidate==null)throw new BusinessError("NOT_FOUND","Không tìm thấy tài khoản với email này.");
        LoginService.requireActive(candidate);
        if(check){JsonObject ready=new JsonObject();ready.addProperty("ready",true);ready.addProperty("email",candidate.email);return ready;}
        return sessions.withUserLock(candidate.id,()->{
            reserve(candidate.id);
            String sentTo=HibernateUtil.inTransaction(s->{
                var current=accounts.locked(s,candidate.id);
                if(current==null||!current.email.equalsIgnoreCase(email))throw new BusinessError("NOT_FOUND","Email tài khoản đã thay đổi. Vui lòng kiểm tra lại.");
                LoginService.requireActive(current);
                String password=password();current.passwordHash=BCrypt.hashpw(password,BCrypt.gensalt());current.updatedAt=clock.instant();
                s.flush(); // Trigger/ràng buộc lỗi trước SMTP: không gửi mật khẩu không dùng được.
                mail.send(current.email,password);
                return current.email;
            });
            attempts.get(candidate.id).sent=clock.instant();
            try{JsonObject reason=new JsonObject();reason.addProperty("reason","PASSWORD_RESET");events.accept(candidate.id,Packet.event("ACCOUNT_LOCKED",reason));}
            catch(RuntimeException ignored){} // Thu hồi phiên vẫn phải chạy nếu client đã ngắt.
            sessions.removeUserSessions(candidate.id);
            JsonObject result=new JsonObject();result.addProperty("sent",true);result.addProperty("email",sentTo);return result;
        });
    }
    private void reserve(long id){
        Instant now=clock.instant();Attempts a=attempts.computeIfAbsent(id,k->new Attempts(now));
        if(a.sent!=null&&now.isBefore(a.sent.plusSeconds(60)))throw limited();
        if(!now.isBefore(a.window.plusSeconds(60))){a.window=now;a.count=0;}
        if(a.count>=3)throw limited();a.count++;
    }
    private static BusinessError limited(){return new BusinessError("CONFLICT","Vui lòng chờ 60 giây trước khi yêu cầu cấp lại mật khẩu.");}
    private String password(){
        String[] groups={"ABCDEFGHJKLMNPQRSTUVWXYZ","abcdefghijkmnopqrstuvwxyz","23456789","!@#$%&*"};String all=String.join("",groups);
        char[] chars=new char[16];for(int i=0;i<chars.length;i++){String source=i<groups.length?groups[i]:all;chars[i]=source.charAt(random.nextInt(source.length()));}
        for(int i=chars.length-1;i>0;i--){int j=random.nextInt(i+1);char c=chars[i];chars[i]=chars[j];chars[j]=c;}
        String value=new String(chars);Arrays.fill(chars,'\0');return value;
    }
}
