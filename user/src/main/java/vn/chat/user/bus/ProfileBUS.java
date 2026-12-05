package vn.chat.user.bus;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.User;
import vn.chat.user.dao.AccountDAO;
import vn.chat.user.net.ClientRuntime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.Map;

/** U04, TV1. BUS gắn với ID người dùng đăng nhập, không nhận ID từ form cập nhật. */
public class ProfileBUS {
    public enum Field { FULL_NAME, EMAIL, ADDRESS, BIRTH_DATE, USERNAME, CURRENT_PASSWORD, NEW_PASSWORD, CONFIRM_PASSWORD }
    public enum Status { SUCCESS, INVALID_INPUT, DUPLICATE_EMAIL, DUPLICATE_USERNAME, WRONG_PASSWORD, ACCOUNT_UNAVAILABLE, UNCHANGED }
    public record ProfileInfo(Long id, String username, String fullName, String email, String address,
                              LocalDate birthDate, Gender gender, AccountStatus status, LocalDateTime createdAt) { }
    public record ProfileInput(String fullName, String email, String address, String birthDate, Gender gender) { }
    public record Result(Status status, Map<Field, String> errors, ProfileInfo profile) {
        public Result { errors = Map.copyOf(errors); }
    }
    private final Long userId;
    private final Object session=ClientRuntime.sessionToken();
    private final AccountDAO accounts;

    public ProfileBUS(Long userId) { this(userId, new AccountDAO()); }
    public ProfileBUS(Long userId, AccountDAO accounts) {
        this.userId = java.util.Objects.requireNonNull(userId);
        this.accounts = java.util.Objects.requireNonNull(accounts);
    }

    /** Snapshot hiển thị không chứa mật khẩu. */
    public ProfileInfo getProfile() {
        if(session!=null){
            // Constructor/cancel UI chỉ dùng snapshot login; refresh và ghi chạy trên worker.
            if(!javax.swing.SwingUtilities.isEventDispatchThread())ClientRuntime.callForSession(session,"PROFILE_GET",ClientRuntime.data());
            User user=ClientRuntime.currentUserForSession(session);if(user==null)throw new IllegalStateException("Phiên đăng nhập không còn khả dụng.");
            return info(user);
        }
        return accounts.findById(userId).map(ProfileBUS::info)
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản đang đăng nhập."));
    }

