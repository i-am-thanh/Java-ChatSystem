package vn.chat.user.gui.account;

/** Sáu trạng thái giao diện U01 của bản thiết kế ChatMe. */
public enum LoginState {
    DEFAULT("U01-01"),
    MISSING_INFORMATION("U01-02"),
    INVALID_CREDENTIALS("U01-03"),
    LOCKED_ACCOUNT("U01-04"),
    SIGNING_IN("U01-05"),
    CONNECTION_ERROR("U01-06");

    private final String screenCode;

    LoginState(String screenCode) {
        this.screenCode = screenCode;
    }

    public String getScreenCode() {
        return screenCode;
    }

    /** Tham số dành cho demo/chụp ảnh V1, không thay đổi dữ liệu tài khoản. */
    public static LoginState fromArgs(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--login-state=")) {
                String code = arg.substring("--login-state=".length());
                for (LoginState state : values()) {
                    if (state.screenCode.equalsIgnoreCase(code)) {
                        return state;
                    }
                }
                throw new IllegalArgumentException("Mã màn hình không hợp lệ: " + code
                        + ". Sử dụng U01-01 đến U01-06.");
            }
        }
        return DEFAULT;
    }
}
