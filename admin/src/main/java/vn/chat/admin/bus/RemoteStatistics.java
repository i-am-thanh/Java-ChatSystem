package vn.chat.admin.bus;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import vn.chat.admin.bus.StatisticsBUS.ActivitySort;
import vn.chat.admin.bus.StatisticsBUS.ActivityStat;
import vn.chat.admin.bus.StatisticsBUS.CountOperator;
import vn.chat.admin.bus.StatisticsBUS.FriendStat;
import vn.chat.admin.bus.StatisticsBUS.UserSort;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thống kê A05–A09 ở chế độ server (Mốc 1 V2): gọi các lệnh ADMIN_STATS_* để PostgreSQL tính toán,
 * rồi đổi kết quả về đúng kiểu dữ liệu mà StatisticsBUS trả cho giao diện.
 * Phân công: [TV3]
 */
final class RemoteStatistics {

    /** Kết quả biểu đồ theo năm được giữ 2 giây: một lần vẽ A06/A09 gọi nhiều hàm cùng một năm. */
    private static final long CACHE_MILLIS = 2_000;
    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    private record Cached(JsonObject value, long at) { }

    private RemoteStatistics() {
    }

    // ===================== A05 =====================

    static List<User> newRegistrations(LocalDate from, LocalDate to, String name, UserSort sort) {
        JsonObject payload = AdminRuntime.data("fromDate", from, "toDate", to, "name", blankToNull(name),
                "sort", (sort == null ? UserSort.CREATED_NEWEST : sort).name());
        List<User> users = new ArrayList<>();
        for (JsonObject item : AdminRuntime.allPages("ADMIN_STATS_NEW_REGISTRATIONS", payload, "users")) {
            users.add(AdminRuntime.toUser(item));
        }
        return users;
    }

    // ===================== A06 =====================

    static int[] monthlyRegistrations(int year) {
        return months(yearly("ADMIN_STATS_MONTHLY_REGISTRATIONS", year), "months");
    }

    static List<Integer> registrationYears() {
        return years(yearly("ADMIN_STATS_MONTHLY_REGISTRATIONS", LocalDate.now().getYear()));
    }

    // ===================== A07 =====================

    static List<FriendStat> friendStats(String name, CountOperator op, Integer value, UserSort sort) {
        JsonObject payload = AdminRuntime.data("name", blankToNull(name),
                "operator", (op == null ? CountOperator.ALL : op).name(), "value", value,
                "sort", (sort == null ? UserSort.CREATED_NEWEST : sort).name());
        List<FriendStat> result = new ArrayList<>();
        for (JsonObject item : AdminRuntime.allPages("ADMIN_STATS_FRIENDS", payload, "items")) {
            result.add(new FriendStat(user(item), AdminRuntime.intOr(item, "directFriends", 0),
                    AdminRuntime.intOr(item, "friendsOfFriends", 0)));
        }
        return result;
    }

    // ===================== A08 =====================

    static List<ActivityStat> activityStats(LocalDate from, LocalDate to, String name, CountOperator op,
                                            Integer value, ActivitySort sort) {
        JsonObject payload = AdminRuntime.data("fromDate", from, "toDate", to, "name", blankToNull(name),
                "operator", (op == null ? CountOperator.ALL : op).name(), "value", value,
                "sort", (sort == null ? ActivitySort.OPENS_DESC : sort).name());
        List<ActivityStat> result = new ArrayList<>();
        for (JsonObject item : AdminRuntime.allPages("ADMIN_STATS_ACTIVITY", payload, "items")) {
            result.add(new ActivityStat(user(item), AdminRuntime.intOr(item, "appOpens", 0),
                    AdminRuntime.intOr(item, "directChatPartners", 0), AdminRuntime.intOr(item, "groupsChatted", 0)));
        }
        return result;
    }

    // ===================== A09 =====================

    static int[] monthlyActiveUsers(int year) {
        return months(yearly("ADMIN_STATS_MONTHLY_ACTIVITY", year), "months");
    }

    static int[] monthlyAppOpens(int year) {
        return months(yearly("ADMIN_STATS_MONTHLY_ACTIVITY", year), "monthlyOpens");
    }

    static int yearlyActiveUsers(int year) {
        return AdminRuntime.intOr(yearly("ADMIN_STATS_MONTHLY_ACTIVITY", year), "yearlyActiveUsers", 0);
    }

    static List<Integer> activityYears() {
        return years(yearly("ADMIN_STATS_MONTHLY_ACTIVITY", LocalDate.now().getYear()));
    }

    // ===================== Tiện ích =====================

    private static JsonObject yearly(String command, int year) {
        String key = command + ":" + year;
        Cached cached = CACHE.get(key);
        if (cached != null && System.currentTimeMillis() - cached.at() < CACHE_MILLIS) {
            return cached.value();
        }
        JsonObject value = AdminRuntime.call(command, AdminRuntime.data("year", year));
        CACHE.put(key, new Cached(value, System.currentTimeMillis()));
        return value;
    }

    private static int[] months(JsonObject result, String key) {
        int[] months = new int[12];
        JsonArray arr = result.getAsJsonArray(key);
        for (int i = 0; arr != null && i < 12 && i < arr.size(); i++) {
            months[i] = arr.get(i).getAsInt();
        }
        return months;
    }

    /** Các năm có dữ liệu, luôn gồm năm hiện tại, tăng dần. */
    private static List<Integer> years(JsonObject result) {
        java.util.TreeSet<Integer> years = new java.util.TreeSet<>();
        years.add(LocalDate.now().getYear());
        JsonArray arr = result.getAsJsonArray("availableYears");
        if (arr != null) {
            arr.forEach(e -> years.add(e.getAsInt()));
        }
        return new ArrayList<>(years);
    }

    private static User user(JsonObject item) {
        User u = new User();
        u.setId(AdminRuntime.longOrNull(item, "userId"));
        u.setUsername(AdminRuntime.text(item, "username"));
        u.setFullName(AdminRuntime.text(item, "fullName"));
        u.setCreatedAt(AdminRuntime.parseDateTime(AdminRuntime.text(item, "createdAt")));
        return u;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
