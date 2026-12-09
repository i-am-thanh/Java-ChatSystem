package vn.chat.server.phase1;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Commands;
import vn.chat.common.protocol.ErrorCodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A05 (Đăng ký mới) và A06 (Biểu đồ đăng ký) trên PostgreSQL + TLS thật:
 * ranh giới ngày/tháng/năm theo giờ Việt Nam, lọc tên bỏ dấu, sắp xếp tiếng Việt,
 * phân trang nhất quán, kiểm tra tham số và quyền Admin.
 * Dữ liệu thử nằm ở năm 2030–2032 để tách khỏi seed.
 */
@Timeout(25)
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+")
class PostgresStatsRegistrationTest extends PostgresServerSupport {

    @BeforeEach
    void seedRegistrations() throws Exception {
        String[][] rows = {
                // username, họ tên, created_at
                {"a05_anh", "Đặng Thị Ánh", "2031-01-31 23:30:00+07"},      // VN 31/01 -> tháng 1
                {"a05_hai", "Dương Hải", "2031-01-31 17:30:00+00"},         // VN 01/02 00:30 -> tháng 2
                {"a05_tu", "Ân Văn Tú", "2030-12-31 23:59:59+07"},          // vẫn thuộc năm 2030
                {"a05_lan", "Bùi Lan", "2031-12-31 23:59:00+07"},           // tháng 12/2031
                {"a05_nhien", "An Nhiên", "2032-01-01 00:00:00+07"},        // đã sang năm 2032
        };
        try (var connection = jdbc(); var insert = connection.prepareStatement(
                "INSERT INTO users (username, password_hash, full_name, email, created_at) "
                        + "VALUES (?, 'x', ?, ?, CAST(? AS timestamptz))")) {
            for (String[] row : rows) {
                insert.setString(1, row[0]);
                insert.setString(2, row[1]);
                insert.setString(3, row[0] + "@a05.test");
                insert.setString(4, row[2]);
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    @Test
    void monthlyChartUsesVietnamTimeAndContiguousYears() throws Exception {
        try (var admin = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());

            JsonObject result = ok(request(admin, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, year(2031)));
            assertEquals(2031, result.get("year").getAsInt());
            int[] months = ints(result.getAsJsonArray("months"));
            assertArrayEquals(new int[]{1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1}, months);
            assertEquals(3, result.get("total").getAsInt());

            // Năm 2030 chỉ có một người (giây cuối cùng của năm theo giờ VN)
            JsonObject y2030 = ok(request(admin, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, year(2030)));
            assertEquals(1, y2030.get("total").getAsInt());
            assertEquals(1, ints(y2030.getAsJsonArray("months"))[11]);

            // Danh sách năm liên tục từ năm sớm nhất (seed 2025) tới 2032, kể cả năm không có ai đăng ký
            List<Integer> years = new ArrayList<>();
            result.getAsJsonArray("availableYears").forEach(e -> years.add(e.getAsInt()));
            assertEquals(2025, years.get(0));
            assertEquals(2032, years.get(years.size() - 1));
            for (int i = 1; i < years.size(); i++) {
                assertEquals(years.get(i - 1) + 1, years.get(i));
            }

            // Năm không có dữ liệu vẫn đủ 12 tháng bằng 0
            JsonObject empty = ok(request(admin, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, year(2040)));
            assertArrayEquals(new int[12], ints(empty.getAsJsonArray("months")));
            assertEquals(ErrorCodes.INVALID_REQUEST,
                    request(admin, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, year(1999)).error().code());
        }
    }

    @Test
    void newRegistrationsFilterByVietnamDaysAndAccentInsensitiveName() throws Exception {
        try (var admin = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());

            // Hai đầu khoảng ngày được tính trọn ngày theo giờ VN
            assertEquals(List.of("a05_hai", "a05_anh"), usernames(ok(request(admin,
                    Commands.ADMIN_STATS_NEW_REGISTRATIONS, range("2031-01-31", "2031-02-01", null, null)))));
            assertEquals(List.of("a05_hai"), usernames(ok(request(admin,
                    Commands.ADMIN_STATS_NEW_REGISTRATIONS, range("2031-02-01", "2031-02-01", null, null)))));

            // Tìm không dấu, không phân biệt hoa thường, đ = d; tìm theo username; ký tự _ là chữ thường
            assertEquals(List.of("a05_anh"), usernames(ok(request(admin,
                    Commands.ADMIN_STATS_NEW_REGISTRATIONS, range("2030-01-01", "2032-12-31", "dang thi ANH", null)))));
            assertEquals(List.of("a05_anh"), usernames(ok(request(admin,
                    Commands.ADMIN_STATS_NEW_REGISTRATIONS, range("2030-01-01", "2032-12-31", "Ánh", null)))));
            assertEquals(List.of("a05_lan"), usernames(ok(request(admin,
                    Commands.ADMIN_STATS_NEW_REGISTRATIONS, range("2030-01-01", "2032-12-31", "05_LAN", null)))));
            assertEquals(0, ok(request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS,
                    range("2030-01-01", "2032-12-31", "a05%", null))).get("total").getAsInt());
        }
    }

