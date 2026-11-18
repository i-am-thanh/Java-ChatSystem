package vn.chat.user.gui.account;

/** 18 trạng thái U04 theo thiết kế; preview không ghi dữ liệu tài khoản. */
public enum ProfileState {
    VIEW, EDIT, INVALID_PROFILE, SAVING_PROFILE, PROFILE_SAVED, USERNAME,
    INVALID_USERNAME, DUPLICATE_USERNAME, WRONG_USERNAME_PASSWORD, CONFIRM_USERNAME, USERNAME_CONNECTION_ERROR,
    PASSWORD, WRONG_CURRENT_PASSWORD, WEAK_NEW_PASSWORD, PASSWORD_MISMATCH, PASSWORD_SAVED,
    PASSWORD_CONNECTION_ERROR, CONFIRM_LOGOUT;

    public String code() { return "U04-%02d".formatted(ordinal() + 1); }
    public static ProfileState fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--profile-state=")) {
            String code = arg.substring("--profile-state=".length());
            for (ProfileState state : values()) if (state.code().equalsIgnoreCase(code)) return state;
            throw new IllegalArgumentException("Trạng thái U04 không hợp lệ: " + code);
        }
        return null;
    }
}
