package vn.chat.admin.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.chat.common.model.LoginHistory;
import vn.chat.common.model.User;
import vn.chat.common.net.ClientHeartbeat;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.net.TlsContexts;

import javax.net.ssl.SSLContext;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * Kết nối TLS của ứng dụng Quản trị tới server V2 (Mốc 1).
 * Khi đã bật (đọc config.properties), các DAO/BUS của app Admin gọi lệnh ADMIN_* trên server thay vì MockDatabase.
 * Mọi lỗi nghiệp vụ hoặc mạng được ném dưới dạng {@link RemoteFailure} (kế thừa IllegalArgumentException)
 * để giao diện hiện thông báo như lỗi kiểm tra dữ liệu.
 * Phân công: [TV3]
 */
public final class AdminRuntime {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(12);
    private static final int PAGE_LIMIT = 15;
    private static final int MAX_PAGES = 200;
    private static volatile long generation;

    /** Gson đọc ngày giờ do server trả về (ISO, có hoặc không có múi giờ). */
    public static final Gson JSON = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, (JsonDeserializer<LocalDate>) (v, t, c) -> parseDate(v.getAsString()))
            .registerTypeAdapter(LocalDateTime.class, (JsonDeserializer<LocalDateTime>) (v, t, c) -> parseDateTime(v.getAsString()))
            .create();

    private record Settings(String host, int port, Callable<SSLContext> tls) { }

    private static volatile Settings settings;
    private static volatile ServerConnection connection;
    private static volatile ClientHeartbeat heartbeat;
    private static volatile User currentAdmin;
    private static volatile Runnable connectionLostHandler = () -> { };

    private AdminRuntime() {
    }

    /** Lỗi trả về từ server (code theo PROTOCOL_V2) hoặc lỗi mạng (code NETWORK). */
    public static final class RemoteFailure extends IllegalArgumentException {
        private final String code;

        public RemoteFailure(String code, String message) {
            super(message);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    // ===================== Bật / tắt =====================

    public static boolean enabled() {
        return settings != null;
    }

    /** Đọc server.host, server.port, tls.truststore, tls.storePassword từ file cấu hình (cho phép ghi đè bằng biến môi trường). */
    public static void enable(Path config) throws Exception {
        Properties p = new Properties();
        try (var reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
            p.load(reader);
        }
        String host = setting(p, "server.host", "CHAT_SERVER_HOST", "localhost");
        int port = Integer.parseInt(setting(p, "server.port", "CHAT_SERVER_PORT", "8443"));
        Path trust = Path.of(setting(p, "tls.truststore", "CHAT_TLS_TRUSTSTORE", ".tls/client-truststore.p12"));
        String password = setting(p, "tls.storePassword", "CHAT_TLS_STORE_PASSWORD", "");
        if (password.isEmpty()) {
            throw new IllegalArgumentException("Thiếu mật khẩu TLS (tls.storePassword) trong cấu hình.");
        }
        settings = new Settings(host, port, () -> {
            char[] secret = password.toCharArray();
            try {
                return TlsContexts.client(trust, secret);
            } finally {
                Arrays.fill(secret, '\0');
            }
        });
    }

    /** Dùng cho kiểm thử: cung cấp sẵn SSLContext tin cậy. */
    public static void enable(SSLContext tls, String host, int port) {
        settings = new Settings(host, port, () -> tls);
    }

    public static void disable() {
        disconnect();
        settings = null;
    }

    /** Gọi khi heartbeat phát hiện mất kết nối (chạy ngoài EDT). */
    public static void onConnectionLost(Runnable handler) {
        connectionLostHandler = handler == null ? () -> { } : handler;
    }

    private static String setting(Properties p, String key, String env, String fallback) {
        String value = System.getenv(env);
        return value == null || value.isBlank() ? p.getProperty(key, fallback).trim() : value.trim();
    }

    // ===================== Đăng nhập / đăng xuất =====================

    /**
     * Mở kết nối TLS mới và đăng nhập. Chỉ chấp nhận tài khoản có role ADMIN (NFR-12).
     *
     * @return thông tin quản trị viên đã đăng nhập
     */
    public static synchronized User login(String username, String password) {
        if (settings == null) {
            throw new IllegalStateException("Chưa bật kết nối server.");
        }
        disconnect();
        ServerConnection conn;
        try {
            conn = ServerConnection.connect(settings.tls().call(), settings.host(), settings.port()).get(16, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RemoteFailure("NETWORK", "Đã hủy kết nối tới server.");
        } catch (Exception e) {
            throw new RemoteFailure("NETWORK", "Không kết nối được server " + settings.host() + ":" + settings.port()
                    + ". Kiểm tra server đã chạy và config.properties.");
        }
        connection = conn;
        conn.addEventListener(event->{if(event.name().equals("ACCOUNT_LOCKED"))invalidate(conn);});
        JsonObject payload = new JsonObject();
        payload.addProperty("username", username == null ? "" : username.trim());
        payload.addProperty("password", password == null ? "" : password);
        payload.addProperty("deviceInfo", "ChatMe Admin desktop");
        JsonObject result;
        try {
            result = call("LOGIN", payload);
        } catch (RuntimeException e) {
            disconnect();
            throw e;
        }
        User user = JSON.fromJson(result.getAsJsonObject("user"), User.class);
        String role = result.has("session") ? result.getAsJsonObject("session").get("role").getAsString() : "";
        if (!"ADMIN".equals(role)) {
            logout();
            throw new RemoteFailure("FORBIDDEN", "Tài khoản này không có quyền quản trị.");
        }
        currentAdmin = user;
        heartbeat = new ClientHeartbeat(conn, () -> {
            invalidate(conn);
        });
        return user;
    }

    public static User currentAdmin() {
        return currentAdmin;
    }

    /** Gửi LOGOUT (nếu còn kết nối) rồi đóng kết nối. */
    public static synchronized void logout() {
        ServerConnection conn = connection;
        if (conn != null && conn.isOpen()) {
            try {
                conn.request("LOGOUT", new JsonObject(), Duration.ofSeconds(2)).get(3, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // Server sẽ tự dọn phiên khi socket đóng.
            }
        }
        disconnect();
    }

    private static synchronized void disconnect() {
        generation++;
        currentAdmin = null;
        if (heartbeat != null) {
            heartbeat.close();
            heartbeat = null;
        }
        if (connection != null) {
            connection.close();
            connection = null;
        }
    }

    /** Tách phiên ngay trên EDT; LOGOUT socket cũ hoàn tất ở nền, không đụng lần login sau. */
    public static synchronized void logoutAsync() {
        ServerConnection old=connection;
        generation++;currentAdmin=null;connection=null;
        if(heartbeat!=null){heartbeat.close();heartbeat=null;}
        if(old!=null)java.util.concurrent.CompletableFuture.runAsync(()->{
            try{if(old.isOpen())old.request("LOGOUT",new JsonObject(),Duration.ofSeconds(2)).get(3,TimeUnit.SECONDS);}
            catch(Exception ignored){}finally{old.close();}
        });
    }
    private static void invalidate(ServerConnection expected){
        final long ended;
        synchronized(AdminRuntime.class){if(connection!=expected)return;disconnect();ended=generation;}
        javax.swing.SwingUtilities.invokeLater(()->{if(generation==ended&&connection==null)connectionLostHandler.run();});
    }

    // ===================== Gọi lệnh =====================

    /** Gửi một request và chờ phản hồi; lỗi được đổi thành RemoteFailure kèm thông báo tiếng Việt của server. */
    public static JsonObject call(String command, JsonObject payload) {
        return call(connection,command,payload);
    }

    /** Pins multi-page A03 reads to the login that created the screen. */
    public static Object sessionToken(){return connection;}
    public static boolean isCurrentSession(Object token){return token!=null&&connection==token;}
    public static JsonObject callForSession(Object token,String command,JsonObject payload){
        if(javax.swing.SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Mạng A03 phải chạy ngoài EDT.");
        if(!isCurrentSession(token))throw new RemoteFailure("NETWORK","Phiên đăng nhập đã thay đổi.");
        return call((ServerConnection)token,command,payload);
    }
    private static JsonObject call(ServerConnection conn,String command,JsonObject payload){
        if (conn == null || !conn.isOpen()) {
            throw new RemoteFailure("NETWORK", "Mất kết nối tới server. Vui lòng đăng nhập lại.");
        }
        try {
            ServerConnection.Response response = conn.request(command, payload == null ? new JsonObject() : payload,
                    REQUEST_TIMEOUT).get(REQUEST_TIMEOUT.toSeconds() + 2, TimeUnit.SECONDS);
            if(connection!=conn)throw new RemoteFailure("NETWORK","Phiên đăng nhập đã thay đổi.");
            if (!response.successful()) {
                if(!"LOGIN".equals(command)&&java.util.Set.of("UNAUTHENTICATED","LOCKED_ACCOUNT").contains(response.error().code()))invalidate(conn);
                throw new RemoteFailure(response.error().code(), response.error().message());
            }
            return response.payload();
        } catch (RemoteFailure e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RemoteFailure("NETWORK", "Đã hủy thao tác.");
        } catch (Exception e) {
            throw new RemoteFailure("NETWORK", "Không nhận được phản hồi từ server. Vui lòng thử lại.");
        }
    }

    /** Đọc hết mọi trang của một lệnh danh sách (offset/limit/nextOffset), trả về các phần tử của mảng arrayName. */
    public static List<JsonObject> allPages(String command, JsonObject payload, String arrayName) {
        List<JsonObject> items = new ArrayList<>();
        JsonObject request = payload == null ? new JsonObject() : payload.deepCopy();
        int offset = 0;
        for (int page = 0; page < MAX_PAGES && offset >= 0; page++) {
            request.addProperty("offset", offset);
            request.addProperty("limit", PAGE_LIMIT);
            JsonObject result = call(command, request);
            for (JsonElement e : result.getAsJsonArray(arrayName)) {
                items.add(e.getAsJsonObject());
            }
            int next = result.has("nextOffset") ? result.get("nextOffset").getAsInt() : -1;
            if (next != -1 && next <= offset) {
                throw new RemoteFailure("INTERNAL_ERROR", "Phân trang không hợp lệ từ server.");
            }
            offset = next;
        }
        return items;
    }

    public static JsonObject data(Object... keyValues) {
        JsonObject data = new JsonObject();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object v = keyValues[i + 1];
            String k = String.valueOf(keyValues[i]);
            if (v == null) {
                continue;
            }
            if (v instanceof Number n) {
                data.addProperty(k, n);
            } else if (v instanceof Boolean b) {
                data.addProperty(k, b);
            } else {
                data.addProperty(k, v.toString());
            }
        }
        return data;
    }

    // ===================== Chuyển JSON sang model =====================

    public static User toUser(JsonObject json) {
        return json == null ? null : JSON.fromJson(json, User.class);
    }

    public static LoginHistory toLoginHistory(JsonObject json) {
        LoginHistory h = new LoginHistory();
        h.setId(longOrNull(json, "id"));
        h.setUserId(longOrNull(json, "userId"));
        h.setUsername(text(json, "username"));
        h.setFullName(text(json, "fullName"));
        h.setIpAddress(text(json, "ipAddress"));
        h.setDeviceInfo(text(json, "deviceInfo"));
        h.setLoginTime(parseDateTime(text(json, "loginTime")));
        return h;
    }

    public static String text(JsonObject json, String key) {
        JsonElement e = json == null ? null : json.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    public static Long longOrNull(JsonObject json, String key) {
        JsonElement e = json == null ? null : json.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsLong();
    }

    public static int intOr(JsonObject json, String key, int fallback) {
        JsonElement e = json == null ? null : json.get(key);
        return e == null || e.isJsonNull() ? fallback : e.getAsInt();
    }

    /** Đọc ngày giờ dạng "2026-11-16T10:05", "2026-11-16 10:05:00.0", "...Z" hoặc "...+07:00" (quy về giờ Việt Nam). */
    public static LocalDateTime parseDateTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim().replace(' ', 'T');
        try {
            if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}(:?\\d{2})?$")) {
                if (s.matches(".*[+-]\\d{2}$")) {
                    s = s + ":00";
                }
                return OffsetDateTime.parse(s).atZoneSameInstant(VN_ZONE).toLocalDateTime();
            }
            return LocalDateTime.parse(s);
        } catch (RuntimeException e) {
            if (s.length() == 10) {
                return LocalDate.parse(s).atStartOfDay();
            }
            throw new RemoteFailure("INTERNAL_ERROR", "Server trả thời gian không hợp lệ: " + raw);
        }
    }

    public static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        return s.length() > 10 ? parseDateTime(s).toLocalDate() : LocalDate.parse(s);
    }
}
