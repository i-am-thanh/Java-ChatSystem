package vn.chat.common.protocol;

import vn.chat.common.enums.UserRole;

public record AuthResponse(Code code, Identity session) {
    public enum Code {
        OK, INVALID_REQUEST, UNKNOWN_COMMAND, INVALID_CREDENTIALS, LOCKED_ACCOUNT,
        ALREADY_AUTHENTICATED, UNAUTHENTICATED
    }
    /** Chỉ xuất dữ liệu cần thiết, không serialize User/password/hash. */
    public record Identity(String sessionId, long userId, String username, UserRole role) { }
    public static AuthResponse of(Code code) { return new AuthResponse(code, null); }
}
