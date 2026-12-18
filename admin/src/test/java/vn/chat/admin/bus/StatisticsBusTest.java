package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.admin.bus.StatisticsBUS.ActivitySort;
import vn.chat.admin.bus.StatisticsBUS.ActivityStat;
import vn.chat.admin.bus.StatisticsBUS.CountOperator;
import vn.chat.admin.bus.StatisticsBUS.FriendStat;
import vn.chat.admin.bus.StatisticsBUS.RangePreset;
import vn.chat.admin.bus.StatisticsBUS.UserSort;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử nghiệp vụ thống kê A05 - A09 trên dữ liệu mẫu.
 * Phân công: [TV3]
 */
@DisplayName("A05-A09 - StatisticsBUS")
class StatisticsBusTest {

    private StatisticsBUS bus;

    @BeforeEach
    void setUp() {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        bus = new StatisticsBUS();
    }

    private static FriendStat find(List<FriendStat> stats, String username) {
        return stats.stream().filter(s -> s.getUser().getUsername().equals(username)).findFirst().orElseThrow();
    }

    // ----- A05 -----

    @Test
    @DisplayName("A05: người đăng ký trong tháng 11/2026, mới nhất trước")
    void newRegistrationsInNovember() {
        List<User> users = bus.getNewRegistrations(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 17),
                "", UserSort.CREATED_NEWEST);
        assertEquals(5, users.size());
        assertEquals("quachgiahuy", users.get(0).getUsername());
        assertEquals("vuhainam", users.get(users.size() - 1).getUsername());
    }

    @Test
    @DisplayName("A05: lọc tên không phân biệt dấu, tất cả thời gian")
    void filtersNameWithoutAccents() {
        List<User> users = bus.getNewRegistrations(null, null, "bao ngoc", UserSort.NAME_AZ);
        assertEquals(1, users.size());
        assertEquals("luubaongoc", users.get(0).getUsername());
        assertEquals(MockDatabase.getInstance().getUsers().size(),
                bus.getNewRegistrations(null, null, "", UserSort.NAME_AZ).size());
    }

    @Test
    @DisplayName("A05: khoảng chọn nhanh và lỗi từ ngày sau đến ngày")
    void rangePresets() {
        LocalDate today = LocalDate.of(2026, 11, 17);
        assertArrayEquals(new LocalDate[]{LocalDate.of(2026, 11, 1), today},
                StatisticsBUS.resolveRange(RangePreset.THIS_MONTH, today));
        assertArrayEquals(new LocalDate[]{LocalDate.of(2026, 11, 11), today},
                StatisticsBUS.resolveRange(RangePreset.LAST_7_DAYS, today));
        assertNull(StatisticsBUS.resolveRange(RangePreset.CUSTOM, today));
        assertThrows(IllegalArgumentException.class, () -> bus.getNewRegistrations(
                LocalDate.of(2026, 11, 17), LocalDate.of(2026, 11, 1), "", UserSort.NAME_AZ));
    }

    // ----- A06 -----
    @Test
    void registrationEmailFilterAndSort() {
        var users = MockDatabase.getInstance().getUsers();
        User a = users.get(0), b = users.get(1);
        a.setEmail("Z.last@unique.test");
        b.setEmail("a.first@unique.test");
        var asc = bus.getNewRegistrations(null, null, " @UNIQUE.TEST ", UserSort.EMAIL_AZ);
        assertEquals(List.of(b, a), asc);
        assertEquals(List.of(a, b), bus.getNewRegistrations(null, null, "@unique.test", UserSort.EMAIL_ZA));
        LocalDate day = a.getCreatedAt().toLocalDate();
        assertEquals(List.of(a), bus.getNewRegistrations(day, day, "z.last@", UserSort.EMAIL_AZ));
        assertTrue(bus.getNewRegistrations(null, null, "missing@unique.test", UserSort.EMAIL_AZ).isEmpty());
        a.setEmail(null);
        assertDoesNotThrow(() -> bus.getNewRegistrations(null, null, "", UserSort.EMAIL_ZA));
    }

    @Test
    @DisplayName("A06: đủ 12 tháng, tháng không có ai vẫn bằng 0")
    void monthlyRegistrations() {
        int[] y2026 = bus.getMonthlyRegistrations(2026);
        assertEquals(12, y2026.length);
        assertArrayEquals(new int[]{1, 1, 1, 1, 0, 1, 0, 1, 0, 2, 5, 0}, y2026);
        assertEquals(13, Arrays.stream(bus.getMonthlyRegistrations(2025)).sum());
        assertArrayEquals(new int[12], bus.getMonthlyRegistrations(2020));
        assertTrue(bus.getRegistrationYears().containsAll(List.of(2025, 2026)));
    }

    // ----- A07 -----

    @Test
    @DisplayName("A07: bạn trực tiếp và bạn trong 2 bước (gồm bạn trực tiếp, không trùng, không tính mình)")
    void friendStats() {
        List<FriendStat> stats = bus.getFriendStats("", CountOperator.ALL, null, UserSort.NAME_AZ);
        assertEquals(MockDatabase.getInstance().getUsers().size(), stats.size());
        FriendStat an = find(stats, "nguyenvana");
        assertEquals(5, an.getDirectFriends());
        assertEquals(9, an.getFriendsWithinTwoSteps());
        FriendStat bich = find(stats, "tranthib");
        assertEquals(3, bich.getDirectFriends());
        assertEquals(7, bich.getFriendsWithinTwoSteps());
        FriendStat lonely = find(stats, "khac_demo");
        assertEquals(0, lonely.getDirectFriends());
        assertEquals(0, lonely.getFriendsWithinTwoSteps());
    }

    @Test
    @DisplayName("A07: lọc số bạn trực tiếp bằng, nhỏ hơn, lớn hơn")
    void friendCountOperators() {
        List<FriendStat> greater = bus.getFriendStats("", CountOperator.GREATER, 3, UserSort.NAME_AZ);
        assertEquals(1, greater.size());
        assertEquals("nguyenvana", greater.get(0).getUser().getUsername());
        List<FriendStat> equal = bus.getFriendStats("", CountOperator.EQUAL, 3, UserSort.NAME_AZ);
        assertEquals(1, equal.size());
        assertEquals("tranthib", equal.get(0).getUser().getUsername());
        assertTrue(bus.getFriendStats("", CountOperator.LESS, 1, UserSort.NAME_AZ).stream()
                .allMatch(s -> s.getDirectFriends() == 0));
        assertThrows(IllegalArgumentException.class,
                () -> bus.getFriendStats("", CountOperator.EQUAL, null, UserSort.NAME_AZ));
    }

    // ----- A08 -----

    @Test
    @DisplayName("A08: số lần mở app, số người và số nhóm đã chat")
    void activityStats() {
        List<ActivityStat> nov = bus.getActivityStats(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 16),
                "", CountOperator.ALL, null, ActivitySort.OPENS_DESC);
        ActivityStat anNov = nov.stream().filter(s -> s.getUser().getUsername().equals("nguyenvana")).findFirst().orElseThrow();
        assertEquals(9, anNov.getAppOpens());
        assertTrue(nov.stream().allMatch(s -> s.getAppOpens() + s.getChattedPeople() + s.getChattedGroups() > 0));

        List<ActivityStat> all = bus.getActivityStats(null, null, "nguyen van an", CountOperator.ALL, null, ActivitySort.NAME_AZ);
        ActivityStat an = all.stream().filter(s -> s.getUser().getUsername().equals("nguyenvana")).findFirst().orElseThrow();
        assertEquals(2, an.getChattedPeople());
        assertEquals(1, an.getChattedGroups());
    }

    @Test
    @DisplayName("A08: lọc theo số lần mở app")
    void activityCountFilter() {
        List<ActivityStat> list = bus.getActivityStats(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 16),
                "", CountOperator.GREATER, 8, ActivitySort.OPENS_DESC);
        assertEquals(8, list.size());
        assertTrue(list.stream().allMatch(s -> s.getAppOpens() > 8));
        assertThrows(IllegalArgumentException.class, () -> bus.getActivityStats(null, null, "",
                CountOperator.LESS, null, ActivitySort.OPENS_DESC));
    }

    // ----- A09 -----

    @Test
    @DisplayName("A09: số người dùng khác nhau có mở app theo tháng")
    void monthlyActiveUsers() {
        int[] y2026 = bus.getMonthlyActiveUsers(2026);
        assertEquals(12, y2026.length);
        assertEquals(14, y2026[0]);
        assertEquals(14, y2026[10]);
        assertEquals(0, y2026[11]);
        assertEquals(120, bus.getMonthlyAppOpens(2026)[10]);
        assertTrue(bus.getActivityYears().containsAll(List.of(2025, 2026)));
    }

    @Test
    @DisplayName("A09: số người mở app trong năm không đếm trùng người mở nhiều tháng")
    void yearlyActiveUsers() {
        int[] y2026 = bus.getMonthlyActiveUsers(2026);
        int peak = Arrays.stream(y2026).max().orElse(0);
        assertEquals(14, bus.getYearlyActiveUsers(2026));
        assertTrue(bus.getYearlyActiveUsers(2026) >= peak);
        assertTrue(bus.getYearlyActiveUsers(2026) < Arrays.stream(y2026).sum());
        assertEquals(0, bus.getYearlyActiveUsers(2020));
    }
}
