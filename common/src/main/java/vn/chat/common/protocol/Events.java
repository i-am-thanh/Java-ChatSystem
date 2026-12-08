package vn.chat.common.protocol;

/**
 * Tên các sự kiện đẩy (Push Event) từ Server xuống Client qua ServerConnection.
 */
public final class Events {

    private Events() {
    }

    public static final String NEW_MESSAGE = "NEW_MESSAGE";
    public static final String MESSAGE_RECALLED = "MESSAGE_RECALLED";
    public static final String MESSAGES_DELETED = "MESSAGES_DELETED";
    public static final String HISTORY_CLEARED = "HISTORY_CLEARED";
    public static final String RECEIPT_UPDATED = "RECEIPT_UPDATED";
    public static final String GROUP_UPDATED = "GROUP_UPDATED";
    public static final String USER_STATUS_CHANGED = "USER_STATUS_CHANGED";
    public static final String FRIEND_REQUEST_RECEIVED = "FRIEND_REQUEST_RECEIVED";
    public static final String FRIEND_UPDATED = "FRIEND_UPDATED";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
}
