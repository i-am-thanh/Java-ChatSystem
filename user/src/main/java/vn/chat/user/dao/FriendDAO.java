package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;

import java.util.Collections;
import java.util.List;

/**
 * FriendDAO - Tầng truy xuất dữ liệu quan hệ bạn bè.
 * Phân công: [TV1] Phụ trách chính
 */
public class FriendDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findFriendsByUserId(long userId) {
        // TODO: [TV1] Truy xuất danh sách bạn bè từ cơ sở dữ liệu
        return Collections.emptyList();
    }

    public boolean insertFriendRequest(long senderId, long receiverId) {
        // TODO: [TV1] Lưu lời mời kết bạn mới
        return true;
    }

    public boolean updateFriendRequest(long requestId, boolean accept) {
        // TODO: [TV1] Cập nhật trạng thái lời mời
        return true;
    }

    public boolean removeFriendshipOrBlock(long userId, long targetId, boolean block) {
        // TODO: [TV1] Xử lý xóa quan hệ bạn bè và chặn
        return true;
    }
}
