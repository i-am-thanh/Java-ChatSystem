package vn.chat.server.phase1;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Commands;
import vn.chat.common.protocol.ErrorCodes;

import static org.junit.jupiter.api.Assertions.*;

/**
 * U12/A04 trên PostgreSQL + TLS thật: tin nhắn đính kèm báo cáo spam phải nằm trong cuộc trò chuyện
 * mà người báo cáo đang tham gia và do chính người bị báo cáo gửi; A04 xem đúng người gửi thật.
 * Seed: tin #1 (tranthib gửi trong c1 của nguyenvana/tranthib), tin #7 (lequangc gửi trong nhóm c3),
 * tin #11 (lequangc gửi trong c2 của nguyenvana/lequangc); buithih chỉ ở nhóm c5.
 * Phân công: [TV3]
 */
@Timeout(25)
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+")
class PostgresSpamEvidenceTest extends PostgresServerSupport {

    private static final String NOT_FOUND_TEXT = "Không tìm thấy tin nhắn đính kèm.";
    private static final String WRONG_SENDER_TEXT = "Tin nhắn đính kèm không phải của người bị báo cáo.";

    @Test
    void messageFromAnotherConversationIsRejectedLikeAMissingMessage() throws Exception {
        try (var reporter = client()) {
            assertTrue(login(reporter, "buithih", "Pass@123").successful());

            // Tái hiện lỗi: buithih đính kèm tin #1 của cuộc trò chuyện riêng nguyenvana/tranthib
            var foreign = request(reporter, Commands.SPAM_REPORT_CREATE, report(18L, 1L));
            assertEquals(ErrorCodes.NOT_FOUND, foreign.error().code());
            assertEquals(NOT_FOUND_TEXT, foreign.error().message());

            // Báo cáo đúng người gửi tin #1 vẫn bị chặn vì buithih không ở cuộc trò chuyện đó
            var realSender = request(reporter, Commands.SPAM_REPORT_CREATE, report(3L, 1L));
            assertEquals(ErrorCodes.NOT_FOUND, realSender.error().code());
            assertEquals(NOT_FOUND_TEXT, realSender.error().message());

            // Tin không tồn tại trả đúng cùng mã và cùng thông báo
            var missing = request(reporter, Commands.SPAM_REPORT_CREATE, report(18L, 999_999L));
            assertEquals(ErrorCodes.NOT_FOUND, missing.error().code());
            assertEquals(NOT_FOUND_TEXT, missing.error().message());
        }
        assertEquals(0, reportsBy(9L));
    }

    @Test
    void memberWhoLeftTheGroupCannotAttachItsMessages() throws Exception {
        try (var connection = jdbc(); var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE conversation_members SET left_at = now() WHERE conversation_id = 3 AND user_id = 5");
        }
        long before = reportsBy(5L);
        try (var reporter = client()) {
            assertTrue(login(reporter, "phamthid", "Pass@123").successful());
            var left = request(reporter, Commands.SPAM_REPORT_CREATE, report(4L, 7L));
            assertEquals(ErrorCodes.NOT_FOUND, left.error().code());
            assertEquals(NOT_FOUND_TEXT, left.error().message());
        }
        assertEquals(before, reportsBy(5L));
    }

    @Test
    void messageSentBySomeoneElseIsRejected() throws Exception {
        long before = reportsBy(2L);
        try (var reporter = client()) {
            assertTrue(login(reporter, "nguyenvana", "Pass@123").successful());
            // nguyenvana xem được tin #1 nhưng người gửi là tranthib, không phải lequangc
            var wrongSender = request(reporter, Commands.SPAM_REPORT_CREATE, report(4L, 1L));
            assertEquals(ErrorCodes.INVALID_REQUEST, wrongSender.error().code());
            assertEquals(WRONG_SENDER_TEXT, wrongSender.error().message());
        }
        assertEquals(before, reportsBy(2L));
    }

    @Test
    void validMessageIsAcceptedAndDetailReturnsItsSender() throws Exception {
        try (var reporter = client(); var admin = client()) {
            assertTrue(login(reporter, "nguyenvana", "Pass@123").successful());
            assertTrue(login(admin, "admin", "Admin@123").successful());

            var created = request(reporter, Commands.SPAM_REPORT_CREATE, report(4L, 11L));
            assertTrue(created.successful(), () -> String.valueOf(created.error()));
            JsonObject saved = created.payload().getAsJsonObject("report");
            assertEquals(11L, saved.get("messageId").getAsLong());
            assertEquals(4L, saved.get("reportedUserId").getAsLong());

            JsonObject evidence = evidence(admin, saved.get("id").getAsLong());
            assertEquals(11L, evidence.get("id").getAsLong());
            assertEquals(4L, evidence.get("senderId").getAsLong());
            assertEquals("lequangc", evidence.get("senderUsername").getAsString());
            assertEquals("Lê Quang Cường", evidence.get("senderFullName").getAsString());
        }
    }

    @Test
    void detailOfLegacyReportShowsTheRealSenderNotTheReportedUser() throws Exception {
        long legacyId;
        try (var connection = jdbc(); var insert = connection.prepareStatement(
                "INSERT INTO spam_reports (reporter_id, reported_user_id, message_id, reason, status) "
                        + "VALUES (9, 18, 1, 'Dữ liệu cũ đính kèm sai tin nhắn', 'PENDING') RETURNING id")) {
            try (var result = insert.executeQuery()) {
                result.next();
                legacyId = result.getLong(1);
            }
        }
        try (var admin = client()) {
            assertTrue(login(admin, "admin", "Admin@123").successful());
            JsonObject detailReq = new JsonObject();
            detailReq.addProperty("reportId", legacyId);
            var detail = request(admin, Commands.ADMIN_SPAM_DETAIL, detailReq);
            assertTrue(detail.successful());
            JsonObject body = detail.payload().getAsJsonObject("detail");
            assertEquals("khac_demo", body.getAsJsonObject("reportedUser").get("username").getAsString());
            JsonObject evidence = body.getAsJsonObject("evidenceMessage");
            assertEquals(3L, evidence.get("senderId").getAsLong());
            assertEquals("tranthib", evidence.get("senderUsername").getAsString());
        }
    }

    private static JsonObject report(long reportedUserId, long messageId) {
        JsonObject payload = new JsonObject();
        payload.addProperty("reportedUserId", reportedUserId);
        payload.addProperty("messageId", messageId);
        payload.addProperty("reason", "Gửi tin nhắn quảng cáo lừa đảo");
        return payload;
    }

    private static JsonObject evidence(ServerConnection admin, long reportId) throws Exception {
        JsonObject detailReq = new JsonObject();
        detailReq.addProperty("reportId", reportId);
        var detail = request(admin, Commands.ADMIN_SPAM_DETAIL, detailReq);
        assertTrue(detail.successful());
        return detail.payload().getAsJsonObject("detail").getAsJsonObject("evidenceMessage");
    }

    private static long reportsBy(long reporterId) throws Exception {
        try (var connection = jdbc(); var statement = connection.prepareStatement(
                "SELECT count(*) FROM spam_reports WHERE reporter_id = ?")) {
            statement.setLong(1, reporterId);
            try (var result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}
