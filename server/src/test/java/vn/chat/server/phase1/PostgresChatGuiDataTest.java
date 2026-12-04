package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.user.bus.*;
import vn.chat.user.net.*;
import vn.chat.common.enums.MessageStatus;
import javax.swing.SwingUtilities;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Receipt read authorization/pagination and the production GUI DTO adapter. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresChatGuiDataTest extends PostgresServerSupport {
    @BeforeEach void fixture()throws Exception{PostgresMessageSendTest.sql("DELETE FROM conversations");application.chatEventSink(server::sendEventToUser);}
    @AfterEach void runtime(){ClientRuntime.disable();}
    private void loginRuntime(){ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","nguyenvana","password","Pass@123"));}

    @Test void ownReceiptStatusSurvivesNewSenderSessionAndPagesWithoutDisclosure()throws Exception{
        loginRuntime();var groupBus=new GroupBUS();long group=groupBus.createGroup("Receipt PostgreSQL",2,List.of(3L,4L)).getId();
        var chat=new ChatBUS();chat.getConversationItems(2);chat.sendMessage(group,2,"Trạng thái được lưu");
        var message=chat.getThread(group,2).get(0);assertEquals(2,message.receipts().size());assertTrue(message.receipts().stream().allMatch(r->r.status()==MessageStatus.SENT));
        var scope=RemoteChatData.data("conversationId",group,"receiptsMessageId",message.id(),"limit",1);
        var first=ClientRuntime.call("MESSAGE_LIST",scope);assertEquals(1,first.getAsJsonArray("receipts").size());assertTrue(first.getAsJsonArray("messages").isEmpty());assertFalse(first.get("receiptsNextCursor").isJsonNull());
        scope.add("receiptsCursor",first.get("receiptsNextCursor"));var second=ClientRuntime.call("MESSAGE_LIST",scope);assertEquals(4,second.getAsJsonArray("receipts").get(0).getAsJsonObject().get("recipientId").getAsLong());assertTrue(second.get("receiptsNextCursor").isJsonNull());
        try(var b=client();var outsider=client()){
            assertTrue(login(b,"tranthib","Pass@123").successful());assertTrue(login(outsider,"phamthid","Pass@123").successful());
            assertEquals("FORBIDDEN",request(b,"MESSAGE_LIST",scope).error().code());assertEquals("FORBIDDEN",request(outsider,"MESSAGE_LIST",scope).error().code());
            assertTrue(request(b,"MESSAGE_MARK_READ",PostgresDeliveryTest.ack(group,message.id())).successful());
        }
        ClientRuntime.logout();ClientRuntime.call("LOGIN",ClientRuntime.data("username","nguyenvana","password","Pass@123"));
        var fresh=new ChatBUS();fresh.getConversationItems(2);var receipts=fresh.getThread(group,2).get(0).receipts();
        assertEquals(MessageStatus.READ,receipts.stream().filter(r->r.recipientId()==3).findFirst().orElseThrow().status());assertEquals(MessageStatus.SENT,receipts.stream().filter(r->r.recipientId()==4).findFirst().orElseThrow().status());
        assertThrows(ClientRuntime.RemoteFailure.class,()->ClientRuntime.call("MESSAGE_LIST",scope)); // old connection cursor
        PostgresMessageSendTest.sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+message.id()+",2)");
        var hidden=RemoteChatData.data("conversationId",group,"receiptsMessageId",message.id());assertEquals("FORBIDDEN",assertThrows(ClientRuntime.RemoteFailure.class,()->ClientRuntime.call("MESSAGE_LIST",hidden)).code());
    }
    @Test void oldBusNeverFallsBackToMockOrUsesTheNextLoginAndEdtRejectsIo()throws Exception{
        loginRuntime();Object token=ClientRuntime.sessionToken();var old=new ChatBUS();var groups=new GroupBUS();long group=groups.createGroup("Phiên riêng",2,List.of(3L)).getId();
        SwingUtilities.invokeAndWait(()->assertThrows(IllegalStateException.class,()->old.getConversationItems(2)));
        ClientRuntime.logout();ClientRuntime.call("LOGIN",ClientRuntime.data("username","tranthib","password","Pass@123"));
        assertThrows(IllegalStateException.class,()->old.sendMessage(group,2,"Không được gửi bằng phiên B"));
        assertThrows(IllegalStateException.class,()->groups.renameGroup(group,2,"Không được đổi tên bằng phiên B"));
        assertTrue(ClientRuntime.markMessagesReadForSession(token,group,List.of(1L)).isCompletedExceptionally());
        ClientRuntime.disable();assertThrows(IllegalStateException.class,()->old.getConversationItems(2));
        assertEquals(0,PostgresMessageSendTest.scalar("SELECT count(*) FROM messages"));
    }
    @Test void catchUpAcrossMultipleFramesDoesNotLoseMessagesInABurst()throws Exception{
        loginRuntime();var data=new RemoteChatData();long conversation=data.open(2,3).getId();data.send(conversation,2,"anchor");
        var initial=data.history(conversation,2,null);long anchor=initial.messages().get(0).id();
        for(int i=0;i<45;i++)data.send(conversation,2,"burst "+i);
        var catchUp=data.latest(conversation,2,Set.of(anchor));Set<Long> ids=new HashSet<>();catchUp.messages().forEach(m->assertTrue(ids.add(m.id())));
        assertEquals(46,ids.size());assertTrue(ids.contains(anchor));
    }
}
