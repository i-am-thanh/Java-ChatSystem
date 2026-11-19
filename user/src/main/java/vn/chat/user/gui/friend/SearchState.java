package vn.chat.user.gui.friend;

/** Mười bốn ảnh tham chiếu U07; preview không sửa dữ liệu mock. */
public enum SearchState {
    START, EMPTY_QUERY, SEARCHING, MANY_RESULTS, NO_RESULTS, ERROR,
    SENT, RECEIVED, INVALID_EMAIL, FRIEND, FRIEND_MENU, UNAVAILABLE,
    CONFIRM_CANCEL, CONFIRM_DECLINE;

    public String code() { return "U07-%02d".formatted(ordinal() + 1); }
    public static SearchState fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--search-state=")) {
            String value = arg.substring("--search-state=".length());
            for (SearchState state : values()) if (state.code().equalsIgnoreCase(value)) return state;
            throw new IllegalArgumentException("Trạng thái U07 không hợp lệ: " + value);
        }
        return null;
    }
}
