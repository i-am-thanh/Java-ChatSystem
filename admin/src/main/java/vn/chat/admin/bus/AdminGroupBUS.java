package vn.chat.admin.bus;

import vn.chat.admin.dao.AdminGroupDAO;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.common.enums.GroupRole;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.User;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * AdminGroupBUS - Xử lý nghiệp vụ quản lý nhóm trò chuyện dành cho Admin (A03).
 * ADM-03: danh sách nhóm (lọc theo tên, sắp xếp theo tên / thời gian tạo),
 * danh sách thành viên và danh sách admin của một nhóm.
 * Phân công: [TV2] Phụ trách chính
 */
public class AdminGroupBUS {

    /** Sắp xếp danh sách nhóm. */
    public enum GroupSort {
        CREATED_NEWEST("Ngày tạo · Mới nhất"),
        CREATED_OLDEST("Ngày tạo · Cũ nhất"),
        NAME_AZ("Tên nhóm · A–Z"),
        NAME_ZA("Tên nhóm · Z–A");

        private final String label;

        GroupSort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Một dòng của bảng nhóm: nhóm, số thành viên và số admin hiện tại. */
    public static final class GroupSummary {
        private final Conversation group;
        private final int memberCount;
        private final int adminCount;

        public GroupSummary(Conversation group, int memberCount, int adminCount) {
            this.group = group;
            this.memberCount = memberCount;
            this.adminCount = adminCount;
        }

        public Conversation getGroup() {
            return group;
        }

        public int getMemberCount() {
            return memberCount;
        }

        public int getAdminCount() {
            return adminCount;
        }
    }

    /** Một thành viên của nhóm kèm vai trò. */
    public static final class GroupMember {
        private final User user;
        private final GroupRole role;

        public GroupMember(User user, GroupRole role) {
            this.user = user;
            this.role = role;
        }

        public User getUser() {
            return user;
        }

        public GroupRole getRole() {
            return role;
        }

        public boolean isAdmin() {
            return role == GroupRole.ADMIN;
        }
    }

    private final AdminGroupDAO adminGroupDAO = new AdminGroupDAO();
    private final Collator collator = Collator.getInstance(new Locale("vi", "VN"));

    public record Detail(GroupSummary group,List<GroupMember> members) {}
    public boolean isRemote(){return adminGroupDAO.isRemote();}
    public boolean currentSession(){return adminGroupDAO.currentSession();}
    public Detail detail(long id,String query,boolean admins){
        if(isRemote())return adminGroupDAO.detailRemote(id,query,admins);
        var group=getGroup(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy nhóm."));
        return new Detail(new GroupSummary(group,getMembers(id,"",false).size(),getMembers(id,"",true).size()),getMembers(id,query,admins));
    }

    public List<Conversation> getAllGroups() {
        return adminGroupDAO.findAllGroups();
    }

    public Optional<Conversation> getGroup(long groupId) {
        return adminGroupDAO.findGroupById(groupId);
    }

    /** ADM-03.01 - 03.02: lọc theo tên nhóm (không phân biệt dấu, hoa thường) và sắp xếp. */
    public List<GroupSummary> searchGroups(String nameKeyword, GroupSort sort) {
        return searchGroups(nameKeyword,null,null,sort);
    }

    public static void validateDateRange(LocalDate from,LocalDate to) {
        if(from!=null && to!=null && from.isAfter(to))
            throw new IllegalArgumentException("Từ ngày không được sau Đến ngày.");
    }

    public List<GroupSummary> searchGroups(String nameKeyword,LocalDate from,LocalDate to,GroupSort sort) {
        validateDateRange(from,to);
        if(isRemote())return adminGroupDAO.searchRemote(nameKeyword,from,to,sort);
        String kw = AdminUi.normalize(nameKeyword);
        Comparator<GroupSummary> byName = (a, b) -> collator.compare(nullToEmpty(a.getGroup().getName()),
                nullToEmpty(b.getGroup().getName()));
        Comparator<GroupSummary> byCreated = Comparator.comparing(s -> s.getGroup().getCreatedAt(),
                Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<GroupSummary> cmp;
        switch (sort == null ? GroupSort.CREATED_NEWEST : sort) {
            case CREATED_OLDEST:
                cmp = byCreated.thenComparing(byName);
                break;
            case NAME_AZ:
                cmp = byName;
                break;
            case NAME_ZA:
                cmp = byName.reversed();
                break;
            case CREATED_NEWEST:
            default:
                cmp = byCreated.reversed().thenComparing(byName);
                break;
        }
        return adminGroupDAO.findAllGroups().stream()
                .filter(g -> kw.isEmpty() || AdminUi.normalize(g.getName()).contains(kw))
                .filter(g -> (from==null && to==null) || g.getCreatedAt()!=null
                        && (from==null || !g.getCreatedAt().toLocalDate().isBefore(from))
                        && (to==null || !g.getCreatedAt().toLocalDate().isAfter(to)))
                .map(g -> {
                    List<ConversationMember> members = adminGroupDAO.findActiveMembers(g.getId());
                    int admins = (int) members.stream().filter(m -> m.getRole() == GroupRole.ADMIN).count();
                    return new GroupSummary(g, members.size(), admins);
                })
                .sorted(cmp)
                .collect(Collectors.toList());
    }

    /**
     * ADM-03.03 - 03.04: thành viên (hoặc chỉ admin) còn trong nhóm, lọc theo họ tên / username.
     * Admin đứng trước, sau đó theo họ tên.
     */
    public List<GroupMember> getMembers(long groupId, String keyword, boolean adminsOnly) {
        if(isRemote())return detail(groupId,keyword,adminsOnly).members();
        String kw = AdminUi.normalize(keyword);
        List<GroupMember> result = new ArrayList<>();
        for (ConversationMember m : adminGroupDAO.findActiveMembers(groupId)) {
            if (adminsOnly && m.getRole() != GroupRole.ADMIN) {
                continue;
            }
            adminGroupDAO.findUserById(m.getUserId()).ifPresent(u -> {
                boolean match = kw.isEmpty() || AdminUi.normalize(u.getFullName()).contains(kw)
                        || AdminUi.normalize(u.getUsername()).contains(kw);
                if (match) {
                    result.add(new GroupMember(u, m.getRole()));
                }
            });
        }
        result.sort(Comparator.comparing((GroupMember gm) -> !gm.isAdmin())
                .thenComparing((a, b) -> collator.compare(nullToEmpty(a.getUser().getFullName()),
                        nullToEmpty(b.getUser().getFullName()))));
        return result;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
