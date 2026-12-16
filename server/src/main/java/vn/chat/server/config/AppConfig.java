package vn.chat.server.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Đọc cấu hình ngoài JAR (NFR-15) từ file config.properties đặt cạnh file JAR hoặc đường dẫn chỉ định.
 * Biến môi trường được ưu tiên ghi đè khi chạy script dev (ví dụ script/run-tls.ps1).
 * Phân công: [TV3].
 */
public final class AppConfig {

    public static final String DEFAULT_CONFIG_FILE = "config.properties";

    private final Properties props;
    private final Path sourcePath;

    private AppConfig(Properties props, Path sourcePath) {
        this.props = props;
        this.sourcePath = sourcePath;
    }

    /** Tải từ --config=<path>, biến môi trường CHAT_CONFIG, hoặc ./config.properties nếu tồn tại. */
    public static AppConfig load(String[] args) throws IOException {
        Path explicit = extractConfigArg(args);
        if (explicit != null) {
            return load(explicit);
        }
        String envPath = System.getenv("CHAT_CONFIG");
        if (envPath != null && !envPath.isBlank()) {
            return load(Path.of(envPath.trim()));
        }
        Path defaultPath = Path.of(DEFAULT_CONFIG_FILE);
        if (Files.isRegularFile(defaultPath)) {
            return load(defaultPath);
        }
        return new AppConfig(new Properties(), null);
    }

    public static AppConfig load() throws IOException {
        return load((String[]) null);
    }

    public static AppConfig load(Path path) throws IOException {
        Properties loaded = new Properties();
        try (InputStream in = Files.newInputStream(path);
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            loaded.load(reader);
        }
        return new AppConfig(loaded, path);
    }

    private static Path extractConfigArg(String[] args) {
        if (args == null) {
            return null;
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg == null) {
                continue;
            }
            if (arg.startsWith("--config=")) {
                String value = arg.substring("--config=".length()).trim();
                if (!value.isEmpty()) {
                    return Path.of(value);
                }
            } else if (arg.equals("--config") && i + 1 < args.length && !args[i + 1].isBlank()) {
                return Path.of(args[i + 1].trim());
            }
        }
        return null;
    }

    public Path sourcePath() {
        return sourcePath;
    }

    /** Explicit JVM override wins; otherwise use the external configuration. */
    public boolean e2eeEnabled() {
        String override=System.getProperty("chat.e2ee.enabled");
        String value=override==null?get("e2ee.server.enabled",null,"false"):override.trim();
        if(!value.equalsIgnoreCase("true")&&!value.equalsIgnoreCase("false"))
            throw new IllegalStateException("e2ee.server.enabled phải là true hoặc false.");
        return Boolean.parseBoolean(value);
    }

    // --- Server & TLS ---
    public String serverHost() {
        return get("server.host", "CHAT_SERVER_HOST", "127.0.0.1");
    }

    public int serverPort() {
        return getInt("server.port", "CHAT_SERVER_PORT", 8443);
    }

    public Path tlsKeystore() {
        return Path.of(get("tls.keystore", "CHAT_TLS_KEYSTORE", ".tls/server.p12"));
    }

    public Path tlsTruststore() {
        return Path.of(get("tls.truststore", "CHAT_TLS_TRUSTSTORE", ".tls/client-truststore.p12"));
    }

    public char[] tlsStorePassword() {
        String value = get("tls.storePassword", "CHAT_TLS_STORE_PASSWORD", "");
        if (value.isBlank() || "CHANGE_ME".equals(value) || value.length() < 6) {
            throw new IllegalStateException(
                    "Thieu mat khau TLS (dat tls.storePassword trong config.properties hoac CHAT_TLS_STORE_PASSWORD, toi thieu 6 ky tu).");
        }
        return value.toCharArray();
    }

    // --- PostgreSQL / Hibernate ---
    public String dbUrl() {
        return get("db.url", "CHAT_DB_URL", "jdbc:postgresql://localhost:5432/chat_system_db");
    }

    public String dbUsername() {
        return get("db.username", "CHAT_DB_USERNAME", "postgres");
    }

    public String dbPassword() {
        return get("db.password", "CHAT_DB_PASSWORD", "");
    }

    public int dbPoolSize() {
        return getInt("db.poolSize", "CHAT_DB_POOL_SIZE", 10);
    }

    public boolean dbShowSql() {
        return Boolean.parseBoolean(get("db.showSql", "CHAT_DB_SHOW_SQL", "false"));
    }

    // --- SMTP Mail (U03) ---
    public String mailSmtpHost() {
        return get("mail.smtp.host", "CHAT_MAIL_SMTP_HOST", "smtp.gmail.com");
    }

    public int mailSmtpPort() {
        return getInt("mail.smtp.port", "CHAT_MAIL_SMTP_PORT", 587);
    }

    public String mailSmtpUsername() {
        return get("mail.smtp.username", "CHAT_MAIL_SMTP_USERNAME", "");
    }

    public String mailSmtpPassword() {
        return get("mail.smtp.password", "CHAT_MAIL_SMTP_PASSWORD", "");
    }

    public String mailFrom() {
        return get("mail.from", "CHAT_MAIL_FROM", mailSmtpUsername());
    }

    // --- LLM API (U12) ---
    public String llmProvider() {
        return get("llm.provider", "CHAT_LLM_PROVIDER", "gemini");
    }

    public String llmApiUrl() {
        return get("llm.apiUrl", "CHAT_LLM_API_URL", "");
    }

    public String llmApiKey() {
        return get("llm.apiKey", "CHAT_LLM_API_KEY", "");
    }

    public String llmModel() {
        return get("llm.model", "CHAT_LLM_MODEL", "gemini-2.5-flash");
    }

    public String get(String propertyKey, String envKey, String defaultValue) {
        if (envKey != null) {
            String env = System.getenv(envKey);
            if (env != null && !env.isBlank()) {
                return env.trim();
            }
        }
        String fileVal = props.getProperty(propertyKey);
        if (fileVal != null && !fileVal.isBlank()) {
            return fileVal.trim();
        }
        return defaultValue;
    }

    private int getInt(String propertyKey, String envKey, int defaultValue) {
        String raw = get(propertyKey, envKey, String.valueOf(defaultValue));
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Cau hinh so khong hop le cho " + propertyKey + ": " + raw, e);
        }
    }

    @Override
    public String toString() {
        // Không in mật khẩu DB, TLS, SMTP hay API key.
        return "AppConfig[source=" + (sourcePath == null ? "env/defaults" : sourcePath)
                + ", server=" + serverHost() + ":" + serverPort()
                + ", dbUrl=" + dbUrl()
                + ", dbUser=" + dbUsername() + "]";
    }
}
