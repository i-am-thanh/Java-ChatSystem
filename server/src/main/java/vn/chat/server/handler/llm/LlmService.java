package vn.chat.server.handler.llm;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import vn.chat.server.config.AppConfig;
import vn.chat.server.handler.admin.AdminJson;
import vn.chat.server.handler.auth.AccountRules;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.net.RequestContext;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

/**
 * Handler phía Server cho Trợ lý AI viết lại / gợi ý tin nhắn (U12 - USR-03.12).
 * Đọc khóa API từ file config.properties ngoài JAR (AppConfig, NFR-15); không hardcode trong mã nguồn.
 * Hỗ trợ gọi thật Gemini API hoặc OpenAI-compatible API qua HTTP có timeout;
 * khi chưa cấu hình API key, trả về chế độ FALLBACK có gắn cờ rõ ràng để demo cục bộ không lỗi.
 * Phân công: [TV3].
 */
public final class LlmService {

    private static final Gson GSON = new Gson();
    private final LoginService login;
    private final AppConfig config;

    public LlmService(LoginService login, AppConfig config) {
        this.login = Objects.requireNonNull(login, "login");
        this.config = config;
    }

    public JsonObject rewrite(RequestContext ctx, JsonObject payload) {
        login.current(ctx); // Bắt buộc đã đăng nhập và còn ACTIVE
        String draft = AccountRules.required(payload, "draft", 1500);
        String toneRaw = AdminJson.optionalString(payload, "tone");
        String tone = normalizeTone(toneRaw);

        String apiKey = config == null ? "" : config.llmApiKey();
        String provider = config == null ? "gemini" : config.llmProvider().toLowerCase(Locale.ROOT);
        String model = config == null ? "gemini-2.5-flash" : config.llmModel();

        String suggestion;
        String mode;
        if (apiKey == null || apiKey.isBlank() || "CHANGE_ME".equals(apiKey)) {
            suggestion = fallbackRewrite(draft, tone);
            mode = "FALLBACK_NO_API_KEY";
        } else {
            suggestion = callExternalLlm(provider, model, apiKey, config.llmApiUrl(), draft, tone);
            mode = "LIVE_API";
        }

        JsonObject result = new JsonObject();
        result.addProperty("suggestion", suggestion);
        result.addProperty("tone", tone);
        result.addProperty("mode", mode);
        result.addProperty("provider", provider);
        // Gson escape ký tự HTML có thể làm gói lớn hơn số ký tự của suggestion.
        while (GSON.toJson(result).length() > vn.chat.common.net.JsonLineChannel.MAX_LINE_CHARS - 512) {
            suggestion = suggestion.substring(0, suggestion.length() * 3 / 4);
            result.addProperty("suggestion", suggestion);
            result.addProperty("truncated", true);
        }
        return result;
    }

    private String callExternalLlm(String provider, String model, String apiKey, String customUrl,
                                   String draft, String tone) {
        String prompt = buildPrompt(draft, tone);
        try {
            if ("openai".equals(provider)) {
                return callOpenAiCompatible(apiKey, customUrl, model, prompt);
            }
            return callGemini(apiKey, customUrl, model, prompt);
        } catch (IOException e) {
            throw new BusinessError("INTERNAL_ERROR", "Không thể kết nối tới dịch vụ AI.");
        }
    }

    private String callGemini(String apiKey, String customUrl, String model, String prompt)
            throws IOException {
        String endpoint = (customUrl != null && !customUrl.isBlank())
                ? customUrl
                : "https://generativelanguage.googleapis.com/v1beta/models/"
                        + URLEncoder.encode(model, StandardCharsets.UTF_8)
                        + ":generateContent";

        JsonObject part = new JsonObject();
        part.addProperty("text", prompt);
        JsonArray parts = new JsonArray();
        parts.add(part);
        JsonObject content = new JsonObject();
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);
        JsonObject body = new JsonObject();
        body.add("contents", contents);

        JsonObject json = post(endpoint, body, "x-goog-api-key", apiKey);
        JsonArray candidates = json.getAsJsonArray("candidates");
        if (candidates == null || candidates.isEmpty()) {
            throw new BusinessError("INTERNAL_ERROR", "Dịch vụ Gemini không trả về gợi ý.");
        }
        String text = candidates.get(0).getAsJsonObject()
                .getAsJsonObject("content")
                .getAsJsonArray("parts").get(0).getAsJsonObject()
                .get("text").getAsString().trim();
        return trimToFrameLimit(text);
    }

    private String callOpenAiCompatible(String apiKey, String customUrl, String model, String prompt)
            throws IOException {
        String endpoint = (customUrl != null && !customUrl.isBlank())
                ? customUrl
                : "https://api.openai.com/v1/chat/completions";

        JsonObject msg = new JsonObject();
        msg.addProperty("role", "user");
        msg.addProperty("content", prompt);
        JsonArray messages = new JsonArray();
        messages.add(msg);
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);

        JsonObject json = post(endpoint, body, "Authorization", "Bearer " + apiKey);
        String text = json.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString().trim();
        return trimToFrameLimit(text);
    }

    /** Chỉ mở HTTP khi có yêu cầu dùng API; không tạo selector/thread khi server khởi động. */
    private static JsonObject post(String endpoint, JsonObject body, String authHeader, String authValue) throws IOException {
        var connection = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty(authHeader, authValue);
            connection.setDoOutput(true);
            byte[] request = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(request.length);
            try (var output = connection.getOutputStream()) { output.write(request); }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300)
                throw new BusinessError("INTERNAL_ERROR", "Dịch vụ AI trả mã lỗi HTTP " + status);
            try (var input = connection.getInputStream()) {
                byte[] response = input.readNBytes(65_537);
                if (response.length > 65_536) throw new BusinessError("INTERNAL_ERROR", "Phản hồi AI quá lớn.");
                return GSON.fromJson(new String(response, StandardCharsets.UTF_8), JsonObject.class);
            }
        } finally { connection.disconnect(); }
    }

    private static String normalizeTone(String raw) {
        if (raw == null || raw.isBlank()) {
            return "POLITE";
        }
        String t = raw.trim().toUpperCase(Locale.ROOT);
        if (!t.equals("POLITE") && !t.equals("FRIENDLY") && !t.equals("CONCISE")) {
            throw new BusinessError("INVALID_REQUEST", "Văn phong phải là POLITE, FRIENDLY hoặc CONCISE.");
        }
        return t;
    }

    private static String buildPrompt(String draft, String tone) {
        String style = switch (tone) {
            case "FRIENDLY" -> "thân thiện, gần gũi, tự nhiên";
            case "CONCISE" -> "ngắn gọn, súc tích, đi thẳng vào ý chính";
            default -> "lịch sự, tôn trọng, chuẩn mực";
        };
        return "Hãy viết lại tin nhắn tiếng Việt sau theo văn phong " + style
                + ". Chỉ trả về duy nhất nội dung tin nhắn đã chỉnh sửa, không giải thích thêm:\n" + draft;
    }

    private static String fallbackRewrite(String draft, String tone) {
        return switch (tone) {
            case "FRIENDLY" -> draft + " nhé! Có gì nhắn lại cho mình biết nha.";
            case "CONCISE" -> draft.length() > 100 ? draft.substring(0, 97).trim() + "..." : draft;
            default -> "Dạ, " + draft + " Cảm ơn bạn rất nhiều ạ.";
        };
    }

    private static String trimToFrameLimit(String text) {
        return text.length() > 2000 ? text.substring(0, 2000) : text;
    }
}
