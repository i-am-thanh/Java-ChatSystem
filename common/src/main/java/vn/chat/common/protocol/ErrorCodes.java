package vn.chat.common.protocol;

/**
 * Mã lỗi chuẩn trong gói response có "error": {"code": ..., "message": ...}.
 */
public final class ErrorCodes {

    private ErrorCodes() {
    }

    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String UNKNOWN_COMMAND = "UNKNOWN_COMMAND";
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String LOCKED_ACCOUNT = "LOCKED_ACCOUNT";
    public static final String ALREADY_AUTHENTICATED = "ALREADY_AUTHENTICATED";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String CONFLICT = "CONFLICT";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
}
