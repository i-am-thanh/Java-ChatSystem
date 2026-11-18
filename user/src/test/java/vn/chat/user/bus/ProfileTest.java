package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import vn.chat.common.enums.*;
import vn.chat.common.mock.*;
import vn.chat.common.model.User;
import vn.chat.user.bus.ProfileBUS.*;
import vn.chat.user.dao.AccountDAO;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProfileTest {
    private final MockDatabase db = MockDatabase.getInstance();
    private final AccountBUS accounts = new AccountBUS();
    private User user;
    private ProfileBUS bus;
    @BeforeEach void reset() {
        db.clear(); MockDataSeeder.seedIfEmpty(); user = accounts.login("nguyenvana", "Pass@123").orElseThrow(); bus = new ProfileBUS(user.getId());
    }
    @AfterEach void restore() { db.clear(); MockDataSeeder.seedIfEmpty(); }
    private ProfileInput valid() { return new ProfileInput("Nguyễn An", "updated@example.com", "Thủ Đức", "12/03/2005", Gender.OTHER); }

    @Test void saveProfileUpdatesOnlyProfileFieldsAndPreservesIdentity() {
        Long id = user.getId(); var joined = user.getCreatedAt(); String username = user.getUsername(), password = user.getPassword();
        var result = bus.saveProfile(valid()); assertEquals(Status.SUCCESS, result.status());
        assertEquals("Nguyễn An", user.getFullName()); assertEquals("updated@example.com", user.getEmail());
        assertEquals(LocalDate.of(2005, 3, 12), user.getDateOfBirth()); assertEquals(Gender.OTHER, user.getGender());
        assertEquals(id, user.getId()); assertEquals(joined, user.getCreatedAt()); assertEquals(username, user.getUsername()); assertEquals(password, user.getPassword());
    }
    @Test void validationDoesNotWriteAndRejectsRequiredFieldsInvalidEmailDateAndLengths() {
        var before = bus.getProfile();
        for (ProfileInput input : List.of(new ProfileInput("", "", "", "", null),
                new ProfileInput("An", "bad@", "", "31/02/2005", null),
                new ProfileInput("n".repeat(101), "a@example.com", "a".repeat(256), "", null),
                new ProfileInput("An", "a@example.com", "", "01/01/2999", null))) {
            assertEquals(Status.INVALID_INPUT, bus.saveProfile(input).status()); assertEquals(before, bus.getProfile());
        }
        assertEquals(Status.SUCCESS, bus.validateProfile(valid()).status()); assertEquals(before, bus.getProfile());
    }
    @Test void optionalFieldsCanBeClearedAndSameEmailWithDifferentCaseIsAllowed() {
        assertEquals(Status.SUCCESS, bus.saveProfile(new ProfileInput("An", " " + user.getEmail().toUpperCase() + " ", "", "", null)).status());
        assertNull(user.getAddress()); assertNull(user.getDateOfBirth()); assertNull(user.getGender());
    }
    @Test void duplicateEmailIsRejectedWithoutPartialUpdate() {
        User other = accounts.login("tranthib", "Pass@123").orElseThrow(); var before = bus.getProfile();
        var result = bus.saveProfile(new ProfileInput("Changed", other.getEmail().toUpperCase(), "Changed", "", null));
        assertEquals(Status.DUPLICATE_EMAIL, result.status()); assertEquals(before, bus.getProfile());
    }
    @Test void usernameCheckDoesNotWriteAndCommitPreservesAllRelationIds() {
        var before = bus.getProfile(); int messages = db.getMessages().size(), friendships = db.getFriendships().size();
        var members = db.getConversationMembers().stream().map(m -> m.getUserId()).toList();
        assertEquals(Status.SUCCESS, bus.checkUsername("nguyenan_new", "Pass@123").status()); assertEquals(before, bus.getProfile());
        assertEquals(Status.SUCCESS, bus.changeUsername(" nguyenan_new ", "Pass@123").status());
        assertEquals(before.id(), user.getId()); assertEquals(messages, db.getMessages().size()); assertEquals(friendships, db.getFriendships().size());
        assertEquals(members, db.getConversationMembers().stream().map(m -> m.getUserId()).toList());
        assertTrue(accounts.login("nguyenvana", "Pass@123").isEmpty()); assertEquals(user.getId(), accounts.login("nguyenan_new", "Pass@123").orElseThrow().getId());
    }
    @Test void usernameRequiresValueLengthUniqueAndCurrentPassword() {
        var before = bus.getProfile();
        assertEquals(Status.INVALID_INPUT, bus.checkUsername(" ", "Pass@123").status());
        assertEquals(Status.INVALID_INPUT, bus.checkUsername("a".repeat(51), "Pass@123").status());
        assertEquals(Status.INVALID_INPUT, bus.checkUsername("new_user", "").status());
        assertEquals(Status.DUPLICATE_USERNAME, bus.checkUsername("TRANTHIB", "Pass@123").status());
        assertEquals(Status.WRONG_PASSWORD, bus.changeUsername("new_user", "wrong").status());
        assertEquals(Status.UNCHANGED, bus.checkUsername(user.getUsername().toUpperCase(), "Pass@123").status()); assertEquals(before, bus.getProfile());
    }
    @Test void commitRechecksPasswordAndUniquenessAfterConfirmation() {
        assertEquals(Status.SUCCESS, bus.checkUsername("claimed_later", "Pass@123").status());
        assertTrue(accounts.register(new User(0L, "claimed_later", "Pass@123", "Other", null, null, null, "later@example.com", AccountStatus.ACTIVE)));
        assertEquals(Status.DUPLICATE_USERNAME, bus.changeUsername("claimed_later", "Pass@123").status());
        assertEquals(Status.SUCCESS, bus.checkUsername("available", "Pass@123").status());
        assertEquals(Status.SUCCESS, bus.changePassword("Pass@123", "Changed@123", "Changed@123").status());
        assertEquals(Status.WRONG_PASSWORD, bus.changeUsername("available", "Pass@123").status()); assertEquals("nguyenvana", user.getUsername());
    }
    @Test void passwordValidationFailuresDoNotChangeAnything() {
        var before = bus.getProfile();
        assertEquals(Status.WRONG_PASSWORD, bus.changePassword("wrong", "NewPass@123", "NewPass@123").status());
        for (String weak : List.of("short", "lowercase1@", "UPPERCASE1@", "NoDigits@", "NoSymbol123")) {
            assertEquals(Status.INVALID_INPUT, bus.changePassword("Pass@123", weak, weak).status());
        }
        assertEquals(Status.INVALID_INPUT, bus.changePassword("Pass@123", "NewPass@123", "Other@123").status());
        assertEquals(before, bus.getProfile()); assertTrue(accounts.login("nguyenvana", "Pass@123").isPresent());
    }
    @Test void passwordChangeInvalidatesOldAndPreservesWhitespaceAndProfile() {
        var before = bus.getProfile(); assertEquals(Status.SUCCESS, bus.changePassword("Pass@123", " NewPass@123 ", " NewPass@123 ").status());
        assertEquals(before, bus.getProfile()); assertTrue(accounts.login("nguyenvana", "Pass@123").isEmpty());
        assertTrue(accounts.login("nguyenvana", "NewPass@123").isEmpty()); assertTrue(accounts.login("nguyenvana", " NewPass@123 ").isPresent());
    }
    @Test void missingAccountCannotBeModified() {
        db.getUsers().remove(user);
        assertEquals(Status.ACCOUNT_UNAVAILABLE, bus.saveProfile(valid()).status());
        assertEquals(Status.ACCOUNT_UNAVAILABLE, bus.changeUsername("new", "Pass@123").status());
        assertEquals(Status.ACCOUNT_UNAVAILABLE, bus.changePassword("Pass@123", "NewPass@123", "NewPass@123").status());
    }
    @Test void legacyUpdateIgnoresUsernamePasswordAndStatusFromProfilePayload() {
        User payload = new User(user.getId(), "injected", "injected", "Valid Name", null, null, null, user.getEmail(), AccountStatus.LOCKED);
        assertTrue(accounts.updateProfile(payload)); assertEquals("nguyenvana", user.getUsername()); assertEquals(AccountStatus.ACTIVE, user.getStatus());
        assertTrue(accounts.login("nguyenvana", "Pass@123").isPresent()); assertEquals("Valid Name", user.getFullName());
    }
    @Test void concurrentUsernameChangesHaveOnlyOneWinner() throws Exception {
        User other = accounts.login("tranthib", "Pass@123").orElseThrow(); ProfileBUS second = new ProfileBUS(other.getId());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Future<Status> first = pool.submit(() -> { start.await(); return bus.changeUsername("same_name", "Pass@123").status(); });
            Future<Status> next = pool.submit(() -> { start.await(); return second.changeUsername("SAME_NAME", "Pass@123").status(); }); start.countDown();
            var results = List.of(first.get(3, TimeUnit.SECONDS), next.get(3, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter(s -> s == Status.SUCCESS).count()); assertEquals(1, results.stream().filter(s -> s == Status.DUPLICATE_USERNAME).count());
        } finally { pool.shutdownNow(); }
    }
}
