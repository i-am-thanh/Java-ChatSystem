package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mindrot.jbcrypt.BCrypt;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.entity.AccountEntity;
import vn.chat.common.enums.UserRole;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+/chatme_phase1_test")
class PostgresFoundationTest extends PostgresTestSupport {
    @Test void schemaSeedAndHibernateMapping() throws Exception {
        assertEquals(26, count("users"));
        HibernateUtil.inTransaction(session -> {
            var admin = session.find(AccountEntity.class, 1L);
            assertEquals(UserRole.ADMIN, admin.role);
            assertTrue(BCrypt.checkpw("Admin@123", admin.passwordHash));
            assertNull(admin.snapshot().getPassword());
            assertNotNull(admin.snapshot().getCreatedAt());
            return null;
        });
    }

    @Test void uniqueIdentityIsCaseInsensitiveAndTransactionRollsBack() throws Exception {
        long before = count("users");
        assertThrows(RuntimeException.class, () -> HibernateUtil.inTransaction(session -> {
            AccountEntity account = new AccountEntity();
            account.username = "NGUYENVANA"; account.email = "unique@example.com";
            account.fullName = "Duplicate"; account.passwordHash = BCrypt.hashpw("Pass@123", BCrypt.gensalt(4));
            session.persist(account); session.flush(); return null;
        }));
        assertEquals(before, count("users"));
        assertThrows(RuntimeException.class, () -> HibernateUtil.inTransaction(session -> {
            session.find(AccountEntity.class, 2L).fullName = "Must rollback";
            session.flush(); throw new IllegalStateException("Simulated failure");
        }));
        HibernateUtil.inTransaction(session -> {
            assertEquals("Nguyễn Văn An", session.find(AccountEntity.class, 2L).fullName); return null;
        });
    }
}
