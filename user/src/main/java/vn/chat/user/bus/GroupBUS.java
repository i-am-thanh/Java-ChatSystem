package vn.chat.user.bus;

import vn.chat.common.model.Conversation;
import vn.chat.common.model.User;
import vn.chat.user.dao.GroupDAO;

import java.util.Collections;
import java.util.List;

/**
 * GroupBUS - Xử lý nghiệp vụ nhóm chat và phân quyền admin nhóm.
 * Phân công: [TV2] Phụ trách chính (U11)
 */
public class GroupBUS {

    private final GroupDAO groupDAO = new GroupDAO();

    /**
     * TODO: [TV2] Tạo nhóm chat mới (U11)
     */
    public Conversation createGroup(String groupName, long creatorId, List<Long> memberIds) {
        // TODO: [TV2] Khởi tạo nhóm chat và gán creatorId làm Admin nhóm
        return groupDAO.createGroup(groupName, creatorId, memberIds);
    }

    /**
     * TODO: [TV2] Thêm thành viên vào nhóm (U11)
     */
    public boolean addMember(long groupId, long actorId, long newMemberId) {
        // TODO: [TV2] Kiểm tra quyền hạn actorId và thêm thành viên
        return groupDAO.addMember(groupId, newMemberId);
    }

    /**
     * TODO: [TV2] Xóa thành viên khỏi nhóm (U11)
     */
    public boolean removeMember(long groupId, long actorId, long targetId) {
        // TODO: [TV2] Kiểm tra quyền admin nhóm trước khi xóa
        return groupDAO.removeMember(groupId, targetId);
    }

    /**
     * TODO: [TV2] Phân quyền Admin nhóm (BR-04.05: Tối đa 3 Admin) (U11)
     */
    public boolean assignAdmin(long groupId, long actorId, long targetId) {
        // TODO: [TV2] Ràng buộc tối đa 3 admin cho một nhóm
        return groupDAO.assignAdmin(groupId, targetId);
    }
}
