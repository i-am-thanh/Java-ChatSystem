package vn.chat.user.dao;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Hộp thư mô phỏng V1; không mở kết nối SMTP hay gửi thư ra ngoài. */
public class PasswordMailDAO {
    public record RecoveryMail(String recipient, String password, LocalDateTime sentAt) { }

    private static final Map<String, RecoveryMail> DELIVERIES = new ConcurrentHashMap<>();

    public boolean send(String recipient, String password) {
        DELIVERIES.put(key(recipient), new RecoveryMail(recipient, password, LocalDateTime.now()));
        return true;
    }

    /** Dành cho kiểm tra V1 trong debugger/test, không hiển thị mật khẩu trên U03. */
    public Optional<RecoveryMail> findLastDelivery(String email) {
        return Optional.ofNullable(DELIVERIES.get(key(email)));
    }

    public static void clearMockDeliveries() { DELIVERIES.clear(); }

    private static String key(String email) { return email.trim().toLowerCase(Locale.ROOT); }
}