    public Result validateProfile(ProfileInput input) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        required(errors, Field.FULL_NAME, input.fullName(), 100);
        required(errors, Field.EMAIL, input.email(), 100);
        if (!clean(input.email()).isEmpty() && !AccountBUS.isValidEmail(input.email())) errors.put(Field.EMAIL, "Email chưa đúng định dạng.");
        if (clean(input.address()).length() > 255) errors.put(Field.ADDRESS, "Địa chỉ tối đa 255 ký tự.");
        try { AccountBUS.parseBirthDate(input.birthDate()); }
        catch (DateTimeParseException e) { errors.put(Field.BIRTH_DATE, "Ngày sinh không hợp lệ."); }
        return new Result(errors.isEmpty() ? Status.SUCCESS : Status.INVALID_INPUT, errors, null);
    }

    public Result saveProfile(ProfileInput input) {
        Result validation = validateProfile(input);
        if (validation.status() != Status.SUCCESS) return validation;
        if(session!=null){
            var date=AccountBUS.parseBirthDate(input.birthDate());
            return remote("PROFILE_UPDATE",ClientRuntime.data("fullName",clean(input.fullName()),"email",clean(input.email()),"address",clean(input.address()),
                    "birthDate",date==null?null:date.toString(),"gender",input.gender()==null?"OTHER":input.gender().name()));
        }
        return result(accounts.updateProfile(userId, clean(input.fullName()), clean(input.email()),
                clean(input.address()).isEmpty() ? null : clean(input.address()), AccountBUS.parseBirthDate(input.birthDate()), input.gender()));
    }

    public Result checkUsername(String username, String currentPassword) { return username(username, currentPassword, false); }
    public Result changeUsername(String username, String currentPassword) { return username(username, currentPassword, true); }

    private Result username(String username, String currentPassword, boolean commit) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        required(errors, Field.USERNAME, username, 50);
        if (currentPassword == null || currentPassword.isEmpty()) errors.put(Field.CURRENT_PASSWORD, "Vui lòng nhập mật khẩu hiện tại.");
        if (!errors.isEmpty()) return new Result(Status.INVALID_INPUT, errors, null);
        if(session!=null){
            var payload=ClientRuntime.data("username",clean(username),"currentPassword",currentPassword);payload.addProperty("commit",commit);
            return remote("USERNAME_CHANGE",payload);
        }
        return result(accounts.changeUsername(userId, clean(username), currentPassword, commit));
    }

    public Result changePassword(String currentPassword, String newPassword, String confirmation) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (currentPassword == null || currentPassword.isEmpty()) errors.put(Field.CURRENT_PASSWORD, "Vui lòng nhập mật khẩu hiện tại.");
        if (!AccountBUS.isStrongPassword(newPassword)) errors.put(Field.NEW_PASSWORD, "Mật khẩu mới chưa đủ mạnh.");
        if (confirmation == null || confirmation.isEmpty() || !confirmation.equals(newPassword)) errors.put(Field.CONFIRM_PASSWORD, "Mật khẩu xác nhận chưa khớp.");
        if (!errors.isEmpty()) return new Result(Status.INVALID_INPUT, errors, null);
        if(session!=null)return remote("PASSWORD_CHANGE",ClientRuntime.data("currentPassword",currentPassword,"newPassword",newPassword,"confirmation",confirmation));
        return result(accounts.changePassword(userId, currentPassword, newPassword));
    }
    private Result remote(String command,com.google.gson.JsonObject payload){
        try{ClientRuntime.callForSession(session,command,payload);return new Result(Status.SUCCESS,Map.of(),info(java.util.Objects.requireNonNull(ClientRuntime.currentUserForSession(session))));}
        catch(ClientRuntime.RemoteFailure error){return switch(error.code()){
            case "DUPLICATE_EMAIL"->new Result(Status.DUPLICATE_EMAIL,Map.of(Field.EMAIL,error.getMessage()),null);
            case "DUPLICATE_USERNAME"->new Result(Status.DUPLICATE_USERNAME,Map.of(Field.USERNAME,error.getMessage()),null);
            case "WRONG_PASSWORD"->new Result(Status.WRONG_PASSWORD,Map.of(Field.CURRENT_PASSWORD,error.getMessage()),null);
            case "UNCHANGED"->new Result(Status.UNCHANGED,Map.of(Field.USERNAME,error.getMessage()),null);
            case "LOCKED_ACCOUNT","UNAUTHENTICATED"->new Result(Status.ACCOUNT_UNAVAILABLE,Map.of(),null);
            default->throw error;
        };}
    }

    private Result result(AccountDAO.UpdateResult result) {
        return switch (result) {
            case UPDATED -> new Result(Status.SUCCESS, Map.of(), getProfile());
            case NOT_FOUND -> new Result(Status.ACCOUNT_UNAVAILABLE, Map.of(), null);
            case DUPLICATE_EMAIL -> new Result(Status.DUPLICATE_EMAIL, Map.of(Field.EMAIL, "Email đã có tài khoản khác sử dụng."), null);
            case DUPLICATE_USERNAME -> new Result(Status.DUPLICATE_USERNAME, Map.of(Field.USERNAME, "Hãy chọn một username khác."), null);
            case WRONG_PASSWORD -> new Result(Status.WRONG_PASSWORD, Map.of(Field.CURRENT_PASSWORD, "Vui lòng kiểm tra mật khẩu hiện tại."), null);
            case UNCHANGED -> new Result(Status.UNCHANGED, Map.of(Field.USERNAME, "Username mới cần khác username hiện tại."), null);
        };
    }

    private static ProfileInfo info(User user) {
        return new ProfileInfo(user.getId(), user.getUsername(), user.getFullName(), user.getEmail(), user.getAddress(),
                user.getDateOfBirth(), user.getGender(), user.getStatus(), user.getCreatedAt());
    }
    private static String clean(String value) { return value == null ? "" : value.trim(); }
    private static void required(Map<Field, String> errors, Field field, String value, int max) {
        if (clean(value).isEmpty()) errors.put(field, "Không được để trống.");
        else if (clean(value).length() > max) errors.put(field, "Tối đa " + max + " ký tự.");
    }
}
