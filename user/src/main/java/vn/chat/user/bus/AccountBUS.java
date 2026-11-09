package vn.chat.user.bus;

import vn.chat.common.model.User;
import vn.chat.user.dao.AccountDAO;

import java.util.Optional;

/**
 * AccountBUS - Xử lý nghiệp vụ xác thực và quản lý tài khoản người dùng.
 * Phân công: [TV1] Phụ trách chính (U01, U02, U03, U04)
 */
public class AccountBUS {

    private final AccountDAO accountDAO = new AccountDAO();

    /**
     * TODO: [TV1] Xác thực đăng nhập người dùng (U01)
     * Ràng buộc: kiểm tra mật khẩu, ghi nhận lịch sử đăng nhập, kiểm tra trạng thái LOCKED
     */
    public Optional<User> login(String username, String password) {
        // TODO: [TV1] Cập nhật logic hash mật khẩu và xác thực
        return accountDAO.findByUsernameAndPassword(username, password);
    }

    /**
     * TODO: [TV1] Đăng ký tài khoản mới (U02)
     * Ràng buộc: mật khẩu mạnh (>=8 ký tự, có hoa, thường, số, ký tự đặc biệt), email hợp lệ
     */
    public boolean register(User newUser) {
        // TODO: [TV1] Kiểm tra trùng username, email và validate mật khẩu mạnh
        return accountDAO.insertUser(newUser);
    }

    /**
     * TODO: [TV1] Quên mật khẩu và cấp lại mật khẩu tạm thời (U03)
     */
    public boolean forgotPassword(String email) {
        // TODO: [TV1] Kiểm tra email tồn tại và gửi mật khẩu tạm thời
        return accountDAO.resetPassword(email);
    }

    /**
     * TODO: [TV1] Cập nhật thông tin cá nhân (U04)
     */
    public boolean updateProfile(User user) {
        // TODO: [TV1] Cập nhật họ tên, ngày sinh, địa chỉ, giới tính
        return accountDAO.updateProfile(user);
    }
}
