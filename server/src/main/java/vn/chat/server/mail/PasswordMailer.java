package vn.chat.server.mail;

/** U03: chỉ server tạo và chuyển mật khẩu mới tới địa chỉ đã lưu trong DB. */
@FunctionalInterface
public interface PasswordMailer {
    void send(String recipient,String password);
}
