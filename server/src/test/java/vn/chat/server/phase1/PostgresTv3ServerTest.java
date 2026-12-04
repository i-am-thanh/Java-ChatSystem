package vn.chat.server.phase1;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Commands;
import vn.chat.common.protocol.ErrorCodes;
import vn.chat.common.protocol.Events;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp TV3 Phase 1 trên PostgreSQL + TLS thật:
 * NFR-12 (RBAC Admin), A01 CRUD/BCrypt/Lock/Friends/History, A02, U12/A04 Spam, A05-A09 Stats, U12 LLM.
 */
@Timeout(25)
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+")
class PostgresTv3ServerTest extends PostgresServerSupport {

    @Test
    void regularUserIsBlockedFromAllAdminCommands() throws Exception {
        try (var user = client()) {
            assertTrue(login(user, "nguyenvana", "Pass@123").successful());
            assertEquals(ErrorCodes.FORBIDDEN, request(user, Commands.ADMIN_USER_LIST, new JsonObject()).error().code());
            assertEquals(ErrorCodes.FORBIDDEN, request(user, Commands.ADMIN_LOGIN_HISTORY_LIST, new JsonObject()).error().code());
            assertEquals(ErrorCodes.FORBIDDEN, request(user, Commands.ADMIN_SPAM_LIST, new JsonObject()).error().code());
            assertEquals(ErrorCodes.FORBIDDEN, request(user, Commands.ADMIN_STATS_FRIENDS, new JsonObject()).error().code());
            assertEquals(ErrorCodes.FORBIDDEN, request(user, Commands.ADMIN_STATS_MONTHLY_ACTIVITY, new JsonObject()).error().code());
        }
    }

