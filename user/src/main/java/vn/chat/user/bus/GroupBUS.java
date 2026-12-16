package vn.chat.user.bus;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.GroupRole;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.GroupEvent;
import vn.chat.common.model.User;
import vn.chat.user.dao.ChatDAO;
import vn.chat.user.dao.GroupDAO;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/** Nghiệp vụ U11; kiểm tra lại quyền và dữ liệu ở từng thao tác, GUI không truy cập mock. */
public class GroupBUS {
    private final vn.chat.user.net.RemoteChatData remote = vn.chat.user.net.ClientRuntime.enabled() ? new vn.chat.user.net.RemoteChatData() : null;
    private final GroupDAO groupDAO = remote == null ? new GroupDAO() : null;
    private final ChatDAO socialDAO = remote == null ? new ChatDAO() : null;

    public boolean isRemote(){return remote!=null;}
    public List<Long> pendingGroupLeaves(long group,long actor){return remote==null?List.of():remote.pendingGroupLeaves(group,actor);}
    public void approveGroupLeave(long group,long actor,long user){if(remote==null)throw new IllegalStateException("Cần kết nối server.");remote.approveGroupLeave(group,actor,user);}

    public record Member(long id, String username, String name, GroupRole role, AccountStatus status) {}
    public record GroupInfo(long id, String name, boolean encrypted, LocalDateTime createdAt,
                            boolean admin, int adminCount, List<Member> members) {}
    public record Candidate(long id, String username, String name) {}

    public Conversation createGroup(String name, long creatorId, List<Long> memberIds) {
        return createGroup(name, creatorId, memberIds, false);
    }

    public Conversation createGroup(String name, long creatorId, List<Long> memberIds, boolean encrypted) {
        if(remote!=null)return remote.create(creatorId,name,memberIds,encrypted);
        synchronized (ChatBUS.WRITE_LOCK) {
            User creator = activeUser(creatorId);
            String validName = validateName(name);
            if (memberIds == null || memberIds.stream().anyMatch(id -> id == null)) throw new IllegalArgumentException("Danh sách thành viên không hợp lệ.");
            LinkedHashSet<Long> uniqueIds = new LinkedHashSet<>(memberIds);
            uniqueIds.remove(creatorId);
            if (uniqueIds.isEmpty()) throw new IllegalArgumentException("Chọn ít nhất một thành viên khác ngoài bạn.");
            for (Long id : uniqueIds) validateAddedUser(creatorId, id);
            Conversation group = groupDAO.newGroup(validName, encrypted);
            GroupEvent event = groupDAO.newEvent(group.getId(), GroupEvent.Type.CREATED, creatorId, null,
                    nameOf(creator) + " đã tạo nhóm \"" + validName + "\".");
            groupDAO.insertGroup(group, creatorId, List.copyOf(uniqueIds), event);
            return group;
        }
    }

