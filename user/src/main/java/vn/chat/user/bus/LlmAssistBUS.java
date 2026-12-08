package vn.chat.user.bus;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.chat.common.protocol.Commands;
import vn.chat.user.net.ClientRuntime;

/**
 * LlmAssistBUS - Hỗ trợ chỉnh sửa / gợi ý tin nhắn bằng LLM (USR-03.12).
 * Phân công: [TV3] Phụ trách chính. LlmAssistDialog (U12) gọi lớp này.
 *
 * Khi kết nối server V2 ({@link ClientRuntime#enabled()}): gửi lệnh {@code LLM_REWRITE}
 * theo phiên hiện tại để server gọi API LLM thật (key đọc từ config.properties ngoài JAR).
 * Khi chạy chế độ mock / unit test V1: trả kết quả giả lập cục bộ.
 */
public class LlmAssistBUS {

    public static final int MAX_DRAFT_LENGTH = 1500;

    public enum Tone {
        POLITE("Lịch sự"),
        FRIENDLY("Thân thiện"),
        CONCISE("Ngắn gọn");

        private final String displayName;

        Tone(String displayName) {
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    /** Kết quả gợi ý kèm chế độ thực thi (LIVE_API, FALLBACK_NO_API_KEY hoặc MOCK). */
    public record RewriteResult(String suggestion, Tone tone, String mode, String provider, boolean truncated) {
        public boolean isLiveApi() {
            return "LIVE_API".equals(mode);
        }

        public boolean isFallback() {
            return "FALLBACK_NO_API_KEY".equals(mode);
        }
    }

    private final Object session = ClientRuntime.sessionToken();

    public boolean isRemote() {
        return session != null;
    }

    /**
     * Viết lại bản nháp theo văn phong đã chọn và trả về đầy đủ metadata từ server.
     *
     * @throws IllegalArgumentException khi bản nháp trống hoặc vượt quá giới hạn ký tự
     */
    public RewriteResult rewriteDetailed(String draft, Tone tone) {
        if (draft == null || draft.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập nội dung trước khi tạo gợi ý.");
        }
        String text = draft.trim();
        if (text.length() > MAX_DRAFT_LENGTH) {
            throw new IllegalArgumentException("Nội dung tối đa " + MAX_DRAFT_LENGTH + " ký tự.");
        }
        Tone selected = tone == null ? Tone.POLITE : tone;
        if (session != null) {
            JsonObject payload = ClientRuntime.data("draft", text, "tone", selected.name());
            try {
                JsonObject res = ClientRuntime.callForSession(session, Commands.LLM_REWRITE, payload);
                String suggestion = stringOr(res, "suggestion", "").trim();
                if (suggestion.isEmpty()) {
                    throw new IllegalStateException("Dịch vụ AI không trả về nội dung gợi ý.");
                }
                String mode = stringOr(res, "mode", "LIVE_API");
                String provider = stringOr(res, "provider", "gemini");
                boolean truncated = res.has("truncated") && !res.get("truncated").isJsonNull()
                        && res.get("truncated").getAsBoolean();
                return new RewriteResult(suggestion, selected, mode, provider, truncated);
            } catch (ClientRuntime.RemoteFailure e) {
                if ("INVALID_REQUEST".equals(e.code())) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
                throw e;
            }
        }
        return new RewriteResult(mockRewrite(text, selected), selected, "MOCK", "mock", false);
    }

    /**
     * Viết lại bản nháp theo văn phong đã chọn.
     *
     * @throws IllegalArgumentException khi bản nháp trống
     */
    public String rewrite(String draft, Tone tone) {
        return rewriteDetailed(draft, tone).suggestion();
    }

    private static String mockRewrite(String text, Tone tone) {
        switch (tone) {
            case POLITE:
                return "Dạ, " + text + " Cảm ơn bạn nhiều ạ.";
            case FRIENDLY:
                return text + " 😊";
            case CONCISE:
            default:
                return text.length() > 80 ? text.substring(0, 80) + "…" : text;
        }
    }

    private static String stringOr(JsonObject json, String key, String fallback) {
        JsonElement el = json == null ? null : json.get(key);
        return el == null || el.isJsonNull() ? fallback : el.getAsString();
    }
}
