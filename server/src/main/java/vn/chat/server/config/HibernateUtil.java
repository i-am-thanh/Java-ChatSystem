package vn.chat.server.config;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Quản lý Hibernate SessionFactory dùng chung cho tầng DAO phía server (NFR-02, NFR-04, NFR-18).
 * Cấu hình hoàn toàn từ AppConfig (file config.properties ngoài JAR, NFR-15).
 * Phân công: [TV3]; TV1 và TV2 đăng ký các @Entity của mình qua registerEntity(...) rồi dùng inTransaction(...).
 */
public final class HibernateUtil {

    private static final Object LOCK = new Object();
    private static final Set<Class<?>> REGISTERED_ENTITIES = new LinkedHashSet<>();
    private static volatile SessionFactory sessionFactory;
    private static StandardServiceRegistry registry;

    private HibernateUtil() {
    }

    /** Đăng ký các lớp @Entity JPA trước khi gọi init(config). */
    public static void registerEntity(Class<?> entityClass) {
        Objects.requireNonNull(entityClass, "entityClass");
        synchronized (LOCK) {
            REGISTERED_ENTITIES.add(entityClass);
        }
    }

    public static void init(AppConfig config) {
        init(config, List.of());
    }

    public static void init(AppConfig config, Collection<Class<?>> extraEntities) {
        Objects.requireNonNull(config, "config");
        synchronized (LOCK) {
            if (sessionFactory != null && !sessionFactory.isClosed()) {
                return;
            }
            Map<String, Object> settings = new HashMap<>();
            settings.put(AvailableSettings.JAKARTA_JDBC_DRIVER, "org.postgresql.Driver");
            settings.put(AvailableSettings.JAKARTA_JDBC_URL, config.dbUrl());
            settings.put(AvailableSettings.JAKARTA_JDBC_USER, config.dbUsername());
            settings.put(AvailableSettings.JAKARTA_JDBC_PASSWORD, config.dbPassword());
            settings.put(AvailableSettings.CONNECTION_PROVIDER, "org.hibernate.hikaricp.internal.HikariCPConnectionProvider");
            settings.put("hibernate.hikari.maximumPoolSize", String.valueOf(config.dbPoolSize()));
            settings.put("hibernate.hikari.minimumIdle", "1");
            settings.put("hibernate.hikari.connectionTimeout", "5000");
            settings.put("hibernate.hikari.poolName", "ChatMePostgres");
            settings.put(AvailableSettings.SHOW_SQL, String.valueOf(config.dbShowSql()));
            settings.put(AvailableSettings.FORMAT_SQL, String.valueOf(config.dbShowSql()));
            // Schema được quản lý tường minh qua script/00..04, không tự sửa cấu trúc bảng.
            settings.put(AvailableSettings.HBM2DDL_AUTO, "none");

            StandardServiceRegistry reg = new StandardServiceRegistryBuilder()
                    .applySettings(settings)
                    .build();
            try {
                MetadataSources sources = new MetadataSources(reg);
                for (Class<?> entity : REGISTERED_ENTITIES) {
                    sources.addAnnotatedClass(entity);
                }
                if (extraEntities != null) {
                    for (Class<?> entity : extraEntities) {
                        sources.addAnnotatedClass(entity);
                    }
                }
                registry = reg;
                sessionFactory = sources.buildMetadata().buildSessionFactory();
            } catch (RuntimeException e) {
                StandardServiceRegistryBuilder.destroy(reg);
                throw e;
            }
        }
    }

    public static boolean isInitialized() {
        SessionFactory sf = sessionFactory;
        return sf != null && !sf.isClosed();
    }

    public static SessionFactory sessionFactory() {
        SessionFactory sf = sessionFactory;
        if (sf == null || sf.isClosed()) {
            throw new IllegalStateException("HibernateUtil chua duoc khoi tao. Hay goi HibernateUtil.init(config) truoc.");
        }
        return sf;
    }

    /** Chạy nghiệp vụ đọc/ghi trong 1 Transaction Hibernate; tự rollback khi có lỗi (NFR-18). */
    public static <T> T inTransaction(Function<Session, T> work) {
        Objects.requireNonNull(work, "work");
        try (Session session = sessionFactory().openSession()) {
            Transaction tx = session.beginTransaction();
            try {
                T result = work.apply(session);
                tx.commit();
                return result;
            } catch (RuntimeException | Error e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw e;
            }
        }
    }

    public static void inTransactionVoid(Consumer<Session> work) {
        Objects.requireNonNull(work, "work");
        inTransaction(session -> {
            work.accept(session);
            return null;
        });
    }

    public static void shutdown() {
        synchronized (LOCK) {
            if (sessionFactory != null && !sessionFactory.isClosed()) {
                sessionFactory.close();
            }
            sessionFactory = null;
            if (registry != null) {
                StandardServiceRegistryBuilder.destroy(registry);
                registry = null;
            }
        }
    }
}
