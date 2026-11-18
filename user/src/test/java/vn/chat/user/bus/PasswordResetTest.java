package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.user.dao.AccountDAO;
import vn.chat.user.dao.PasswordMailDAO;
import vn.chat.user.bus.PasswordResetBUS.*;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class PasswordResetTest {
    private final AccountDAO accounts = new AccountDAO();
    private final PasswordMailDAO mail = new PasswordMailDAO();
    private final PasswordResetBUS bus = new PasswordResetBUS(accounts, mail);
    private final AccountBUS login = new AccountBUS();
    private static final String EMAIL = "nguyenvana@gmail.com";

    @BeforeEach void reset() {
        MockDatabase.getInstance().clear(); MockDataSeeder.seedIfEmpty(); PasswordMailDAO.clearMockDeliveries();
    }
    @AfterEach void restore() { reset(); }

    @Test void invalidAndUnknownEmailsDoNotSendOrChangePasswords() {
        for (String email : new String[]{null, "", " ", "an.nguyen@", "a..b@gmail.com", "a b@gmail.com"}) {
            assertEquals(CheckStatus.INVALID_EMAIL, bus.checkEmail(email).status());
            assertEquals(ResetStatus.INVALID_EMAIL, bus.sendReset(email).status());
        }
        assertEquals(CheckStatus.EMAIL_NOT_FOUND, bus.checkEmail("missing@example.com").status());
        assertEquals(ResetStatus.EMAIL_NOT_FOUND, bus.sendReset("missing@example.com").status());
        assertTrue(login.login("nguyenvana", "Pass@123").isPresent()); assertTrue(mail.findLastDelivery(EMAIL).isEmpty());
    }
    @Test void checkingEmailPreservesPasswordAndReturnsStoredAddress() {
        var result = bus.checkEmail("  NGUYENVANA@GMAIL.COM  ");
        assertEquals(CheckStatus.READY, result.status()); assertEquals(EMAIL, result.email());
        assertTrue(login.login("nguyenvana", "Pass@123").isPresent()); assertTrue(mail.findLastDelivery(EMAIL).isEmpty());
    }
    @Test void successfulDeliveryCreatesRandomStrongPasswordAndInvalidatesOldPassword() {
        assertEquals(ResetStatus.SENT, bus.sendReset(" NGUYENVANA@GMAIL.COM ").status());
        var delivery = mail.findLastDelivery(EMAIL).orElseThrow();
        assertEquals(EMAIL, delivery.recipient()); assertEquals(12, delivery.password().length());
        assertTrue(AccountBUS.isStrongPassword(delivery.password())); assertNotEquals("Reset@123", delivery.password());
        assertTrue(login.login("nguyenvana", "Pass@123").isEmpty());
        assertTrue(login.login("nguyenvana", delivery.password()).isPresent());
    }
    @Test void eachNewDeliveryInvalidatesPreviousPassword() {
        assertEquals(ResetStatus.SENT, bus.sendReset(EMAIL).status()); String first = mail.findLastDelivery(EMAIL).orElseThrow().password();
        assertEquals(ResetStatus.SENT, bus.sendReset(EMAIL).status()); String second = mail.findLastDelivery(EMAIL).orElseThrow().password();
        assertNotEquals(first, second); assertTrue(login.login("nguyenvana", first).isEmpty());
        assertTrue(login.login("nguyenvana", second).isPresent());
    }
    @Test void failedDeliveryPreservesOriginalPassword() {
        PasswordResetBUS failed = new PasswordResetBUS(accounts, new PasswordMailDAO() {
            @Override public boolean send(String recipient, String password) { return false; }
        });
        assertEquals(ResetStatus.SEND_FAILED, failed.sendReset(EMAIL).status());
        assertTrue(login.login("nguyenvana", "Pass@123").isPresent()); assertTrue(mail.findLastDelivery(EMAIL).isEmpty());
    }
    @Test void mailExceptionPreservesLastWorkingPasswordAndDelivery() {
        bus.sendReset(EMAIL); String working = mail.findLastDelivery(EMAIL).orElseThrow().password();
        PasswordResetBUS failed = new PasswordResetBUS(accounts, new PasswordMailDAO() {
            @Override public boolean send(String recipient, String password) { throw new IllegalStateException("mock mail unavailable"); }
        });
        assertEquals(ResetStatus.SEND_FAILED, failed.sendReset(EMAIL).status());
        assertEquals(working, mail.findLastDelivery(EMAIL).orElseThrow().password());
        assertTrue(login.login("nguyenvana", working).isPresent());
    }
    @Test void resetDoesNotUnlockLockedAccount() {
        var locked = MockDatabase.getInstance().getUsers().stream().filter(u -> u.getUsername().equals("nguyenlocked")).findFirst().orElseThrow();
        assertEquals(ResetStatus.SENT, bus.sendReset(locked.getEmail()).status());
        assertEquals(AccountStatus.LOCKED, locked.getStatus());
        String password = mail.findLastDelivery(locked.getEmail()).orElseThrow().password();
        assertEquals(AccountBUS.LoginStatus.LOCKED_ACCOUNT, login.authenticate(locked.getUsername(), password).status());
    }
    @Test void legacyBusContractStillUsesRandomPasswordAndMailMock() {
        assertTrue(login.forgotPassword(EMAIL)); assertFalse(login.forgotPassword("missing@example.com"));
        assertTrue(login.login("nguyenvana", mail.findLastDelivery(EMAIL).orElseThrow().password()).isPresent());
        assertEquals(CheckStatus.EMAIL_NOT_FOUND, bus.checkEmail("nguyen.vana@gmail.com").status());
    }
    @Test void concurrentResetsKeepLastDeliveredPasswordAndStoredPasswordConsistent() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Callable<ResetStatus> action = () -> { start.await(); return bus.sendReset(EMAIL).status(); };
            Future<ResetStatus> first = pool.submit(action), second = pool.submit(action); start.countDown();
            assertEquals(List.of(ResetStatus.SENT, ResetStatus.SENT), List.of(first.get(3, TimeUnit.SECONDS), second.get(3, TimeUnit.SECONDS)));
            assertTrue(login.login("nguyenvana", mail.findLastDelivery(EMAIL).orElseThrow().password()).isPresent());
            assertTrue(login.login("nguyenvana", "Pass@123").isEmpty());
        } finally { pool.shutdownNow(); }
    }
}
