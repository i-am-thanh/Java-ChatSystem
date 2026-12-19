package vn.chat.server.phase1;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Commands;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A07 (Thống kê bạn bè) và A08 (Thống kê hoạt động) trên PostgreSQL + TLS thật:
 * lọc tên không phân biệt dấu (giống A05), sắp xếp tên tiếng Việt bằng Collator vi-VN
 * (chữ Đ không bị dồn xuống cuối) và phân trang nhất quán với thứ tự toàn bộ.
 * Phân công: [TV3]
 */
@Timeout(25)
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+")
class PostgresStatsFriendActivityTest extends PostgresServerSupport {

    private record Row(long id, String username, String fullName, int opens) { }

    private static final Collator VI = Collator.getInstance(new Locale("vi", "VN"));
    private static final Comparator<Row> NAME_AZ = Comparator.comparing(Row::fullName, VI).thenComparingLong(Row::id);
    private static final Comparator<Row> NAME_ZA = Comparator.comparing(Row::fullName, VI).reversed().thenComparingLong(Row::id);

    @Test
    void friendStatsNameFilterIgnoresAccentsAndCase() throws Exception {
        try (var admin = admin()) {
            List<String> cuong = usernames(all(admin, Commands.ADMIN_STATS_FRIENDS, "cuong", null, 20));
            assertTrue(cuong.contains("lequangc"), cuong::toString);
            assertEquals(cuong, usernames(all(admin, Commands.ADMIN_STATS_FRIENDS, "CƯỜNG", null, 20)));

            List<String> nguyen = usernames(all(admin, Commands.ADMIN_STATS_FRIENDS, "nguyen", null, 20));
            assertTrue(nguyen.contains("tendai_demo"), nguyen::toString); // "Nguyễn Hoàng Bảo ..." không có "nguyen" trong username
            assertTrue(nguyen.contains("nguyenvana"), nguyen::toString);

            // đ/Đ khớp d: "Đặng Văn Giang" tìm bằng "dang"
            assertTrue(usernames(all(admin, Commands.ADMIN_STATS_FRIENDS, "dang van", null, 20)).contains("dangvang"));
        }
    }

    @Test
    void friendStatsSortVietnameseNamesWithConsistentPages() throws Exception {
        try (var admin = admin()) {
            List<Row> az = all(admin, Commands.ADMIN_STATS_FRIENDS, null, "NAME_AZ", 20);
            assertSorted(az, NAME_AZ);
            assertBefore(az, "Đặng Văn Giang", "Hoàng Văn Em");
            assertEquals(az, all(admin, Commands.ADMIN_STATS_FRIENDS, null, "NAME_AZ", 3));
            assertSorted(all(admin, Commands.ADMIN_STATS_FRIENDS, null, "NAME_ZA", 4), NAME_ZA);
        }
    }

    @Test
    void activityStatsNameFilterIgnoresAccentsAndCase() throws Exception {
        try (var admin = admin()) {
            List<Row> cuong = all(admin, Commands.ADMIN_STATS_ACTIVITY, "cuong", null, 20);
            assertEquals(List.of("lequangc"), usernames(cuong));
            assertEquals(usernames(cuong), usernames(all(admin, Commands.ADMIN_STATS_ACTIVITY, "Cường", null, 20)));

            List<Row> nguyen = all(admin, Commands.ADMIN_STATS_ACTIVITY, "nguyen", null, 20);
            for (Row r : nguyen) {
                String folded = fold(r.fullName()) + " " + fold(r.username());
                assertTrue(folded.contains("nguyen"), r::toString);
            }
            assertTrue(usernames(nguyen).contains("nguyenvana"));
            assertEquals(nguyen.size(), page(admin, Commands.ADMIN_STATS_ACTIVITY, "nguyen", null, 0, 20)
                    .get("total").getAsInt());
        }
    }

    @Test
    void activityStatsSortVietnameseNamesWithConsistentPages() throws Exception {
        try (var admin = admin()) {
            List<Row> az = all(admin, Commands.ADMIN_STATS_ACTIVITY, null, "NAME_AZ", 20);
            assertTrue(az.size() >= 10, az::toString);
            assertSorted(az, NAME_AZ);
            assertBefore(az, "Đặng Văn Giang", "Võ Thị Phượng");
            assertEquals(az, all(admin, Commands.ADMIN_STATS_ACTIVITY, null, "NAME_AZ", 3));
            assertEquals(az.size(), page(admin, Commands.ADMIN_STATS_ACTIVITY, null, "NAME_AZ", 3, 3)
                    .get("total").getAsInt());

            assertSorted(all(admin, Commands.ADMIN_STATS_ACTIVITY, null, "NAME_ZA", 4), NAME_ZA);

            // Cùng số lần mở app thì tên xếp theo tiếng Việt
            Comparator<Row> opensDesc = Comparator.comparingInt(Row::opens).reversed().thenComparing(NAME_AZ);
            List<Row> byOpens = all(admin, Commands.ADMIN_STATS_ACTIVITY, null, "OPENS_DESC", 4);
            assertSorted(byOpens, opensDesc);
            assertEquals(az.size(), byOpens.size());
        }
    }

    private ServerConnection admin() throws Exception {
        ServerConnection admin = client();
        assertTrue(login(admin, "admin", "Admin@123").successful());
        return admin;
    }

    private static JsonObject page(ServerConnection admin, String command, String name, String sort,
                                   int offset, int limit) throws Exception {
        JsonObject payload = new JsonObject();
        if (name != null) payload.addProperty("name", name);
        if (sort != null) payload.addProperty("sort", sort);
        payload.addProperty("offset", offset);
        payload.addProperty("limit", limit);
        var response = request(admin, command, payload);
        assertTrue(response.successful(), () -> String.valueOf(response.error()));
        return response.payload();
    }

    /** Đọc hết mọi trang theo nextOffset với cỡ trang cho trước. */
    private static List<Row> all(ServerConnection admin, String command, String name, String sort, int limit) throws Exception {
        List<Row> rows = new ArrayList<>();
        int offset = 0;
        Integer total = null;
        while (offset >= 0) {
            JsonObject body = page(admin, command, name, sort, offset, limit);
            body.getAsJsonArray("items").forEach(e -> {
                JsonObject o = e.getAsJsonObject();
                rows.add(new Row(o.get("userId").getAsLong(), o.get("username").getAsString(),
                        o.get("fullName").getAsString(), o.has("appOpens") ? o.get("appOpens").getAsInt() : 0));
            });
            int pageTotal = body.get("total").getAsInt();
            if (total != null) {
                assertEquals(total, pageTotal, "total phải giống nhau ở mọi trang");
            }
            total = pageTotal;
            int next = body.get("nextOffset").getAsInt();
            assertEquals(next < 0 ? total : next, rows.size(), "nextOffset phải bằng số dòng đã đọc");
            offset = next;
        }
        return rows;
    }

    private static List<String> usernames(List<Row> rows) {
        return rows.stream().map(Row::username).toList();
    }

    private static void assertSorted(List<Row> rows, Comparator<Row> order) {
        List<Row> expected = new ArrayList<>(rows);
        expected.sort(order);
        assertEquals(expected, rows);
    }

    private static void assertBefore(List<Row> rows, String first, String later) {
        List<String> names = rows.stream().map(Row::fullName).toList();
        assertTrue(names.contains(first) && names.contains(later), names::toString);
        assertTrue(names.indexOf(first) < names.indexOf(later), names::toString);
    }

    private static String fold(String s) {
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }
}
