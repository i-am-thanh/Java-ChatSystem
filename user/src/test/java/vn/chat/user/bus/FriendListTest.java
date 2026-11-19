package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import vn.chat.common.mock.*;
import vn.chat.common.model.*;
import vn.chat.common.enums.*;
import vn.chat.user.dao.FriendDAO;
import java.util.List;

class FriendListTest {
    private final MockDatabase db=MockDatabase.getInstance();
    private FriendBUS bus;
    private long actor, peer, other;
    @BeforeEach void setup() {
        db.clear(); MockDataSeeder.seedIfEmpty(); bus=new FriendBUS();
        actor=id("nguyenvana");peer=id("tranthib");other=id("lequangc");
    }
    private long id(String username) { return db.getUsers().stream().filter(u->u.getUsername().equals(username)).findFirst().orElseThrow().getId(); }
    @Test void friendshipIsSymmetricAndDistinct() {
        db.getFriendships().clear();db.getBlockRelations().clear();db.getFriendships().add(new Friendship(db.nextFriendshipId(),peer,actor));db.getFriendships().add(new Friendship(db.nextFriendshipId(),actor,peer));
        assertEquals(List.of(peer),bus.load(actor).friends().stream().map(FriendBUS.Person::id).toList());assertEquals(actor,bus.load(peer).friends().get(0).id());
    }
    @Test void blocksEitherDirectionExcludeFriends() {
        db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),peer,actor));assertTrue(bus.load(actor).friends().stream().noneMatch(p->p.id()==peer));
        assertTrue(bus.load(actor).blocked().stream().noneMatch(p->p.id()==peer));
    }
    @Test void outgoingBlocksOnly() {
        db.getBlockRelations().clear();db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),actor,peer));db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),other,actor));
        assertEquals(List.of(peer),bus.load(actor).blocked().stream().map(FriendBUS.Person::id).toList());
    }
    @Test void filteringIgnoresCaseAndVietnameseAccents() {
        var list=List.of(new FriendBUS.Person(1,"Đặng Thị Hạnh","dang",true),new FriendBUS.Person(2,"Trần Thị Bích","tran",false));
        assertEquals(1,FriendBUS.filter(list," DANG ").size());assertEquals(2,FriendBUS.filter(list,"THI").size());assertTrue(FriendBUS.filter(list,"unknown").isEmpty());
    }
    @Test void immutableSnapshot() { assertThrows(UnsupportedOperationException.class,()->bus.load(actor).friends().clear()); }
    @Test void lockedAccountsAreNotOnline() {
        db.getUsers().stream().filter(u->u.getId()==peer).findFirst().orElseThrow().setStatus(AccountStatus.LOCKED);
        assertFalse(bus.load(actor).friends().stream().filter(p->p.id()==peer).findFirst().orElseThrow().online());
    }
    @Test void unblockDoesNotRestoreFriendshipOrReverseBlock() {
        bus.unfriendOrBlock(actor,peer,true);db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),peer,actor));
        int friendships=db.getFriendships().size();int messages=db.getMessages().size();bus.unblock(actor,peer);
        assertTrue(bus.load(actor).blocked().stream().noneMatch(p->p.id()==peer));assertTrue(bus.load(peer).blocked().stream().anyMatch(p->p.id()==actor));
        assertEquals(friendships,db.getFriendships().size());assertEquals(messages,db.getMessages().size());
    }
    @Test void unblockIsIdempotentAndLastBlockBecomesEmpty() {
        db.getBlockRelations().clear();db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),actor,peer));
        assertTrue(bus.unblock(actor,peer).blocked().isEmpty());assertTrue(bus.unblock(actor,peer).blocked().isEmpty());
    }
    @Test void mutationChecksActorAndTarget() {
        assertThrows(IllegalArgumentException.class,()->bus.unblock(actor,actor));assertThrows(IllegalArgumentException.class,()->bus.unblock(actor,999999));
        db.getUsers().stream().filter(u->u.getId()==actor).findFirst().orElseThrow().setStatus(AccountStatus.LOCKED);
        assertThrows(IllegalStateException.class,()->bus.unblock(actor,peer));
    }
    @Test void failedUnblockLeavesDataUntouched() {
        bus.unfriendOrBlock(actor,peer,true);var previous=bus.load(actor);
        FriendBUS failing=new FriendBUS(new FriendDAO(){@Override public boolean unblock(long a,long b){throw new IllegalStateException("offline");}});
        assertThrows(IllegalStateException.class,()->failing.unblock(actor,peer));assertEquals(previous,bus.load(actor));
    }
    @Test void blockCancelsPendingRequestsBothWays() {
        db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(),actor,peer,FriendRequestStatus.PENDING));db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(),peer,actor,FriendRequestStatus.PENDING));
        bus.unfriendOrBlock(actor,peer,true);bus.unfriendOrBlock(actor,peer,true);
        assertEquals(1,bus.load(actor).blocked().stream().filter(p->p.id()==peer).count());assertTrue(db.getFriendRequests().stream().noneMatch(r->r.getStatus()==FriendRequestStatus.PENDING&&(r.getSenderId()==actor&&r.getReceiverId()==peer||r.getSenderId()==peer&&r.getReceiverId()==actor)));
    }
    @Test void incomingCountIsPendingDistinctAndNotBlocked() {
        db.getFriendRequests().clear();db.getBlockRelations().clear();
        db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(),peer,actor,FriendRequestStatus.PENDING));db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(),peer,actor,FriendRequestStatus.PENDING));db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(),other,actor,FriendRequestStatus.REJECTED));
        assertEquals(1,bus.load(actor).incoming());bus.unfriendOrBlock(actor,peer,true);assertEquals(0,bus.load(actor).incoming());
    }
    @Test void u08UnfriendRemovesBothSidesAndRejectsStaleRepeat() {
        assertTrue(bus.changeRelationship(actor,peer,false).friends().stream().noneMatch(p->p.id()==peer));
        assertTrue(bus.load(peer).friends().stream().noneMatch(p->p.id()==actor));
        assertThrows(IllegalStateException.class,()->bus.changeRelationship(actor,peer,false));
    }
    @Test void u08BlockRemovesFriendshipAndReportsExistingBlock() {
        var result=bus.changeRelationship(actor,peer,true);
        assertTrue(result.blocked().stream().anyMatch(p->p.id()==peer));
        assertTrue(result.friends().stream().noneMatch(p->p.id()==peer));
        assertEquals(result,bus.load(actor));
        var error=assertThrows(FriendBUS.AlreadyBlockedException.class,()->bus.changeRelationship(actor,peer,true));
        assertEquals(result,error.snapshot());
    }
    @Test void u08WriteFailurePreservesFriendshipAndBlockState() {
        var before=bus.load(actor);
        FriendBUS failing=new FriendBUS(new FriendDAO(){@Override public boolean removeFriendshipOrBlock(long a,long b,boolean block){throw new IllegalStateException("offline");}});
        assertThrows(IllegalStateException.class,()->failing.changeRelationship(actor,peer,true));
        assertEquals(before,bus.load(actor));
    }
}
