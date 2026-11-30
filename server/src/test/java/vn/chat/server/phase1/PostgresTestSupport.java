package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import vn.chat.server.config.*;
import vn.chat.server.entity.AccountEntity;
import java.nio.file.*;
import java.sql.*;
import java.util.Properties;

/** Chỉ reset database thử nghiệm riêng. Không chạy TRUNCATE trên database ứng dụng. */
public abstract class PostgresTestSupport {
    protected static Path root;
    protected static String url;

    @BeforeAll static void initializePostgres() throws Exception {
        url = System.getenv("CHAT_TEST_DB_URL");
        if (url == null || !url.matches("jdbc:postgresql://[^/]+/chatme_phase1_test"))
            throw new IllegalStateException("Tests require the dedicated chatme_phase1_test database");
        root = Path.of("").toAbsolutePath();
        if (!Files.exists(root.resolve("script"))) root = root.getParent();
        Properties properties = new Properties();
        properties.setProperty("db.url", url);
        properties.setProperty("db.username", System.getenv().getOrDefault("CHAT_TEST_DB_USER", "postgres"));
        properties.setProperty("db.password", System.getenv().getOrDefault("CHAT_TEST_DB_PASSWORD", ""));
        Path configuration = root.resolve(".local/test-runtime.properties");
        Files.createDirectories(configuration.getParent());
        try (var writer = Files.newBufferedWriter(configuration)) { properties.store(writer, "Temporary test configuration"); }
        AppConfig config = AppConfig.load(configuration);
        if (!config.dbUrl().equals(url)) throw new IllegalStateException("CHAT_DB_URL overrides isolated test database");
        HibernateUtil.registerEntity(AccountEntity.class);
        HibernateUtil.init(config);
    }

    @BeforeEach void resetPostgres() throws Exception {
        try (Connection connection = jdbc(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE users RESTART IDENTITY CASCADE");
            statement.execute(Files.readString(root.resolve("script/90_seed.sql")));
            statement.execute("UPDATE users SET is_online=false");
        }
    }

    protected static Connection jdbc() throws SQLException {
        return DriverManager.getConnection(url,
                System.getenv().getOrDefault("CHAT_TEST_DB_USER", "postgres"),
                System.getenv().getOrDefault("CHAT_TEST_DB_PASSWORD", ""));
    }

    protected static long count(String table) throws SQLException {
        if (!java.util.Set.of("users", "login_history", "app_open_events", "friend_requests", "friendships", "blocks").contains(table))
            throw new IllegalArgumentException("Unknown test table");
        try (var connection = jdbc(); var statement = connection.createStatement(); var result = statement.executeQuery("SELECT count(*) FROM " + table)) {
            result.next(); return result.getLong(1);
        }
    }

    @AfterAll static void shutdownPostgres() { HibernateUtil.shutdown(); }
}
