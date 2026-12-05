package vn.chat.user.bus;

import vn.chat.common.model.User;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.user.dao.AccountDAO;
import vn.chat.user.net.ClientRuntime;

import java.util.Optional;
import java.util.Map;
import java.util.EnumMap;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * AccountBUS - Xử lý nghiệp vụ xác thực và quản lý tài khoản người dùng.
 * Phân công: [TV1] Phụ trách chính (U01, U02, U03, U04)
 */
public class AccountBUS {

    private final AccountDAO accountDAO = new AccountDAO();
    private final Object session=ClientRuntime.sessionToken();

    public enum LoginStatus { SUCCESS, INVALID_CREDENTIALS, LOCKED_ACCOUNT }

    public record LoginResult(LoginStatus status, User user) { }

    /** Runtime dùng server TLS; preview/test V1 dùng mock. */
    public LoginResult authenticate(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return new LoginResult(LoginStatus.INVALID_CREDENTIALS, null);
        }
        if(session!=null){
            try{var result=ClientRuntime.callForSession(session,"LOGIN",ClientRuntime.data("username",username.trim(),"password",password,"deviceInfo","ChatMe Swing desktop"));
                return new LoginResult(LoginStatus.SUCCESS,ClientRuntime.JSON.fromJson(result.get("user"),User.class));
            }catch(ClientRuntime.RemoteFailure error){return switch(error.code()){
                case "INVALID_CREDENTIALS","INVALID_REQUEST"->new LoginResult(LoginStatus.INVALID_CREDENTIALS,null);
                case "LOCKED_ACCOUNT"->new LoginResult(LoginStatus.LOCKED_ACCOUNT,null);
                default->throw error;
            };}
        }
        Optional<User> user = accountDAO.findByUsernameAndPassword(username.trim(), password);
        if (user.isEmpty()) {
            return new LoginResult(LoginStatus.INVALID_CREDENTIALS, null);
        }
        if (user.get().getStatus() == AccountStatus.LOCKED) {
            return new LoginResult(LoginStatus.LOCKED_ACCOUNT, null);
        }
        return new LoginResult(LoginStatus.SUCCESS, user.get());
    }

    /** Giữ contract cũ cho các nơi đã sử dụng AccountBUS.login(). */
    public Optional<User> login(String username, String password) {
        return Optional.ofNullable(authenticate(username, password).user());
    }

    public enum RegistrationField { USERNAME, FULL_NAME, EMAIL, ADDRESS, BIRTH_DATE,
        PASSWORD, CONFIRM_PASSWORD, CONSENT }
    public enum RegistrationStatus { SUCCESS, INVALID_INPUT, DUPLICATE_USERNAME, DUPLICATE_EMAIL }
    public record RegistrationInput(String username, String fullName, String email, String address,
                                    String birthDate, Gender gender, String password,
                                    String confirmation, boolean acceptedTerms) { }
    public record RegistrationResult(RegistrationStatus status,
                                     Map<RegistrationField, String> errors, User user) {
        public RegistrationResult { errors = Map.copyOf(errors); }
    }
    private static final DateTimeFormatter BIRTH_DATE_FORMAT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    /** Kiểm tra dữ liệu độc lập với Swing; không ghi dữ liệu khi form chưa hợp lệ. */
    public RegistrationResult validateRegistration(RegistrationInput input) {
        Map<RegistrationField, String> errors = new EnumMap<>(RegistrationField.class);
        required(errors, RegistrationField.USERNAME, input.username(), 50);
        required(errors, RegistrationField.FULL_NAME, input.fullName(), 100);
        required(errors, RegistrationField.EMAIL, input.email(), 100);
        String email = clean(input.email());
        if (!email.isEmpty() && !isValidEmail(email)) {
            errors.put(RegistrationField.EMAIL, "Email không hợp lệ.");
        }
        if (clean(input.address()).length() > 255) errors.put(RegistrationField.ADDRESS, "Địa chỉ tối đa 255 ký tự.");
        if (!clean(input.birthDate()).isEmpty()) {
            try {
                parseBirthDate(input.birthDate());
            } catch (DateTimeParseException e) {
                errors.put(RegistrationField.BIRTH_DATE, "Ngày sinh phải hợp lệ, theo dd/mm/yyyy và không ở tương lai.");
            }
        }
        String password = input.password() == null ? "" : input.password();
        if (password.isEmpty()) errors.put(RegistrationField.PASSWORD, "Không được để trống.");
        else if (!isStrongPassword(password)) errors.put(RegistrationField.PASSWORD, "Mật khẩu chưa đủ mạnh.");
        if (input.confirmation() == null || input.confirmation().isEmpty()) {
            errors.put(RegistrationField.CONFIRM_PASSWORD, "Không được để trống.");
        } else if (!password.equals(input.confirmation())) {
            errors.put(RegistrationField.CONFIRM_PASSWORD, "Mật khẩu xác nhận không khớp.");
        }
        if (!input.acceptedTerms()) errors.put(RegistrationField.CONSENT, "Vui lòng tích đồng ý trước khi đăng ký.");
        return new RegistrationResult(errors.isEmpty() ? RegistrationStatus.SUCCESS : RegistrationStatus.INVALID_INPUT,
                errors, null);
    }

    public RegistrationResult register(RegistrationInput input) {
        RegistrationResult validation = validateRegistration(input);
        if (validation.status() != RegistrationStatus.SUCCESS) return validation;
        if(session!=null){
            var date=parseBirthDate(input.birthDate());
            var payload=ClientRuntime.data("username",clean(input.username()),"fullName",clean(input.fullName()),"email",clean(input.email()),
                    "address",clean(input.address()),"birthDate",date==null?null:date.toString(),"gender",input.gender()==null?"OTHER":input.gender().name(),
                    "password",input.password(),"confirmation",input.confirmation());payload.addProperty("acceptedTerms",input.acceptedTerms());
            try{return new RegistrationResult(RegistrationStatus.SUCCESS,Map.of(),ClientRuntime.JSON.fromJson(ClientRuntime.callForSession(session,"REGISTER",payload).get("user"),User.class));}
            catch(ClientRuntime.RemoteFailure error){return switch(error.code()){
                case "DUPLICATE_USERNAME"->new RegistrationResult(RegistrationStatus.DUPLICATE_USERNAME,Map.of(RegistrationField.USERNAME,error.getMessage()),null);
                case "DUPLICATE_EMAIL"->new RegistrationResult(RegistrationStatus.DUPLICATE_EMAIL,Map.of(RegistrationField.EMAIL,error.getMessage()),null);
                case "INVALID_REQUEST"->new RegistrationResult(RegistrationStatus.INVALID_INPUT,Map.of(RegistrationField.PASSWORD,error.getMessage()),null);
                default->throw error;
            };}
        }
        User user = new User(0L, clean(input.username()), input.password(), clean(input.fullName()),
                clean(input.address()).isEmpty() ? null : clean(input.address()),
                parseBirthDate(input.birthDate()),
                input.gender(), clean(input.email()), AccountStatus.ACTIVE);
        return switch (accountDAO.insertUserIfUnique(user)) {
            case INSERTED -> new RegistrationResult(RegistrationStatus.SUCCESS, Map.of(), user);
            case USERNAME_EXISTS -> new RegistrationResult(RegistrationStatus.DUPLICATE_USERNAME,
                    Map.of(RegistrationField.USERNAME, "Tên đăng nhập này đã có người sử dụng."), null);
            case EMAIL_EXISTS -> new RegistrationResult(RegistrationStatus.DUPLICATE_EMAIL,
                    Map.of(RegistrationField.EMAIL, "Email đã có người sử dụng."), null);
        };
    }

    /** Contract cũ dành cho lời gọi chương trình đã có đối tượng User. */
    public boolean register(User user) {
        if (user == null) return false;
        return register(new RegistrationInput(user.getUsername(), user.getFullName(), user.getEmail(),
                user.getAddress(), user.getDateOfBirth() == null ? "" : user.getDateOfBirth().format(BIRTH_DATE_FORMAT),
                user.getGender(), user.getPassword(), user.getPassword(), true)).status() == RegistrationStatus.SUCCESS;
    }

    public static boolean isStrongPassword(String password) {
        return password != null && password.length() >= 8 && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
                && password.codePoints().anyMatch(Character::isUpperCase)
                && password.codePoints().anyMatch(Character::isLowerCase)
                && password.codePoints().anyMatch(Character::isDigit)
                && password.codePoints().anyMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c));
    }

    /** Chính sách email dùng nhất quán cho U02/U03; không bỏ dấu chấm Gmail. */
    public static boolean isValidEmail(String email) {
        String value = clean(email);
        return value.length() <= 100 && value.matches("[A-Za-z0-9_+%-]+(?:\\.[A-Za-z0-9_+%-]+)*@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+");
    }

    /** Ngày sinh tùy chọn, theo cùng chính sách U02/U04. */
    public static LocalDate parseBirthDate(String value) {
        if (clean(value).isEmpty()) return null;
        LocalDate date = LocalDate.parse(clean(value), BIRTH_DATE_FORMAT);
        if (date.isAfter(LocalDate.now()) || date.getYear() < 1) throw new DateTimeParseException("Ngày sinh không hợp lệ", value, 0);
        return date;
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
    private static void required(Map<RegistrationField, String> errors, RegistrationField field, String value, int max) {
        if (clean(value).isEmpty()) errors.put(field, "Không được để trống.");
        else if (clean(value).length() > max) errors.put(field, "Tối đa " + max + " ký tự.");
    }

    /** Giữ contract BUS cũ; GUI U03 dùng PasswordResetBUS để có kết quả chi tiết. */
    public boolean forgotPassword(String email) {
        requireOriginalSession();
        return new PasswordResetBUS().sendReset(email).status() == PasswordResetBUS.ResetStatus.SENT;
    }

    /** Giữ contract BUS cũ, vẫn kiểm tra dữ liệu và chỉ ghi trường hồ sơ. */
    public boolean updateProfile(User user) {
        requireOriginalSession();
        if (user == null || user.getId() == null) return false;
        return new ProfileBUS(user.getId()).saveProfile(new ProfileBUS.ProfileInput(user.getFullName(), user.getEmail(),
                user.getAddress(), user.getDateOfBirth() == null ? "" : user.getDateOfBirth().format(BIRTH_DATE_FORMAT), user.getGender()))
                .status() == ProfileBUS.Status.SUCCESS;
    }
    private void requireOriginalSession(){if(session!=null&&!ClientRuntime.isCurrentSession(session))throw new java.util.concurrent.CancellationException("Phiên đăng nhập đã thay đổi.");}
}
