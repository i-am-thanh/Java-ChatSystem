package vn.chat.server.mail;

import jakarta.mail.*;
import jakarta.mail.internet.*;
import vn.chat.server.config.AppConfig;
import vn.chat.server.handler.auth.BusinessError;
import javax.net.ssl.SSLSocketFactory;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Jakarta Mail thật, STARTTLS bắt buộc; không bật debug hoặc bỏ kiểm tra chứng chỉ. */
public final class SmtpPasswordMailer implements PasswordMailer {
    private final AppConfig config;
    private final SSLSocketFactory tls;
    public SmtpPasswordMailer(AppConfig config){this(config,null);}
    /** Cho môi trường có CA riêng; vẫn kiểm tra hostname/chứng chỉ. */
    public SmtpPasswordMailer(AppConfig config,SSLSocketFactory tls){this.config=config;this.tls=tls;}
    @Override public void send(String recipient,String password){
        Transport transport=null;
        try{
            if(config==null||config.mailSmtpUsername().isBlank()||config.mailSmtpPassword().isBlank()
                    ||config.mailFrom().isBlank()||config.mailSmtpHost().isBlank()
                    ||config.mailSmtpPassword().equals("CHANGE_ME"))throw unavailable();
            int port=config.mailSmtpPort();
            int timeout=Integer.parseInt(config.get("mail.smtp.timeoutMillis","CHAT_MAIL_SMTP_TIMEOUT_MILLIS","5000"));
            if(port<1||port>65535||timeout<250||timeout>10000)throw unavailable();
            Properties p=new Properties();
            p.setProperty("mail.smtp.auth","true");p.setProperty("mail.smtp.starttls.enable","true");
            p.setProperty("mail.smtp.starttls.required","true");p.setProperty("mail.smtp.ssl.checkserveridentity","true");
            p.setProperty("mail.smtp.ssl.protocols","TLSv1.3 TLSv1.2");p.setProperty("mail.smtp.quitwait","false");
            for(String name:List.of("connectiontimeout","timeout","writetimeout"))p.setProperty("mail.smtp."+name,Integer.toString(timeout));
            if(tls!=null)p.put("mail.smtp.ssl.socketFactory",tls);
            Session session=Session.getInstance(p);session.setDebug(false);
            MimeMessage message=new MimeMessage(session);
            message.setFrom(new InternetAddress(config.mailFrom(),true));
            message.setRecipient(Message.RecipientType.TO,new InternetAddress(recipient,true));
            message.setSubject("ChatMe — Mật khẩu mới",StandardCharsets.UTF_8.name());
            message.setSentDate(new Date());
            message.setText("Bạn đã yêu cầu cấp lại mật khẩu ChatMe.\n\nMật khẩu mới: "+password
                    +"\n\nHãy đăng nhập và đổi mật khẩu ngay. Nếu bạn không yêu cầu, hãy liên hệ quản trị viên.\n",StandardCharsets.UTF_8.name());
            message.saveChanges();
            transport=session.getTransport("smtp");
            transport.connect(config.mailSmtpHost(),port,config.mailSmtpUsername(),config.mailSmtpPassword());
            transport.sendMessage(message,message.getAllRecipients());
        }catch(MessagingException|IllegalArgumentException e){throw unavailable();}
        finally{
            // SMTP đã nhận DATA thì lỗi QUIT không được làm rollback mật khẩu đã gửi.
            if(transport!=null)try{transport.close();}catch(MessagingException ignored){}
        }
    }
    private static BusinessError unavailable(){return new BusinessError("MAIL_UNAVAILABLE","Hiện chưa thể gửi email khôi phục. Vui lòng thử lại sau.");}
}
