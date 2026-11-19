package vn.chat.user.gui.friend;

/** Bảy ảnh tham chiếu U08; chỉ dùng để mở preview V1. */
public enum U08State {
    CONFIRM_UNFRIEND, UNFRIEND_SUCCESS, UNFRIEND_ERROR,
    CONFIRM_BLOCK, BLOCK_SUCCESS, BLOCK_ERROR, ALREADY_BLOCKED;

    public String code() { return "U08-%02d".formatted(ordinal() + 1); }

    public static U08State fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--u08-state=")) {
            String value = arg.substring("--u08-state=".length());
            for (U08State state : values()) if (state.code().equalsIgnoreCase(value)) return state;
            throw new IllegalArgumentException("Trạng thái U08 không hợp lệ: " + value);
        }
        return null;
    }
}
