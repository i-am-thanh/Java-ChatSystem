package vn.chat.server.handler.auth;

/** Thông báo nghiệp vụ đã kiểm soát; không dùng thông báo SQL/exception làm phản hồi client. */
public final class BusinessError extends RuntimeException {
    private final String code;
    public BusinessError(String code, String message) { super(message); this.code = code; }
    public String code() { return code; }
}
