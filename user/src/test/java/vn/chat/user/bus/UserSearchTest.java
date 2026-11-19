package vn.chat.user.bus;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import vn.chat.common.mock.*;
import vn.chat.common.model.*;
import vn.chat.common.enums.*;

class UserSearchTest {
    private final MockDatabase db=MockDatabase.getInstance();
    private FriendBUS bus;
    private long actor;
    @BeforeEach void setup(){db.clear();MockDataSeeder.seedIfEmpty();bus=new FriendBUS();actor=id("nguyenvana");}
    private long id(String username){return db.getUsers().stream().filter(u->u.getUsername().equals(username)).findFirst().orElseThrow().getId();}

    @Test void usernameSubstringAndExactEmailFindOnlyActiveOtherUsers(){
        assertEquals(1,bus.searchUsers(actor,"dinhvanm").size());
        assertEquals("dinhvanm",bus.searchUsers(actor,"DINHVANM@gmail.com").get(0).person().username());
        assertTrue(bus.searchUsers(actor,"nguyenvana").stream().noneMatch(r->r.person().id()==actor));
        assertThrows(IllegalArgumentException.class,()->bus.searchUsers(actor,"dinhvanm@gmail"));
        db.getUsers().stream().filter(u->u.getId()==id("dinhvanm")).findFirst().orElseThrow().setStatus(AccountStatus.LOCKED);
        assertTrue(bus.searchUsers(actor,"dinhvanm").isEmpty());
    }
    @Test void searchReturnsCurrentRelationshipAndPendingRequestId(){
        assertEquals(FriendBUS.Relation.FRIEND,bus.searchUsers(actor,"tranthib").get(0).relation());
        var outgoing=bus.searchUsers(actor,"dinhvanm").get(0);assertEquals(FriendBUS.Relation.SENT,outgoing.relation());assertTrue(outgoing.requestId()>0);
        var incoming=bus.searchUsers(actor,"donamk").get(0);assertEquals(FriendBUS.Relation.RECEIVED,incoming.relation());assertTrue(incoming.requestId()>0);
        assertEquals(FriendBUS.Relation.NONE,bus.searchUsers(actor,"vothif").get(0).relation());
    }
    @Test void blockedUsersAreHiddenEitherDirection(){
        long target=id("vothif");db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),actor,target));assertTrue(bus.searchUsers(actor,"vothif").isEmpty());
        db.getBlockRelations().clear();db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(),target,actor));assertTrue(bus.searchUsers(actor,"vothif").isEmpty());
    }
    @Test void sendUpdatesRelationshipOnceAndStaleActionsFail(){
        long target=id("vothif");assertTrue(bus.sendFriendRequest(actor,target));assertEquals(FriendBUS.Relation.SENT,bus.searchUsers(actor,"vothif").get(0).relation());
        assertFalse(bus.sendFriendRequest(actor,target));
        long request=bus.searchUsers(actor,"vothif").get(0).requestId();bus.cancelRequest(actor,request);assertEquals(FriendBUS.Relation.NONE,bus.searchUsers(actor,"vothif").get(0).relation());
        assertThrows(IllegalStateException.class,()->bus.cancelRequest(actor,request));
    }
    @Test void validationRejectsEmptyAndMalformedEmail(){
        assertThrows(IllegalArgumentException.class,()->bus.searchUsers(actor,"  "));
        assertThrows(IllegalArgumentException.class,()->bus.searchUsers(actor,"vothif@"));
    }
}
