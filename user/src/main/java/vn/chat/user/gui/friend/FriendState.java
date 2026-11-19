package vn.chat.user.gui.friend;

/** 27 ảnh tham chiếu U05; preview dùng dữ liệu riêng, không sửa seed. */
public enum FriendState {
    ALL, FILTERED_ALL, NO_MATCH_ALL, NO_FRIENDS, LOADING_ALL, ERROR_ALL,
    ONLINE, FILTERED_ONLINE, NO_MATCH_ONLINE, NONE_ONLINE, LOADING_ONLINE, ERROR_ONLINE,
    ACTION_MENU, DISCONNECTED, RECONNECTING, LONG_LIST,
    BLOCKED, FILTERED_BLOCKED, NO_MATCH_BLOCKED, NONE_BLOCKED, LOADING_BLOCKED, ERROR_BLOCKED,
    CONFIRM_UNBLOCK, UNBLOCKING, UNBLOCKED, UNBLOCK_ERROR, UNBLOCKED_LAST;

    public String code() { return "U05-%02d".formatted(ordinal() + 1); }
    public static FriendState fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--friend-state=")) {
            String value = arg.substring("--friend-state=".length());
            for (FriendState state : values()) if (state.code().equalsIgnoreCase(value)) return state;
            throw new IllegalArgumentException("Trạng thái U05 không hợp lệ: " + value);
        }
        return null;
    }
}
