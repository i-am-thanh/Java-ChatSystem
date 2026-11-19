package vn.chat.user.gui.friend;

/** Các ảnh tham chiếu U06; dữ liệu xem trước tách khỏi MockDatabase. */
public enum RequestState {
    RECEIVED, RECEIVED_FILTERED, RECEIVED_NO_MATCH, RECEIVED_EMPTY, RECEIVED_LOADING, RECEIVED_ERROR,
    SENT, SENT_FILTERED, SENT_NO_MATCH, SENT_EMPTY, SENT_LOADING, SENT_ERROR,
    ACCEPTED, CONFIRM_DECLINE, DECLINED, CONFIRM_CANCEL, CANCELLED, ACCEPTED_LAST, DECLINED_LAST,
    NO_LONGER_AVAILABLE, DISCONNECTED, RECEIVED_LONG, SENT_LONG;

    private static final int[] IMAGE_CODES = {1,2,3,4,5,6,7,8,9,10,11,12,14,16,18,20,22,24,25,26,27,29,30};
    public String code() { return "U06-%02d".formatted(IMAGE_CODES[ordinal()]); }
    public static RequestState fromArgs(String[] args) {
        for (String arg : args) if (arg.startsWith("--request-state=")) {
            String value = arg.substring("--request-state=".length());
            for (RequestState state : values()) if (state.code().equalsIgnoreCase(value)) return state;
            throw new IllegalArgumentException("Trạng thái U06 không hợp lệ: " + value);
        }
        return null;
    }
}
