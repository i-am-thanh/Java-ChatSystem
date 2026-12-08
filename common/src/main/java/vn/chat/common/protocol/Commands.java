package vn.chat.common.protocol;

/**
 * Danh sách mã lệnh chuẩn của giao thức V2 (đồng bộ với docs/PROTOCOL_V2.md).
 * Mọi lệnh mới thêm vào phải được khai báo ở đây và cập nhật trong docs/PROTOCOL_V2.md.
 */
public final class Commands {

    private Commands() {
    }

    // --- Hệ thống & Heartbeat ---
    public static final String PING = "PING";

    // --- Xác thực & Tài khoản (TV1: U01 - U04) ---
    public static final String LOGIN = "LOGIN";
    public static final String WHOAMI = "WHOAMI";
    public static final String LOGOUT = "LOGOUT";
    public static final String REGISTER = "REGISTER";
    public static final String FORGOT_PASSWORD = "FORGOT_PASSWORD";
    public static final String PROFILE_GET = "PROFILE_GET";
    public static final String PROFILE_UPDATE = "PROFILE_UPDATE";
    public static final String USERNAME_CHANGE = "USERNAME_CHANGE";
    public static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";

    // --- Bạn bè & Chặn (TV1: U05 - U08) ---
    public static final String FRIEND_LIST = "FRIEND_LIST";
    public static final String FRIEND_REQUEST_LIST = "FRIEND_REQUEST_LIST";
    public static final String FRIEND_REQUEST_SEND = "FRIEND_REQUEST_SEND";
    public static final String FRIEND_REQUEST_RESPOND = "FRIEND_REQUEST_RESPOND";
    public static final String FRIEND_REQUEST_CANCEL = "FRIEND_REQUEST_CANCEL";
    public static final String FRIEND_REMOVE = "FRIEND_REMOVE";
    public static final String USER_SEARCH = "USER_SEARCH";
    public static final String USER_BLOCK = "USER_BLOCK";
    public static final String USER_UNBLOCK = "USER_UNBLOCK";
    public static final String BLOCK_LIST = "BLOCK_LIST";

    // --- Chat & Nhóm (TV2: U09 - U11) ---
    public static final String CONVERSATION_LIST = "CONVERSATION_LIST";
    public static final String CONVERSATION_OPEN_DIRECT = "CONVERSATION_OPEN_DIRECT";
    public static final String MESSAGE_LIST = "MESSAGE_LIST";
    public static final String MESSAGE_SEND = "MESSAGE_SEND";
    public static final String MESSAGE_MARK_DELIVERED = "MESSAGE_MARK_DELIVERED";
    public static final String MESSAGE_MARK_READ = "MESSAGE_MARK_READ";
    public static final String MESSAGE_DELETE_FOR_ME = "MESSAGE_DELETE_FOR_ME";
    public static final String MESSAGE_RECALL = "MESSAGE_RECALL";
    public static final String CONVERSATION_CLEAR_HISTORY = "CONVERSATION_CLEAR_HISTORY";
    public static final String MESSAGE_SEARCH = "MESSAGE_SEARCH";
    public static final String MESSAGE_SEARCH_ALL = "MESSAGE_SEARCH_ALL";
    public static final String MESSAGE_SEARCH_SENDERS = "MESSAGE_SEARCH_SENDERS";
    public static final String MESSAGE_CONTEXT = "MESSAGE_CONTEXT";
    public static final String GROUP_CREATE = "GROUP_CREATE";
    public static final String GROUP_GET = "GROUP_GET";
    public static final String GROUP_RENAME = "GROUP_RENAME";
    public static final String GROUP_ADD_MEMBER = "GROUP_ADD_MEMBER";
    public static final String GROUP_REMOVE_MEMBER = "GROUP_REMOVE_MEMBER";
    public static final String GROUP_ASSIGN_ADMIN = "GROUP_ASSIGN_ADMIN";
    public static final String GROUP_REMOVE_ADMIN = "GROUP_REMOVE_ADMIN";
    public static final String GROUP_TRANSFER_ADMIN = "GROUP_TRANSFER_ADMIN";
    public static final String GROUP_LEAVE = "GROUP_LEAVE";
    public static final String GROUP_SET_ENCRYPTION = "GROUP_SET_ENCRYPTION";

    // --- Spam & LLM phía User (TV3: U12) ---
    public static final String SPAM_REPORT_CREATE = "SPAM_REPORT_CREATE";
    public static final String LLM_REWRITE = "LLM_REWRITE";

    // --- Phân hệ Quản trị (NFR-12: bắt buộc UserRole.ADMIN) ---
    public static final String ADMIN_PING = "ADMIN_PING";
    public static final String ADMIN_USER_LIST = "ADMIN_USER_LIST";
    public static final String ADMIN_USER_CREATE = "ADMIN_USER_CREATE";
    public static final String ADMIN_USER_UPDATE = "ADMIN_USER_UPDATE";
    public static final String ADMIN_USER_DELETE = "ADMIN_USER_DELETE";
    public static final String ADMIN_USER_SET_STATUS = "ADMIN_USER_SET_STATUS";
    public static final String ADMIN_USER_RESET_PASSWORD = "ADMIN_USER_RESET_PASSWORD";
    public static final String ADMIN_USER_FRIENDS = "ADMIN_USER_FRIENDS";
    public static final String ADMIN_USER_LOGIN_HISTORY = "ADMIN_USER_LOGIN_HISTORY";
    public static final String ADMIN_LOGIN_HISTORY_LIST = "ADMIN_LOGIN_HISTORY_LIST";
    public static final String ADMIN_GROUP_LIST = "ADMIN_GROUP_LIST";
    public static final String ADMIN_GROUP_DETAIL = "ADMIN_GROUP_DETAIL";
    public static final String ADMIN_SPAM_LIST = "ADMIN_SPAM_LIST";
    public static final String ADMIN_SPAM_DETAIL = "ADMIN_SPAM_DETAIL";
    public static final String ADMIN_SPAM_LOCK_USER = "ADMIN_SPAM_LOCK_USER";
    public static final String ADMIN_SPAM_DISMISS = "ADMIN_SPAM_DISMISS";
    public static final String ADMIN_STATS_NEW_REGISTRATIONS = "ADMIN_STATS_NEW_REGISTRATIONS";
    public static final String ADMIN_STATS_MONTHLY_REGISTRATIONS = "ADMIN_STATS_MONTHLY_REGISTRATIONS";
    public static final String ADMIN_STATS_FRIENDS = "ADMIN_STATS_FRIENDS";
    public static final String ADMIN_STATS_ACTIVITY = "ADMIN_STATS_ACTIVITY";
    public static final String ADMIN_STATS_MONTHLY_ACTIVITY = "ADMIN_STATS_MONTHLY_ACTIVITY";
}
