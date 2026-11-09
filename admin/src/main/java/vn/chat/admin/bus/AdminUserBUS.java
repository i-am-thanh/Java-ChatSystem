package vn.chat.admin.bus;

import vn.chat.admin.dao.AdminUserDAO;
import vn.chat.common.model.User;

import java.util.List;

/**
 * AdminUserBUS - Xử lý nghiệp vụ quản lý người dùng của Quản trị viên (A01).
 * Phân công: [TV1] Phụ trách chính
 */
public class AdminUserBUS {

    private final AdminUserDAO adminUserDAO = new AdminUserDAO();

    public List<User> getAllUsers() {
        // TODO: [TV1] Lấy danh sách toàn bộ người dùng hệ thống (A01)
        return adminUserDAO.findAllUsers();
    }

    public boolean lockOrUnlockUser(long userId, boolean lock) {
        // TODO: [TV1] Khóa hoặc mở khóa tài khoản người dùng (A01)
        return adminUserDAO.updateUserStatus(userId, lock);
    }

    public boolean resetPassword(long userId, String newPassword) {
        // TODO: [TV1] Đặt lại mật khẩu người dùng bởi Admin (A01)
        return adminUserDAO.resetPassword(userId, newPassword);
    }
}
