package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import vn.chat.common.enums.Gender;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.user.bus.AccountBUS.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class RegistrationTest {
    private final AccountBUS bus = new AccountBUS();
    private final MockDatabase db = MockDatabase.getInstance();
    @BeforeEach void reset() { db.clear(); MockDataSeeder.seedIfEmpty(); }
    @AfterEach void restore() { db.clear(); MockDataSeeder.seedIfEmpty(); }
    private RegistrationInput input(String username, String email, String date, String password, String confirm, boolean agree) {
        return new RegistrationInput(username, "Nguyễn An", email, "TP. Hồ Chí Minh", date, Gender.MALE, password, confirm, agree);
    }
    private RegistrationInput valid(String username, String email) {
        return input(username, email, "12/03/2005", "Pass@123", "Pass@123", true);
    }
    @Test void createsCompleteProfileAndCanLogIn() {
        int before = db.getUsers().size();
        var result = bus.register(valid("  u02_new  ", "  u02_new@example.com  "));
        assertEquals(RegistrationStatus.SUCCESS, result.status()); assertEquals(before + 1, db.getUsers().size());
        assertEquals(LocalDate.of(2005, 3, 12), result.user().getDateOfBirth());
        assertEquals(Gender.MALE, result.user().getGender()); assertEquals("TP. Hồ Chí Minh", result.user().getAddress());
        assertEquals(result.user().getId(), bus.login("U02_NEW", "Pass@123").orElseThrow().getId());
    }
    @Test void optionalProfileFieldsCanBeOmitted() {
        var result = bus.register(new RegistrationInput("optional_user", "An", "optional@example.com", "", "", null, "Pass@123", "Pass@123", true));
        assertEquals(RegistrationStatus.SUCCESS, result.status()); assertNull(result.user().getAddress());
        assertNull(result.user().getDateOfBirth()); assertNull(result.user().getGender());
    }
    @Test void duplicatesIgnoreCaseAndDoNotInsert() {
        var original = bus.register(valid("unique_user", "unique@example.com"));
        assertEquals(RegistrationStatus.SUCCESS, original.status()); int count = db.getUsers().size();
        assertEquals(RegistrationStatus.DUPLICATE_USERNAME, bus.register(valid("UNIQUE_USER", "other@example.com")).status());
        assertEquals(RegistrationStatus.DUPLICATE_EMAIL, bus.register(valid("another_user", "UNIQUE@EXAMPLE.COM")).status());
        assertEquals(count, db.getUsers().size());
    }
    @Test void requiredFieldsAndExplicitConsentPreventInsertion() {
        int count = db.getUsers().size();
        var result = bus.register(new RegistrationInput(" ", "", "", "", "", null, "", "", false));
        assertEquals(6, result.errors().size()); assertTrue(result.errors().containsKey(RegistrationField.CONSENT));
        assertEquals(count, db.getUsers().size());
        assertEquals(RegistrationStatus.INVALID_INPUT, bus.register(input("valid", "valid@example.com", "", "Pass@123", "Pass@123", false)).status());
    }
    @Test void invalidEmailCalendarDateAndFutureDateAreRejected() {
        int before = db.getUsers().size();
        var result = bus.register(input("date_user", "an.nguyen@", "31/02/2005", "Pass@123", "Pass@123", true));
        assertTrue(result.errors().containsKey(RegistrationField.EMAIL)); assertTrue(result.errors().containsKey(RegistrationField.BIRTH_DATE));
        for (String date : List.of("29/02/2025", "1/2/2000", "2005-03-12", LocalDate.now().plusDays(1).format(DateTimeFormatter.ofPattern("dd/MM/uuuu")))) {
            assertTrue(bus.register(input("date_user", "date@example.com", date, "Pass@123", "Pass@123", true)).errors().containsKey(RegistrationField.BIRTH_DATE), date);
        }
        assertEquals(before, db.getUsers().size());
        assertEquals(RegistrationStatus.SUCCESS, bus.register(input("leap_user", "leap@example.com", "29/02/2024", "Pass@123", "Pass@123", true)).status());
    }
    @Test void allPasswordRequirementsAreEnforcedWithoutTrimmingPassword() {
        for (String password : List.of("Aa1@", "lowercase1@", "UPPERCASE1@", "NoDigits@", "NoSymbol123", "Abcdef1 ")) {
            assertTrue(bus.register(input("weak", "weak@example.com", "", password, password, true)).errors().containsKey(RegistrationField.PASSWORD), password);
        }
        var result = bus.register(input("space_pass", "space@example.com", "", " Pass@123 ", " Pass@123 ", true));
        assertEquals(RegistrationStatus.SUCCESS, result.status()); assertTrue(bus.login("space_pass", "Pass@123").isEmpty());
        assertTrue(bus.login("space_pass", " Pass@123 ").isPresent());
    }
    @Test void confirmationMustMatch() {
        var result = bus.register(input("mismatch", "mismatch@example.com", "", "Pass@123", "Pass@124", true));
        assertEquals(RegistrationStatus.INVALID_INPUT, result.status()); assertTrue(result.errors().containsKey(RegistrationField.CONFIRM_PASSWORD));
    }
    @Test void rejectsDataBeyondSqlFieldLengths() {
        var result = bus.register(new RegistrationInput("u".repeat(51), "n".repeat(101), "e".repeat(90) + "@example.com", "a".repeat(256), "", null, "Pass@123", "Pass@123", true));
        assertTrue(result.errors().keySet().containsAll(List.of(RegistrationField.USERNAME, RegistrationField.FULL_NAME, RegistrationField.EMAIL, RegistrationField.ADDRESS)));
    }
    @Test void concurrentDuplicateSubmissionsCreateOnlyOneUser() throws Exception {
        int count = db.getUsers().size(); ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Callable<RegistrationResult> call = () -> { start.await(); return bus.register(valid("concurrent", "concurrent@example.com")); };
            Future<RegistrationResult> first = pool.submit(call), second = pool.submit(call); start.countDown();
            var results = List.of(first.get(3, TimeUnit.SECONDS).status(), second.get(3, TimeUnit.SECONDS).status());
            assertEquals(1, results.stream().filter(s -> s == RegistrationStatus.SUCCESS).count());
            assertEquals(1, results.stream().filter(s -> s == RegistrationStatus.DUPLICATE_USERNAME).count());
            assertEquals(count + 1, db.getUsers().size());
        } finally { pool.shutdownNow(); }
    }
}