    public GroupInfo getGroup(long groupId, long viewerId) {
        if(remote!=null)return remote.group(groupId,viewerId).info();
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireGroup(groupId);
            ConversationMember viewer = currentMember(groupId, viewerId);
            List<Member> members = groupDAO.findCurrentMembers(groupId).stream().map(this::member)
                    .sorted(Comparator.comparing(Member::name, String.CASE_INSENSITIVE_ORDER).thenComparingLong(Member::id)).toList();
            return new GroupInfo(groupId, group.getName(), group.isEncrypted(), group.getCreatedAt(),
                    viewer.getRole() == GroupRole.ADMIN, adminCount(groupId), members);
        }
    }

    /** Tìm đúng username phục vụ thêm người; không thay màn tìm người/luồng bạn bè TV1. */
    public Candidate findCandidate(long actorId, Long groupId, String username) {
        if(remote!=null)return remote.candidate(actorId,username);
        synchronized (ChatBUS.WRITE_LOCK) {
            activeUser(actorId);
            if (groupId != null) requireAdmin(groupId, actorId);
            if (username == null || username.isBlank()) throw new IllegalArgumentException("Vui lòng nhập username.");
            User user = socialDAO.findUserByUsername(username);
            if (user == null) throw new IllegalArgumentException("Không tìm thấy username này.");
            validateAddedUser(actorId, user.getId());
            if (groupId != null) {
                ConversationMember member = groupDAO.findMembership(groupId, user.getId());
                if (member != null && member.getLeftAt() == null) throw new IllegalStateException("Người này đã là thành viên của nhóm.");
            }
            return new Candidate(user.getId(), user.getUsername(), nameOf(user));
        }
    }

    public Candidate getCreator(long userId) {
        if(remote!=null)return remote.creator(userId);
        User user = activeUser(userId);
        return new Candidate(user.getId(), user.getUsername(), nameOf(user));
    }

    public boolean renameGroup(long groupId, long actorId, String newName) {
        if(remote!=null){remote.mutate("GROUP_RENAME",groupId,actorId,"name",newName);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            String name = validateName(newName);
            if (name.equals(group.getName())) return true;
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.RENAMED, actorId, null,
                    nameOf(activeUser(actorId)) + " đã đổi tên nhóm từ \"" + group.getName() + "\" thành \"" + name + "\".");
            groupDAO.rename(group, name, event);
            return true;
        }
    }

    public boolean addMember(long groupId, long actorId, long newMemberId) {
        if(remote!=null){remote.mutate("GROUP_ADD_MEMBER",groupId,actorId,"targetId",newMemberId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            User target = validateAddedUser(actorId, newMemberId);
            ConversationMember previous = groupDAO.findMembership(groupId, newMemberId);
            if (previous != null && previous.getLeftAt() == null) throw new IllegalStateException("Người này đã là thành viên của nhóm.");
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.MEMBER_ADDED, actorId, newMemberId,
                    nameOf(activeUser(actorId)) + " đã thêm " + nameOf(target) + " vào nhóm.");
            groupDAO.addMember(group, newMemberId, event);
            return true;
        }
    }

    public boolean removeMember(long groupId, long actorId, long targetId) {
        if(remote!=null){remote.mutate("GROUP_REMOVE_MEMBER",groupId,actorId,"targetId",targetId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            if (actorId == targetId) throw new IllegalStateException("Dùng Rời nhóm để rời nhóm của bạn.");
            ConversationMember target = membership(groupId, targetId);
            if (target.getRole() == GroupRole.ADMIN) throw new IllegalStateException("Không thể xóa một admin khác. Người đó cần tự gỡ quyền hoặc tự rời nhóm.");
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.MEMBER_REMOVED, actorId, targetId,
                    nameOf(activeUser(actorId)) + " đã xóa " + displayName(targetId) + " khỏi nhóm.");
            groupDAO.removeMember(group, target, event);
            return true;
        }
    }

    public boolean assignAdmin(long groupId, long actorId, long targetId) {
        if(remote!=null){remote.mutate("GROUP_ASSIGN_ADMIN",groupId,actorId,"targetId",targetId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            ConversationMember target = eligibleAdmin(groupId, targetId);
            if (adminCount(groupId) >= 3) throw new IllegalStateException("Nhóm đã có đủ 3 quản trị viên.");
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.ADMIN_ASSIGNED, actorId, targetId,
                    nameOf(activeUser(actorId)) + " đã gán quyền admin cho " + displayName(targetId) + ".");
            groupDAO.setRole(group, target, GroupRole.ADMIN, event);
            return true;
        }
    }

    public boolean removeOwnAdmin(long groupId, long actorId) {
        if(remote!=null){remote.mutate("GROUP_REMOVE_ADMIN",groupId,actorId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            if (adminCount(groupId) <= 1) throw new IllegalStateException("Bạn là admin cuối cùng. Hãy chuyển quyền trước khi tự gỡ.");
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.ADMIN_REMOVED, actorId, actorId,
                    nameOf(activeUser(actorId)) + " đã tự gỡ quyền admin.");
            groupDAO.setRole(group, membership(groupId, actorId), GroupRole.MEMBER, event);
            return true;
        }
    }

    public boolean transferAdmin(long groupId, long actorId, long targetId) {
        if(remote!=null){remote.mutate("GROUP_TRANSFER_ADMIN",groupId,actorId,"targetId",targetId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireAdmin(groupId, actorId);
            ConversationMember target = eligibleAdmin(groupId, targetId);
            ConversationMember actor = membership(groupId, actorId);
            GroupEvent event = groupDAO.newEvent(groupId, GroupEvent.Type.ADMIN_TRANSFERRED, actorId, targetId,
                    nameOf(activeUser(actorId)) + " đã chuyển quyền admin cho " + displayName(targetId) + ".");
            groupDAO.transferAdmin(group, actor, target, event);
            return true;
        }
    }

    public List<Member> getSuccessors(long groupId, long actorId) {
        GroupInfo group = getGroup(groupId, actorId);
        if (!group.admin()) throw new IllegalStateException("Chỉ admin được chuyển quyền.");
        return group.members().stream().filter(member -> member.id() != actorId
                && member.role() == GroupRole.MEMBER && member.status() == AccountStatus.ACTIVE).toList();
    }

    public boolean leaveGroup(long groupId, long actorId, Long successorId) {
        if(remote!=null){if(successorId==null)remote.mutate("GROUP_LEAVE",groupId,actorId);else remote.mutate("GROUP_LEAVE",groupId,actorId,"successorId",successorId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            Conversation group = requireGroup(groupId);
            ConversationMember actor = currentMember(groupId, actorId);
            if (groupDAO.findCurrentMembers(groupId).size() <= 1) throw new IllegalStateException("Bạn là thành viên cuối cùng. Nhóm phải còn ít nhất một người.");
            boolean lastAdmin = actor.getRole() == GroupRole.ADMIN && adminCount(groupId) == 1;
            ConversationMember successor = null;
            List<GroupEvent> events = new ArrayList<>();
            if (lastAdmin) {
                if (successorId == null) throw new IllegalStateException("Chọn một thành viên ACTIVE tiếp quản quyền admin trước khi rời nhóm.");
                successor = eligibleAdmin(groupId, successorId);
                events.add(groupDAO.newEvent(groupId, GroupEvent.Type.ADMIN_TRANSFERRED, actorId, successorId,
                        nameOf(activeUser(actorId)) + " đã chuyển quyền admin cho " + displayName(successorId) + "."));
            } else if (successorId != null) {
                throw new IllegalArgumentException("Chỉ chọn người tiếp quản trong luồng admin cuối cùng rời nhóm.");
            }
            events.add(groupDAO.newEvent(groupId, GroupEvent.Type.MEMBER_LEFT, actorId, null,
                    nameOf(activeUser(actorId)) + " đã rời nhóm."));
            groupDAO.leaveGroup(group, actor, successor, events);
            return true;
        }
    }

    public List<GroupEvent> getGroupEvents(long groupId, long viewerId) {
        if(remote!=null)return remote.group(groupId,viewerId).events();
        synchronized (ChatBUS.WRITE_LOCK) {
            User viewer = socialDAO.findUser(viewerId);
            if (viewer == null || viewer.getStatus() != AccountStatus.ACTIVE) return List.of();
            return groupDAO.findVisibleEvents(groupId, viewerId);
        }
    }

    private Conversation requireGroup(long groupId) {
        Conversation group = groupDAO.findGroup(groupId);
        if (group == null) throw new IllegalStateException("Nhóm không tồn tại.");
        return group;
    }

    private Conversation requireAdmin(long groupId, long actorId) {
        Conversation group = requireGroup(groupId);
        if (currentMember(groupId, actorId).getRole() != GroupRole.ADMIN) throw new IllegalStateException("Chỉ quản trị viên được thực hiện thao tác này.");
        return group;
    }

    private ConversationMember currentMember(long groupId, long userId) {
        activeUser(userId);
        return membership(groupId, userId);
    }

    private ConversationMember membership(long groupId, long userId) {
        ConversationMember member = groupDAO.findMembership(groupId, userId);
        if (member == null || member.getLeftAt() != null) throw new IllegalStateException("Người dùng không còn là thành viên của nhóm.");
        return member;
    }

    private ConversationMember eligibleAdmin(long groupId, long targetId) {
        activeUser(targetId);
        ConversationMember target = membership(groupId, targetId);
        if (target.getRole() != GroupRole.MEMBER) throw new IllegalStateException("Chỉ có thể chọn một thành viên chưa là admin.");
        return target;
    }

    private User validateAddedUser(long actorId, long targetId) {
        if (actorId == targetId) throw new IllegalArgumentException("Bạn đã có trong nhóm.");
        User target = activeUser(targetId);
        if (socialDAO.hasBlock(actorId, targetId)) throw new IllegalStateException("Không thể thêm người có quan hệ chặn với bạn.");
        return target;
    }

    private User activeUser(long id) {
        User user = socialDAO.findUser(id);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) throw new IllegalStateException("Tài khoản không tồn tại hoặc không khả dụng.");
        return user;
    }

    private int adminCount(long groupId) {
        return (int) groupDAO.findCurrentMembers(groupId).stream().filter(member -> member.getRole() == GroupRole.ADMIN).count();
    }

    private Member member(ConversationMember membership) {
        User user = socialDAO.findUser(membership.getUserId());
        return new Member(membership.getUserId(), user == null ? "" : user.getUsername(),
                displayName(membership.getUserId()), membership.getRole(), user == null ? AccountStatus.LOCKED : user.getStatus());
    }

    private String displayName(long id) {
        User user = socialDAO.findUser(id);
        return user == null ? "Người dùng không còn khả dụng" : nameOf(user);
    }

    private String nameOf(User user) {
        return user.getFullName() == null || user.getFullName().isBlank() ? user.getUsername() : user.getFullName();
    }

    private String validateName(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Vui lòng nhập tên nhóm.");
        String name = value.trim();
        if (name.codePointCount(0, name.length()) > 150) throw new IllegalArgumentException("Tên nhóm tối đa 150 ký tự.");
        return name;
    }
}
