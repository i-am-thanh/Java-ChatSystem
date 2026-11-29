package vn.chat.common.protocol;

/** Một JSON object trên mỗi dòng UTF-8. Không ghi request chứa mật khẩu vào log. */
public record AuthRequest(String command, String username, String password) {
    @Override public String toString() { return "AuthRequest[command=" + command + "]"; }
}
