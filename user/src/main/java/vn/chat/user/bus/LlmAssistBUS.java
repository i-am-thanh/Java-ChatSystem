package vn.chat.user.bus;

/**
 * LlmAssistBUS - Hỗ trợ chỉnh sửa / gợi ý tin nhắn bằng LLM (USR-03.12).
 * Phân công: [TV3] Phụ trách chính. LlmAssistDialog (U12, giao diện của TV2) gọi lớp này.
 *
 * V2: gửi qua phiên TLS hiện tại; chỉ server giữ cấu hình/khóa API.
 * Preview V1 giữ kết quả mô phỏng và gắn mode rõ ràng.
 */
public class LlmAssistBUS {
    private final Object session=vn.chat.user.net.ClientRuntime.sessionToken();
    public record Suggestion(String text,String mode,boolean truncated) {}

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
        return suggest(draft,tone).text();
    }

    public Suggestion suggest(String draft,Tone tone){
        if (draft == null || draft.isBlank()) {
            throw new IllegalArgumentException("Bản nháp trống.");
        }
        if(draft.trim().length()>1500)throw new IllegalArgumentException("Bản nháp tối đa 1500 ký tự.");
        if(tone==null)throw new IllegalArgumentException("Vui lòng chọn văn phong.");
        if(session!=null){
            var result=vn.chat.user.net.ClientRuntime.callForSession(session,"LLM_REWRITE",
                    vn.chat.user.net.RemoteChatData.data("draft",draft.trim(),"tone",tone.name()));
            String suggestion=result.get("suggestion").getAsString();
            if(suggestion.isBlank())throw new IllegalStateException("Dịch vụ AI chưa trả về gợi ý. Vui lòng thử lại.");
            return new Suggestion(suggestion,result.get("mode").getAsString(),result.has("truncated")&&result.get("truncated").getAsBoolean());
        }
        String text = draft.trim();
        return new Suggestion(switch(tone){
            case POLITE->"Dạ, "+text+" Cảm ơn bạn nhiều ạ.";
            case FRIENDLY->text+" 😊";
            case CONCISE->text.length()>80?text.substring(0,80)+"…":text;
        },"PREVIEW",false);
    }
}
