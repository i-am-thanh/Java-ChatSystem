package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import vn.chat.common.mock.*;
import vn.chat.common.model.*;
import vn.chat.common.enums.*;
import java.util.List;

class FriendRequestTest {
    private final MockDatabase db = MockDatabase.getInstance();
    private FriendBUS bus;
    private long actor;
    @BeforeEach void setup() { db.clear(); MockDataSeeder.seedIfEmpty(); bus = new FriendBUS(); actor = id("nguyenvana"); }
    private long id(String username) { return db.getUsers().stream().filter(u -> u.getUsername().equals(username)).findFirst().orElseThrow().getId(); }

    @Test void pendingListsExcludeHistoryAndAreImmutable() {
        var snapshot = bus.loadRequests(actor);
        assertEquals(2, snapshot.received().size()); assertEquals(1, snapshot.sent().size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.received().clear());
        assertTrue(snapshot.received().stream().allMatch(i -> i.person().name() != null && i.createdAt() != null));
    }
    @Test void acceptingCreatesOneFriendshipAndCannotBeRepeated() {
        long request = bus.loadRequests(actor).received().get(0).id();
        long sender = bus.loadRequests(actor).received().get(0).person().id();
        int messages = db.getMessages().size();
        assertEquals(1, bus.respond(actor, request, true).received().size());
        assertEquals(1, db.getFriendships().stream().filter(f -> f.contains(actor) && f.contains(sender)).count());
        assertEquals(messages, db.getMessages().size());
        assertThrows(IllegalStateException.class, () -> bus.respond(actor, request, true));
    }
    @Test void decliningDoesNotCreateFriendshipAndOnlyRecipientCanRespond() {
        var invite = bus.loadRequests(actor).received().get(0);
        int before = db.getFriendships().size();
        assertThrows(IllegalStateException.class, () -> bus.respond(invite.person().id(), invite.id(), false));
        assertEquals(1, bus.respond(actor, invite.id(), false).received().size());
        assertEquals(before, db.getFriendships().size());
    }
    @Test void cancelOnlyBySenderAndCannotBeRepeated() {
        long request = bus.loadRequests(actor).sent().get(0).id();
        assertThrows(IllegalStateException.class, () -> bus.cancelRequest(id("dinhvanm"), request));
        assertTrue(bus.cancelRequest(actor, request).sent().isEmpty());
        assertThrows(IllegalStateException.class, () -> bus.cancelRequest(actor, request));
    }
    @Test void blockedOrLockedPeopleCannotBeInvited() {
        long target = id("tranthib");
        assertFalse(bus.sendFriendRequest(actor, target));
        db.getFriendships().removeIf(f -> f.contains(actor) && f.contains(target));
        db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(), target, actor));
        assertFalse(bus.sendFriendRequest(actor, target));
        db.getBlockRelations().clear();
        db.getUsers().stream().filter(u -> u.getId() == target).findFirst().orElseThrow().setStatus(AccountStatus.LOCKED);
        assertFalse(bus.sendFriendRequest(actor, target));
    }
    @Test void staleInvitationDoesNotChangeData() {
        var invite = bus.loadRequests(actor).received().get(0);
        db.getFriendRequests().stream().filter(r -> r.getId() == invite.id()).findFirst().orElseThrow().setStatus(FriendRequestStatus.REJECTED);
        int before = db.getFriendships().size();
        assertThrows(IllegalStateException.class, () -> bus.respond(actor, invite.id(), true));
        assertEquals(before, db.getFriendships().size());
    }
}
