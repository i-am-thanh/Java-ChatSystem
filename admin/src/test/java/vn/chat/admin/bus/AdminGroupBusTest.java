package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.admin.bus.AdminGroupBUS.GroupMember;
import vn.chat.admin.bus.AdminGroupBUS.GroupSort;
import vn.chat.admin.bus.AdminGroupBUS.GroupSummary;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử nghiệp vụ A03 - Quản lý nhóm trên dữ liệu mẫu.
 */
@DisplayName("A03 - AdminGroupBUS")
class AdminGroupBusTest {

    private AdminGroupBUS bus;

    @BeforeEach
    void setUp() {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        bus = new AdminGroupBUS();
    }

    @Test
    @DisplayName("Danh sách nhóm có số thành viên và số admin")
    void listsGroupsWithCounts() {
        List<GroupSummary> groups = bus.searchGroups("", GroupSort.NAME_AZ);
        assertEquals(bus.getAllGroups().size(), groups.size());
        long javaId = bus.searchGroups("do an java", null).get(0).getGroup().getId();
        GroupSummary java = groups.stream()
                .filter(g -> g.getGroup().getId() == javaId).findFirst().orElseThrow();
        assertEquals(4, java.getMemberCount());
        assertEquals(3, java.getAdminCount());
        assertTrue(groups.stream().allMatch(g -> g.getAdminCount() <= g.getMemberCount()));
    }

    @Test
    @DisplayName("Lọc theo tên nhóm không phân biệt dấu và sắp xếp theo tên")
    void filtersAndSorts() {
        List<GroupSummary> java = bus.searchGroups("do an java", GroupSort.NAME_AZ);
        assertEquals(1, java.size());
        assertTrue(bus.searchGroups("khong co nhom nay", GroupSort.NAME_AZ).isEmpty());

        List<GroupSummary> az = bus.searchGroups("", GroupSort.NAME_AZ);
        List<GroupSummary> za = bus.searchGroups("", GroupSort.NAME_ZA);
        assertEquals(az.get(0).getGroup().getId(), za.get(za.size() - 1).getGroup().getId());
        assertEquals(bus.searchGroups("", GroupSort.CREATED_NEWEST).size(),
                bus.searchGroups("", GroupSort.CREATED_OLDEST).size());
    }

    @Test
    @DisplayName("Thành viên và admin của một nhóm, admin đứng trước, lọc theo tên/username")
    void membersAndAdmins() {
        long id = bus.searchGroups("do an java", null).get(0).getGroup().getId();
        List<GroupMember> members = bus.getMembers(id, "", false);
        List<GroupMember> admins = bus.getMembers(id, "", true);
        assertEquals(4, members.size());
        assertEquals(3, admins.size());
        assertTrue(admins.stream().allMatch(GroupMember::isAdmin));
        assertTrue(members.get(0).isAdmin());
        assertFalse(members.get(members.size() - 1).isAdmin());

        String username = members.get(0).getUser().getUsername();
        List<GroupMember> found = bus.getMembers(id, username, false);
        assertTrue(found.stream().anyMatch(m -> m.getUser().getUsername().equals(username)));
        assertTrue(bus.getMembers(id, "khong ai ten nay", false).isEmpty());
    }
}
