package vn.chat.user.gui.account;

/** Các trạng thái thiết kế U02; tham số preview không tạo tài khoản. */
public enum RegisterState {
    DEFAULT, MISSING_INFORMATION, DUPLICATE_USERNAME, DUPLICATE_EMAIL, INVALID_EMAIL_OR_BIRTH_DATE,
    WEAK_PASSWORD, PASSWORD_MISMATCH, REGISTERING, SUCCESS, CONNECTION_ERROR, TERMS, PRIVACY;

    public String code() { return "U02-%02d".formatted(ordinal() + 1); }

    public static RegisterState fromArgs(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--register-state=")) {
                String code = arg.substring("--register-state=".length());
                for (RegisterState state : values()) if (state.code().equalsIgnoreCase(code)) return state;
                throw new IllegalArgumentException("Trạng thái U02 không hợp lệ: " + code);
            }
        }
        return null;
    }
}
