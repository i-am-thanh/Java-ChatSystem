package vn.chat.admin.bus;

import vn.chat.admin.dao.AdminUserDAO;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.Gender;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * AdminUserBUS - Xử lý toàn bộ nghiệp vụ Quản lý người dùng của Quản trị viên (A01 - ADM-01.01 đến ADM-01.11).
 * Phân công: [TV1] Phụ trách chính - Hỗ trợ hoàn thiện: [TV3]
 */
public class AdminUserBUS {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,30}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w-\\.]+@([\\w-]+\\.)+[\\w-]{2,4}$");

    public enum SortOption {
        NAME_ASC("Họ tên: A-Z"),
        NAME_DESC("Họ tên: Z-A"),
        CREATED_DESC("Thời gian tạo: Mới nhất"),
        CREATED_ASC("Thời gian tạo: Cũ nhất"),
        USERNAME_ASC("Username: A-Z");

        private final String label;

        SortOption(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Trường dùng để tìm kiếm ở A01 (ô chọn bên trái ô tìm kiếm). */
    public enum SearchField {
        ALL("Tên / username"),
        FULL_NAME("Họ tên"),
        USERNAME("Username");

        private final String label;

        SearchField(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final AdminUserDAO adminUserDAO = new AdminUserDAO();

    public List<User> getAllUsers() {
        return adminUserDAO.findAllUsers();
    }

    public Optional<User> getUserById(long userId) {
        return adminUserDAO.findUserById(userId);
    }

    public Optional<User> getUserByUsername(String username) {
        return adminUserDAO.findByUsername(username);
    }

    /**
     * Tìm kiếm và sắp xếp danh sách người dùng theo từ khóa, trạng thái và tiêu chí sắp xếp.
     */
    public List<User> searchUsers(String query, AccountStatus statusFilter, SortOption sort) {
        return searchUsers(query, SearchField.ALL, statusFilter, sort);
    }

    /**
     * Như trên nhưng chỉ tìm trong một trường (ADM-01.02: lọc theo tên / tên đăng nhập / trạng thái).
     * ALL tìm trong họ tên, username, email và địa chỉ.
     */
    public List<User> searchUsers(String query, SearchField field, AccountStatus statusFilter, SortOption sort) {
        List<User> list = adminUserDAO.findAllUsers();
        SearchField by = field != null ? field : SearchField.ALL;

        // 1. Lọc theo trạng thái
        if (statusFilter != null) {
            list = list.stream()
                    .filter(u -> u.getStatus() == statusFilter)
                    .toList();
        }

        // 2. Lọc theo từ khóa (họ tên, username, email) không phân biệt dấu/hoa thường
        if (query != null && !query.isBlank()) {
            String norm = AdminUi.normalize(query);
            list = list.stream()
                    .filter(u -> {
                        boolean byName = u.getFullName() != null && AdminUi.normalize(u.getFullName()).contains(norm);
                        boolean byUsername = u.getUsername() != null && AdminUi.normalize(u.getUsername()).contains(norm);
                        switch (by) {
                            case FULL_NAME:
                                return byName;
                            case USERNAME:
                                return byUsername;
                            case ALL:
                            default:
                                return byName || byUsername
                                        || (u.getEmail() != null && AdminUi.normalize(u.getEmail()).contains(norm))
                                        || (u.getAddress() != null && AdminUi.normalize(u.getAddress()).contains(norm));
                        }
                    })
                    .toList();
        }

        // 3. Sắp xếp
        List<User> result = new ArrayList<>(list);
        Comparator<User> comparator = switch (sort != null ? sort : SortOption.CREATED_DESC) {
            case NAME_ASC -> Comparator.comparing((User u) -> u.getFullName() != null ? AdminUi.normalize(u.getFullName()) : "", String.CASE_INSENSITIVE_ORDER);
            case NAME_DESC -> Comparator.comparing((User u) -> u.getFullName() != null ? AdminUi.normalize(u.getFullName()) : "", String.CASE_INSENSITIVE_ORDER).reversed();
            case USERNAME_ASC -> Comparator.comparing((User u) -> u.getUsername() != null ? u.getUsername().toLowerCase() : "", String.CASE_INSENSITIVE_ORDER);
            case CREATED_ASC -> Comparator.comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case CREATED_DESC -> Comparator.comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        };
        result.sort(comparator);
        return result;
    }

    /**
     * Thêm người dùng mới vào hệ thống (ADM-01.04).
     */
    public boolean createUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("Thông tin người dùng không được để trống");
        }
        String username = user.getUsername() != null ? user.getUsername().trim() : "";
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new IllegalArgumentException("Tên đăng nhập từ 3-30 ký tự, chỉ gồm chữ cái, số và dấu gạch dưới");
        }
        if (adminUserDAO.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("Tên đăng nhập \"" + username + "\" đã tồn tại trên hệ thống");
        }
        String fullName = user.getFullName() != null ? user.getFullName().trim() : "";
        if (fullName.isEmpty()) {
            throw new IllegalArgumentException("Họ và tên không được để trống");
        }
        String email = user.getEmail() != null ? user.getEmail().trim() : "";
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Địa chỉ email không đúng định dạng");
        }
        if (adminUserDAO.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Địa chỉ email \"" + email + "\" đã được sử dụng");
        }
        String password = user.getPassword();
        if (password == null || password.isBlank()) {
            user.setPassword("Pass@123"); // Mật khẩu mặc định nếu không truyền
        } else if (!isStrongPassword(password)) {
            throw new IllegalArgumentException("Mật khẩu phải từ 8 ký tự, gồm chữ hoa, chữ thường, số và ký tự đặc biệt");
        }

        user.setUsername(username);
        user.setFullName(fullName);
        user.setEmail(email);
        if (user.getStatus() == null) {
            user.setStatus(AccountStatus.ACTIVE);
        }
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(LocalDateTime.now());
        }
        user.setUpdatedAt(LocalDateTime.now());

        return adminUserDAO.insertUser(user);
    }

    /**
     * Cập nhật thông tin cá nhân người dùng (ADM-01.05).
     */
    public boolean updateUser(User user) {
        if (user == null || user.getId() == null) {
            throw new IllegalArgumentException("Người dùng cần cập nhật không tồn tại");
        }
        String fullName = user.getFullName() != null ? user.getFullName().trim() : "";
        if (fullName.isEmpty()) {
            throw new IllegalArgumentException("Họ và tên không được để trống");
        }
        String email = user.getEmail() != null ? user.getEmail().trim() : "";
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Địa chỉ email không đúng định dạng");
        }
        Optional<User> existingEmailUser = adminUserDAO.findByEmail(email);
        if (existingEmailUser.isPresent() && !existingEmailUser.get().getId().equals(user.getId())) {
            throw new IllegalArgumentException("Địa chỉ email \"" + email + "\" đã thuộc về tài khoản khác");
        }

        user.setFullName(fullName);
        user.setEmail(email);
        return adminUserDAO.updateUser(user);
    }

    /**
     * Khóa hoặc mở khóa tài khoản người dùng (ADM-01.06, ADM-01.07).
     */
    public boolean lockOrUnlockUser(long userId, boolean lock) {
        return adminUserDAO.updateUserStatus(userId, lock);
    }

    /**
     * Đặt lại mật khẩu mới cho người dùng (ADM-01.08).
     */
    public boolean resetPassword(long userId, String newPassword) {
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("Mật khẩu mới không được để trống");
        }
        if (!isStrongPassword(newPassword)) {
            throw new IllegalArgumentException("Mật khẩu mới phải từ 8 ký tự, gồm chữ hoa, chữ thường, số và ký tự đặc biệt");
        }
        return adminUserDAO.resetPassword(userId, newPassword);
    }

    /**
     * Xóa tài khoản người dùng khỏi hệ thống (ADM-01.09).
     */
    public boolean deleteUser(long userId) {
        if (userId == 1L) {
            throw new IllegalArgumentException("Không thể xóa tài khoản Quản trị viên hệ thống!");
        }
        return adminUserDAO.deleteUser(userId);
    }

    /**
     * Danh sách bạn bè của một người dùng (ADM-01.11).
     */
    public List<User> getUserFriends(long userId) {
        return adminUserDAO.findFriendsOfUser(userId);
    }

    /**
     * Danh sách lịch sử đăng nhập của một người dùng (ADM-01.10).
     */
    public List<LoginHistory> getUserLoginHistories(long userId) {
        return adminUserDAO.findLoginHistoriesOfUser(userId);
    }

    /**
     * Kiểm tra độ mạnh mật khẩu (tối thiểu 8 ký tự, chữ hoa, thường, số, ký tự đặc biệt).
     */
    public static boolean isStrongPassword(String password) {
        return password != null && password.length() >= 8
                && password.codePoints().anyMatch(Character::isUpperCase)
                && password.codePoints().anyMatch(Character::isLowerCase)
                && password.codePoints().anyMatch(Character::isDigit)
                && password.codePoints().anyMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c));
    }
}