    @Test
    void newRegistrationsSortAndPaginateConsistently() throws Exception {
        try (var admin = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());

            assertEquals(List.of("a05_nhien", "a05_lan", "a05_hai", "a05_anh", "a05_tu"),
                    allPages(admin, range("2030-01-01", "2032-12-31", null, "CREATED_NEWEST")));
            assertEquals(List.of("a05_tu", "a05_anh", "a05_hai", "a05_lan", "a05_nhien"),
                    allPages(admin, range("2030-01-01", "2032-12-31", null, "CREATED_OLDEST")));
            // Bảng chữ cái tiếng Việt: A < Â < B < D < Đ
            List<String> az = allPages(admin, range("2030-01-01", "2032-12-31", null, "NAME_AZ"));
            assertEquals(List.of("a05_nhien", "a05_tu", "a05_lan", "a05_hai", "a05_anh"), az);
            List<String> za = allPages(admin, range("2030-01-01", "2032-12-31", null, "NAME_ZA"));
            List<String> reversed = new ArrayList<>(az);
            Collections.reverse(reversed);
            assertEquals(reversed, za);
        }
    }

    @Test
    void invalidParametersAndNonAdminAreRejected() throws Exception {
        try (var admin = client(); var user = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());
            assertTrue(login(user, "nguyenvana", "Pass@123").successful());

            assertEquals(ErrorCodes.INVALID_REQUEST, request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS,
                    range(null, null, null, "EMAIL_ASC")).error().code());
            assertEquals(ErrorCodes.INVALID_REQUEST, request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS,
                    range(null, null, "x".repeat(201), null)).error().code());
            assertEquals(ErrorCodes.INVALID_REQUEST, request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS,
                    range("2031-02-01", "2031-01-01", null, null)).error().code());
            assertEquals(ErrorCodes.INVALID_REQUEST, request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS,
                    range("01/02/2031", null, null, null)).error().code());

            assertEquals(ErrorCodes.FORBIDDEN,
                    request(user, Commands.ADMIN_STATS_NEW_REGISTRATIONS, new JsonObject()).error().code());
            assertEquals(ErrorCodes.FORBIDDEN,
                    request(user, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, year(2031)).error().code());
        }
    }

    // ===================== Tiện ích =====================

    /** Gom mọi trang với limit 2 và kiểm tra total/nextOffset không đổi giữa các trang. */
    private List<String> allPages(ServerConnection admin, JsonObject filter) throws Exception {
        List<String> result = new ArrayList<>();
        int offset = 0;
        Long total = null;
        while (offset >= 0) {
            JsonObject page = filter.deepCopy();
            page.addProperty("offset", offset);
            page.addProperty("limit", 2);
            JsonObject body = ok(request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS, page));
            long pageTotal = body.get("total").getAsLong();
            if (total != null) {
                assertEquals(total, pageTotal);
            }
            total = pageTotal;
            List<String> names = usernames(body);
            assertTrue(names.size() <= 2);
            result.addAll(names);
            offset = body.get("nextOffset").getAsInt();
        }
        assertEquals(total, (long) result.size());
        return result;
    }

    private static JsonObject ok(ServerConnection.Response response) {
        assertTrue(response.successful(), () -> String.valueOf(response.error()));
        return response.payload();
    }

    private static JsonObject year(int year) {
        JsonObject json = new JsonObject();
        json.addProperty("year", year);
        return json;
    }

    private static JsonObject range(String from, String to, String name, String sort) {
        JsonObject json = new JsonObject();
        if (from != null) json.addProperty("fromDate", from);
        if (to != null) json.addProperty("toDate", to);
        if (name != null) json.addProperty("name", name);
        if (sort != null) json.addProperty("sort", sort);
        return json;
    }

    private static List<String> usernames(JsonObject body) {
        List<String> names = new ArrayList<>();
        body.getAsJsonArray("users").forEach(e -> names.add(e.getAsJsonObject().get("username").getAsString()));
        return names;
    }

    private static int[] ints(JsonArray array) {
        int[] values = new int[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsInt();
        }
        return values;
    }
}
