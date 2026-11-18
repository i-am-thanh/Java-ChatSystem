package vn.chat.user.gui.account;

/** Bảy trạng thái U03; preview không gửi thư hoặc đổi mật khẩu. */
public enum ForgotPasswordState {
    DEFAULT, INVALID_EMAIL, EMAIL_NOT_FOUND, CONFIRM_RESET, SENDING, SENT, SEND_FAILED;

    public String code() { return "U03-%02d".formatted(ordinal() + 1); }

    public static ForgotPasswordState fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--forgot-state=")) {
            String code = arg.substring("--forgot-state=".length());
            for (ForgotPasswordState state : values()) if (state.code().equalsIgnoreCase(code)) return state;
            throw new IllegalArgumentException("Trạng thái U03 không hợp lệ: " + code);
        }
        return null;
    }
}
