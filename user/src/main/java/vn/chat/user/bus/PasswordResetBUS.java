package vn.chat.user.bus;

import vn.chat.user.dao.AccountDAO;
import vn.chat.user.dao.PasswordMailDAO;
import java.security.SecureRandom;

/** U03, TV1: nghiệp vụ cấp lại mật khẩu ngẫu nhiên bằng mail mock V1, độc lập Swing. */
public class PasswordResetBUS {
    public enum CheckStatus { READY, INVALID_EMAIL, EMAIL_NOT_FOUND }
    public enum ResetStatus { SENT, INVALID_EMAIL, EMAIL_NOT_FOUND, SEND_FAILED }
    public record CheckResult(CheckStatus status, String email) { }
    public record ResetResult(ResetStatus status, String email) { }

    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "!@#$%&*";
    private static final String ALL = UPPER + LOWER + DIGITS + SPECIAL;
    private final SecureRandom random = new SecureRandom();
    private final AccountDAO accounts;
    private final PasswordMailDAO mail;

    public PasswordResetBUS() { this(new AccountDAO(), new PasswordMailDAO()); }

    public PasswordResetBUS(AccountDAO accounts, PasswordMailDAO mail) {
        this.accounts = java.util.Objects.requireNonNull(accounts);
        this.mail = java.util.Objects.requireNonNull(mail);
    }

    /** Chỉ tra cứu, không phát sinh email hay đổi mật khẩu ở bước xác nhận. */
    public CheckResult checkEmail(String input) {
        String email = input == null ? "" : input.trim();
        if (!AccountBUS.isValidEmail(email)) return new CheckResult(CheckStatus.INVALID_EMAIL, email);
        if(vn.chat.user.net.ClientRuntime.enabled())throw new IllegalStateException("Gửi email đặt lại mật khẩu sẽ được tích hợp ở Phase 2.");
        return accounts.findByEmail(email)
                .map(user -> new CheckResult(CheckStatus.READY, user.getEmail()))
                .orElseGet(() -> new CheckResult(CheckStatus.EMAIL_NOT_FOUND, email));
    }

    /** Chỉ gọi sau khi người dùng xác nhận. Kết quả trả về GUI không chứa mật khẩu. */
    public ResetResult sendReset(String input) {
        CheckResult check = checkEmail(input);
        if (check.status() == CheckStatus.INVALID_EMAIL) return new ResetResult(ResetStatus.INVALID_EMAIL, check.email());
        if (check.status() == CheckStatus.EMAIL_NOT_FOUND) return new ResetResult(ResetStatus.EMAIL_NOT_FOUND, check.email());
        String password = generatePassword();
        try {
            AccountDAO.ResetResult result = accounts.resetPasswordAfterDelivery(check.email(), password,
                    () -> mail.send(check.email(), password));
            return new ResetResult(switch (result) {
                case UPDATED -> ResetStatus.SENT;
                case EMAIL_NOT_FOUND -> ResetStatus.EMAIL_NOT_FOUND;
                case DELIVERY_FAILED -> ResetStatus.SEND_FAILED;
            }, check.email());
        } catch (RuntimeException e) {
            return new ResetResult(ResetStatus.SEND_FAILED, check.email());
        }
    }

    private String generatePassword() {
        char[] password = new char[12];
        password[0] = pick(UPPER); password[1] = pick(LOWER);
        password[2] = pick(DIGITS); password[3] = pick(SPECIAL);
        for (int i = 4; i < password.length; i++) password[i] = pick(ALL);
        for (int i = password.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1); char temp = password[i]; password[i] = password[j]; password[j] = temp;
        }
        String value = new String(password); java.util.Arrays.fill(password, '\0'); return value;
    }

    private char pick(String alphabet) { return alphabet.charAt(random.nextInt(alphabet.length())); }
}
