package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import vn.chat.common.enums.Gender;
import java.nio.charset.StandardCharsets;
import java.time.*;

/** Validation server-side, độc lập Swing; DB vẫn áp dụng các ràng buộc unique trong transaction. */
public final class AccountRules {
    private AccountRules() { }
    public static String required(JsonObject payload, String key, int max) {
        String value = AccountJson.text(payload,key);
        if (value == null || value.trim().isEmpty() || value.trim().length() > max)
            throw new BusinessError("INVALID_REQUEST","Dữ liệu " + key + " không hợp lệ.");
        return value.trim();
    }
    public static String email(JsonObject payload) {
        String email = required(payload,"email",100);
        if (!email.matches("[A-Za-z0-9_+%-]+(?:\\.[A-Za-z0-9_+%-]+)*@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+"))
            throw new BusinessError("INVALID_REQUEST","Email không hợp lệ.");
        return email;
    }
    public static String address(JsonObject payload) {
        String value = AccountJson.text(payload,"address");
        if (value == null || value.isBlank()) return null;
        if (value.trim().length() > 255) throw new BusinessError("INVALID_REQUEST","Địa chỉ tối đa 255 ký tự.");
        return value.trim();
    }
    public static LocalDate birthDate(JsonObject payload) {
        String value=AccountJson.text(payload,"birthDate");
        if(value==null||value.isBlank())return null;
        try {
            LocalDate date=LocalDate.parse(value);
            if(date.getYear()<1||date.isAfter(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))))throw new IllegalArgumentException();
            return date;
        } catch (RuntimeException e) { throw new BusinessError("INVALID_REQUEST","Ngày sinh không hợp lệ."); }
    }
    public static Gender gender(JsonObject payload) {
        String value=AccountJson.text(payload,"gender");
        if(value==null)return Gender.OTHER;
        try { return Gender.valueOf(value); }
        catch(IllegalArgumentException e){throw new BusinessError("INVALID_REQUEST","Giới tính không hợp lệ.");}
    }
    public static String password(JsonObject payload,String key) {
        String value=AccountJson.text(payload,key);
        if(value==null||value.length()<8||value.getBytes(StandardCharsets.UTF_8).length>72
                ||value.codePoints().noneMatch(Character::isUpperCase)||value.codePoints().noneMatch(Character::isLowerCase)
                ||value.codePoints().noneMatch(Character::isDigit)
                ||value.codePoints().noneMatch(c->!Character.isLetterOrDigit(c)&&!Character.isWhitespace(c)))
            throw new BusinessError("INVALID_REQUEST","Mật khẩu cần ít nhất 8 ký tự, hoa/thường/số/ký tự đặc biệt, tối đa 72 byte UTF-8.");
        return value;
    }
    public static boolean matches(String input,String hash) {
        return input != null && !input.isEmpty() && input.getBytes(StandardCharsets.UTF_8).length <= 72
                && org.mindrot.jbcrypt.BCrypt.checkpw(input,hash);
    }
}