    @Test
    void adminUserCrudResetPasswordLockPushAndLoginHistory() throws Exception {
        try (var admin = client(); var victim = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());

            // 1. A01: Danh sách người dùng phân trang
            JsonObject listReq = new JsonObject();
            listReq.addProperty("query", "nguyen");
            listReq.addProperty("field", "ALL");
            listReq.addProperty("limit", 5);
            var listRes = request(admin, Commands.ADMIN_USER_LIST, listReq);
            assertTrue(listRes.successful());
            assertTrue(listRes.payload().get("total").getAsLong() >= 3);
            assertTrue(listRes.payload().getAsJsonArray("users").size() <= 5);

            // 2. A01: Tạo user mới (BCrypt)
            JsonObject createReq = new JsonObject();
            createReq.addProperty("username", "tv3_demo_user");
            createReq.addProperty("fullName", "Nguyễn Demo TV3");
            createReq.addProperty("email", "tv3_demo@chatme.vn");
            createReq.addProperty("password", "Demo@1234");
            createReq.addProperty("gender", "MALE");
            var created = request(admin, Commands.ADMIN_USER_CREATE, createReq);
            assertTrue(created.successful());
            long newUserId = created.payload().getAsJsonObject("user").get("id").getAsLong();

            // 3. A01: Đặt lại mật khẩu BCrypt -> xác minh đăng nhập mật khẩu mới thành công
            JsonObject resetReq = new JsonObject();
            resetReq.addProperty("userId", newUserId);
            resetReq.addProperty("newPassword", "NewPass@567");
            assertTrue(request(admin, Commands.ADMIN_USER_RESET_PASSWORD, resetReq).successful());
            assertFalse(login(victim, "tv3_demo_user", "Demo@1234").successful());
            assertTrue(login(victim, "tv3_demo_user", "NewPass@567").successful());

            // 4. A01: Khóa tài khoản -> đẩy ACCOUNT_LOCKED và thu hồi phiên ngay lập tức
            CompletableFuture<ServerConnection.Event> lockedEvent = new CompletableFuture<>();
            victim.addEventListener(ev -> {
                if (Events.ACCOUNT_LOCKED.equals(ev.name())) {
                    lockedEvent.complete(ev);
                }
            });

            JsonObject lockReq = new JsonObject();
            lockReq.addProperty("userId", newUserId);
            lockReq.addProperty("status", "LOCKED");
            var locked = request(admin, Commands.ADMIN_USER_SET_STATUS, lockReq);
            assertTrue(locked.successful());
            assertEquals("LOCKED", locked.payload().getAsJsonObject("user").get("status").getAsString());
            assertEquals(Events.ACCOUNT_LOCKED, lockedEvent.get(5, TimeUnit.SECONDS).name());
            assertEquals(ErrorCodes.UNAUTHENTICATED, request(victim, Commands.WHOAMI, new JsonObject()).error().code());
            assertEquals(ErrorCodes.LOCKED_ACCOUNT, login(victim, "tv3_demo_user", "NewPass@567").error().code());

            // 5. A01: Cập nhật thông tin + xem bạn bè của nguyenvana (id=2) + xóa user mới
            JsonObject updReq = new JsonObject();
            updReq.addProperty("userId", newUserId);
            updReq.addProperty("fullName", "Nguyễn Demo Updated");
            updReq.addProperty("email", "tv3_updated@chatme.vn");
            updReq.addProperty("gender", "OTHER");
            assertEquals("Nguyễn Demo Updated",
                    request(admin, Commands.ADMIN_USER_UPDATE, updReq).payload().getAsJsonObject("user").get("fullName").getAsString());

            JsonObject friendsReq = new JsonObject();
            friendsReq.addProperty("userId", 2L);
            var friendsRes = request(admin, Commands.ADMIN_USER_FRIENDS, friendsReq);
            assertTrue(friendsRes.successful());
            assertTrue(friendsRes.payload().get("total").getAsLong() >= 4);

            // 6. A02: Nhật ký đăng nhập toàn hệ thống ghi nhận cả admin lẫn tv3_demo_user
            JsonObject histReq = new JsonObject();
            histReq.addProperty("query", "tv3_demo_user");
            var histRes = request(admin, Commands.ADMIN_LOGIN_HISTORY_LIST, histReq);
            assertTrue(histRes.successful());
            assertEquals(1L, histRes.payload().get("total").getAsLong());

            JsonObject delReq = new JsonObject();
            delReq.addProperty("userId", newUserId);
            assertTrue(request(admin, Commands.ADMIN_USER_DELETE, delReq).successful());
        }
    }

    @Test
    void spamReportLifecycleAtomicLockAndDismiss() throws Exception {
        try (var reporter = client(); var admin = client()) {
            assertTrue(login(reporter, "nguyenvana", "Pass@123").successful());
            assertTrue(login(admin, "admin", "Admin@123").successful());

            // 1. User tự báo cáo chính mình -> INVALID_REQUEST
            JsonObject selfRep = new JsonObject();
            selfRep.addProperty("reportedUserId", 2L);
            selfRep.addProperty("reason", "Tự báo");
            assertEquals(ErrorCodes.INVALID_REQUEST, request(reporter, Commands.SPAM_REPORT_CREATE, selfRep).error().code());

            // 2. User báo cáo spam hợp lệ (targetId = 5 phamthid)
            JsonObject repReq = new JsonObject();
            repReq.addProperty("reportedUserId", 5L);
            repReq.addProperty("reason", "Gửi liên kết lừa đảo nhiều lần");
            var created = request(reporter, Commands.SPAM_REPORT_CREATE, repReq);
            assertTrue(created.successful());
            long reportId = created.payload().getAsJsonObject("report").get("id").getAsLong();

            // 3. Báo trùng khi đang PENDING -> CONFLICT
            assertEquals(ErrorCodes.CONFLICT, request(reporter, Commands.SPAM_REPORT_CREATE, repReq).error().code());

            // 4. Admin xem danh sách + chi tiết A04
            var listRes = request(admin, Commands.ADMIN_SPAM_LIST, new JsonObject());
            assertTrue(listRes.successful());
            assertTrue(listRes.payload().get("pendingCount").getAsLong() >= 1);

            JsonObject detailReq = new JsonObject();
            detailReq.addProperty("reportId", reportId);
            var detailRes = request(admin, Commands.ADMIN_SPAM_DETAIL, detailReq);
            assertTrue(detailRes.successful());
            assertEquals("phamthid", detailRes.payload().getAsJsonObject("detail")
                    .getAsJsonObject("reportedUser").get("username").getAsString());

            // 5. Admin khóa người bị báo cáo (nguyên tử: LOCKED user + RESOLVED report)
            var lockRes = request(admin, Commands.ADMIN_SPAM_LOCK_USER, detailReq);
            assertTrue(lockRes.successful());
            assertTrue(lockRes.payload().get("userLocked").getAsBoolean());
            assertEquals("RESOLVED", lockRes.payload().get("status").getAsString());

            // Xác minh người bị khóa không đăng nhập được nữa
            try (var lockedClient = client()) {
                assertEquals(ErrorCodes.LOCKED_ACCOUNT, login(lockedClient, "phamthid", "Pass@123").error().code());
            }

            // 6. Báo cáo khác -> Admin bỏ qua (DISMISS) không khóa tài khoản
            JsonObject rep2 = new JsonObject();
            rep2.addProperty("reportedUserId", 6L);
            rep2.addProperty("reason", "Báo cáo nhầm để test dismiss");
            long reportId2 = request(reporter, Commands.SPAM_REPORT_CREATE, rep2)
                    .payload().getAsJsonObject("report").get("id").getAsLong();
            JsonObject dismissReq = new JsonObject();
            dismissReq.addProperty("reportId", reportId2);
            var dismissRes = request(admin, Commands.ADMIN_SPAM_DISMISS, dismissReq);
            assertTrue(dismissRes.successful());
            assertFalse(dismissRes.payload().get("userLocked").getAsBoolean());
        }
    }

    @Test
    void statisticsA05ToA09AndLlmRewrite() throws Exception {
        try (var admin = client(); var user = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());
            assertTrue(login(user, "nguyenvana", "Pass@123").successful());

            // A05: Đăng ký mới
            var a05 = request(admin, Commands.ADMIN_STATS_NEW_REGISTRATIONS, new JsonObject());
            assertTrue(a05.successful());
            assertTrue(a05.payload().get("total").getAsLong() >= 20);

            // A06: Biểu đồ đăng ký 12 tháng
            JsonObject yrReq = new JsonObject();
            yrReq.addProperty("year", 2026);
            var a06 = request(admin, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, yrReq);
            assertTrue(a06.successful());
            assertEquals(12, a06.payload().getAsJsonArray("months").size());
            assertTrue(a06.payload().get("total").getAsInt() >= 1);

            // A07: Thống kê bạn bè (1-step & 2-step) + lọc > 0
            JsonObject a07Req = new JsonObject();
            a07Req.addProperty("operator", "GREATER");
            a07Req.addProperty("value", 0);
            var a07 = request(admin, Commands.ADMIN_STATS_FRIENDS, a07Req);
            assertTrue(a07.successful());
            JsonArray friendRows = a07.payload().getAsJsonArray("items");
            assertTrue(friendRows.size() > 0);
            for (var el : friendRows) {
                JsonObject row = el.getAsJsonObject();
                assertTrue(row.get("directFriends").getAsInt() > 0);
                assertTrue(row.get("friendsOfFriends").getAsInt() >= row.get("directFriends").getAsInt());
            }

            // A08: Thống kê hoạt động (đếm cả mở app vừa tạo khi login ở trên)
            var a08 = request(admin, Commands.ADMIN_STATS_ACTIVITY, new JsonObject());
            assertTrue(a08.successful());
            assertTrue(a08.payload().get("total").getAsLong() >= 2);

            // A09: Biểu đồ hoạt động 12 tháng
            var a09 = request(admin, Commands.ADMIN_STATS_MONTHLY_ACTIVITY, yrReq);
            assertTrue(a09.successful());
            assertEquals(12, a09.payload().getAsJsonArray("months").size());
            assertTrue(a09.payload().get("yearlyActiveUsers").getAsLong() >= 2);

            // U12: LLM_REWRITE qua server
            JsonObject llmReq = new JsonObject();
            llmReq.addProperty("draft", "Gửi mình file báo cáo nhé");
            llmReq.addProperty("tone", "POLITE");
            var llmRes = request(user, Commands.LLM_REWRITE, llmReq);
            assertTrue(llmRes.successful());
            assertFalse(llmRes.payload().get("suggestion").getAsString().isBlank());
        }
    }
}
