package vn.chat.admin.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử nghiệp vụ A04 (ADM-04.01 đến ADM-04.05) trên dữ liệu mẫu.
 * Phân công: [TV3]
 */
@DisplayName("A04 - SpamBUS")
class SpamBusTest {

    private SpamBUS spamBUS;

    @BeforeEach
    void setUp() {
        // Nạp lại dữ liệu mẫu sạch: các test khác có thể đã khóa/sửa người dùng trong MockDatabase dùng chung
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        spamBUS = new SpamBUS();
    }

    private User user(String username) {
        return MockDatabase.getInstance().getUsers().stream()
                .filter(u -> u.getUsername().equals(username)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Danh sách có đủ báo cáo chờ xử lý và đã xử lý")
    void listsPendingAndResolved() {
        List<SpamReport> all = spamBUS.searchReports(null, "", null, null, null);
        assertEquals(10, all.size());
        assertEquals(6, SpamBUS.count(all, SpamReportStatus.PENDING));
        assertEquals(4, SpamBUS.count(all, SpamReportStatus.RESOLVED));
        assertEquals(10, SpamBUS.count(all, null));
    }

    @Test
    @DisplayName("Lọc theo username người bị báo cáo và người báo cáo")
    void filtersByUsername() {
        List<SpamReport> reported = spamBUS.searchReports(SpamBUS.UserField.REPORTED, "SPAMMER", null, null, null);
        assertEquals(2, reported.size());
        assertTrue(reported.stream().allMatch(r -> r.getReportedUserId().equals(user("spammer01").getId())));

        List<SpamReport> reporter = spamBUS.searchReports(SpamBUS.UserField.REPORTER, "nguyenvana", null, null, null);
        assertEquals(2, reporter.size());
        assertTrue(reporter.stream().allMatch(r -> r.getReporterId().equals(user("nguyenvana").getId())));
    }

    @Test
    void filtersEmailForBothRolesAndCombinesWithDates() {
        User reporter = user("nguyenvana");
        User reported = user("tranthib");
        reporter.setEmail("reporter.unique@example.test");
        reported.setEmail("target.unique@example.test");
        var byReporter = spamBUS.searchReports(SpamBUS.UserField.REPORTER,
                " REPORTER.UNIQUE@EXAMPLE.TEST ", null, null, null);
        assertFalse(byReporter.isEmpty());
        assertTrue(byReporter.stream().allMatch(r -> r.getReporterId().equals(reporter.getId())));
        var byTarget = spamBUS.searchReports(SpamBUS.UserField.REPORTED,
                "target.unique@", null, null, null);
        assertFalse(byTarget.isEmpty());
        assertTrue(byTarget.stream().allMatch(r -> r.getReportedUserId().equals(reported.getId())));
        LocalDate day = byTarget.get(0).getReportedAt().toLocalDate();
        var dated = spamBUS.searchReports(SpamBUS.UserField.REPORTED, "target.unique@", day, day, null);
        assertFalse(dated.isEmpty());
        assertTrue(dated.stream().allMatch(r -> r.getReportedAt().toLocalDate().equals(day)));
        assertTrue(spamBUS.searchReports(null, "missing@example.test", null, null, null).isEmpty());
        reported.setEmail(null);
        assertTrue(spamBUS.searchReports(null, "target.unique@", null, null, null).isEmpty());
    }

    @Test
    @DisplayName("Lọc theo khoảng ngày, gồm cả hai đầu")
    void filtersByDate() {
        LocalDate day = LocalDate.of(2026, 11, 16);
        List<SpamReport> list = spamBUS.searchReports(null, "", day, day, null);
        assertEquals(4, list.size());
        assertTrue(list.stream().allMatch(r -> r.getReportedAt().toLocalDate().equals(day)));
    }

    @Test
    @DisplayName("Từ ngày sau đến ngày thì báo lỗi")
    void rejectsInvertedRange() {
        assertThrows(IllegalArgumentException.class, () -> spamBUS.searchReports(null, "",
                LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 1), null));
    }

    @Test
    @DisplayName("Sắp xếp theo thời gian và theo username")
    void sorts() {
        List<SpamReport> newest = spamBUS.searchReports(null, "", null, null, SpamBUS.SortOption.NEWEST);
        List<SpamReport> oldest = spamBUS.searchReports(null, "", null, null, SpamBUS.SortOption.OLDEST);
        assertEquals("SR010", SpamBUS.code(newest.get(0).getId()));
        assertEquals("SR003", SpamBUS.code(oldest.get(0).getId()));
        for (int i = 1; i < newest.size(); i++) {
            assertFalse(newest.get(i).getReportedAt().isAfter(newest.get(i - 1).getReportedAt()));
        }
        List<SpamReport> byReported = spamBUS.searchReports(null, "", null, null, SpamBUS.SortOption.REPORTED_AZ);
        assertEquals("dangvang", spamBUS.usernameOf(byReported.get(0).getReportedUserId()));
    }

    @Test
    @DisplayName("Hai báo cáo cùng giây xếp theo mã ở cả hai chiều thời gian")
    void sameSecondReportsUseIdTieBreak() {
        LocalDateTime sameSecond = LocalDateTime.of(2026, 11, 20, 10, 0, 0);
        // Thêm SR012 trước SR011 để thứ tự không phụ thuộc thứ tự chèn
        for (long id : new long[]{12, 11}) {
            SpamReport r = new SpamReport(id, user("nguyenvana").getId(), user("tranthib").getId(),
                    null, "Báo cáo cùng thời điểm", SpamReportStatus.PENDING);
            r.setReportedAt(sameSecond);
            MockDatabase.getInstance().getSpamReports().add(r);
        }

        List<SpamReport> oldest = spamBUS.searchReports(null, "", null, null, SpamBUS.SortOption.OLDEST);
        assertEquals(List.of("SR011", "SR012"), codes(oldest.subList(oldest.size() - 2, oldest.size())));

        List<SpamReport> newest = spamBUS.searchReports(null, "", null, null, SpamBUS.SortOption.NEWEST);
        assertEquals(List.of("SR012", "SR011"), codes(newest.subList(0, 2)));
    }

    private static List<String> codes(List<SpamReport> reports) {
        return reports.stream().map(r -> SpamBUS.code(r.getId())).toList();
    }

    @Test
    @DisplayName("Khóa người bị báo cáo: tài khoản LOCKED, báo cáo đã xử lý, không xử lý lại được")
    void locksReportedUser() {
        SpamReport sr10 = spamBUS.getReport(10);
        assertEquals(SpamReportStatus.PENDING, sr10.getStatus());
        spamBUS.lockReportedUser(10);
        assertEquals(SpamReportStatus.RESOLVED, spamBUS.getReport(10).getStatus());
        assertEquals(AccountStatus.LOCKED, user("tranthib").getStatus());
        assertThrows(IllegalStateException.class, () -> spamBUS.lockReportedUser(10));
        assertThrows(IllegalStateException.class, () -> spamBUS.dismissReport(10));
    }

    @Test
    @DisplayName("Bỏ qua báo cáo: đã xử lý nhưng không khóa ai")
    void dismissesReport() {
        spamBUS.dismissReport(4);
        assertEquals(SpamReportStatus.RESOLVED, spamBUS.getReport(4).getStatus());
        assertEquals(AccountStatus.ACTIVE, user("donamk").getStatus());
    }

    @Test
    @DisplayName("Báo cáo không tồn tại thì báo lỗi")
    void unknownReport() {
        assertThrows(IllegalArgumentException.class, () -> spamBUS.lockReportedUser(999));
    }
}
