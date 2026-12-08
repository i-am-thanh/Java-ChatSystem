package vn.chat.user.bus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.SpamReport;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử USR-05.01 (báo cáo spam phía người dùng) và USR-03.12 (gợi ý LLM giả lập V1).
 * Phân công: [TV3]
 */
@DisplayName("USR-05.01 / USR-03.12 - SpamReportBUS, LlmAssistBUS")
class SpamReportBusTest {

    private SpamReportBUS spamReportBUS;

    @BeforeEach
    void setUp() {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        spamReportBUS = new SpamReportBUS();
    }

    private long id(String username) {
        return MockDatabase.getInstance().getUsers().stream()
                .filter(u -> u.getUsername().equals(username)).findFirst().orElseThrow().getId();
    }

    @Test
    @DisplayName("Gửi báo cáo hợp lệ: trạng thái chờ xử lý, có thời gian, không tự khóa người bị báo cáo")
    void createsPendingReport() {
        SpamReport r = spamReportBUS.report(id("nguyenvana"), id("lequangc"), null, "  Gửi link lạ  ");
        assertEquals(SpamReportStatus.PENDING, r.getStatus());
        assertNotNull(r.getReportedAt());
        assertEquals("Gửi link lạ", r.getReason());
        assertEquals(vn.chat.common.enums.AccountStatus.ACTIVE, MockDatabase.getInstance().getUsers().stream()
                .filter(u -> u.getUsername().equals("lequangc")).findFirst().orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Không báo trùng khi báo cáo trước còn chờ xử lý (SR010 nguyenvana -> tranthib)")
    void rejectsDuplicatePending() {
        assertTrue(spamReportBUS.hasPendingReport(id("nguyenvana"), id("tranthib")));
        assertThrows(IllegalStateException.class,
                () -> spamReportBUS.report(id("nguyenvana"), id("tranthib"), null, "Lần nữa"));
    }

    @Test
    @DisplayName("Bắt buộc lý do và không tự báo cáo chính mình")
    void validatesInput() {
        assertThrows(IllegalArgumentException.class,
                () -> spamReportBUS.report(id("nguyenvana"), id("lequangc"), null, "   "));
        assertThrows(IllegalArgumentException.class,
                () -> spamReportBUS.report(id("nguyenvana"), id("nguyenvana"), null, "Spam"));
    }

    @Test
    @DisplayName("LLM giả lập: viết lại theo văn phong, từ chối bản nháp trống hoặc quá 1500 ký tự")
    void llmRewrite() {
        LlmAssistBUS llm = new LlmAssistBUS();
        LlmAssistBUS.RewriteResult res = llm.rewriteDetailed("Mai họp nhé", LlmAssistBUS.Tone.POLITE);
        assertTrue(res.suggestion().contains("Mai họp nhé"));
        assertEquals("MOCK", res.mode());
        assertThrows(IllegalArgumentException.class, () -> llm.rewrite(" ", LlmAssistBUS.Tone.CONCISE));
        assertThrows(IllegalArgumentException.class, () -> llm.rewrite("a".repeat(1501), LlmAssistBUS.Tone.POLITE));
    }
}
