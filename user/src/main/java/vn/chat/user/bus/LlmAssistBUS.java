package vn.chat.user.bus;

/**
 * LlmAssistBUS - Hỗ trợ chỉnh sửa / gợi ý tin nhắn bằng LLM (USR-03.12).
 * Phân công: [TV3] Phụ trách chính. LlmAssistDialog (U12, giao diện của TV2) gọi lớp này.
 *
 * V1: trả kết quả giả lập để giao diện chạy được.
 * V2: [TV3] gọi API LLM thật; khóa API đọc từ file cấu hình ngoài JAR, không ghi cứng trong code.
 */
public class LlmAssistBUS {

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

    /**
     * Viết lại bản nháp theo văn phong đã chọn.
     *
     * @throws IllegalArgumentException khi bản nháp trống
     */
    public String rewrite(String draft, Tone tone) {
        if (draft == null || draft.isBlank()) {
            throw new IllegalArgumentException("Bản nháp trống.");
        }
        String text = draft.trim();
        // TODO: [TV3] V2 thay phần giả lập dưới đây bằng lời gọi API LLM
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
}
