package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.server.dao.friend.PresenceRepository;
import vn.chat.common.net.ServerConnection;
import vn.chat.user.net.*;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.friend.FriendListPanel;
import javax.swing.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static vn.chat.server.phase2.Phase2PasswordResetTest.*;
import static vn.chat.server.phase2.Phase2FriendActionsTest.await;

@Timeout(30)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class Phase2PresenceTest extends PostgresServerSupport {
    @BeforeEach void cleanConversations()throws Exception{sql("DELETE FROM conversations");}
    @AfterEach void runtime(){ClientRuntime.disable();}
    static void sql(String query)throws Exception{try(var c=jdbc();var s=c.createStatement()){s.execute(query);}}
    static BlockingQueue<ServerConnection.Event> watch(ServerConnection client){var q=new LinkedBlockingQueue<ServerConnection.Event>();client.addEventListener(e->{if(e.name().equals("USER_STATUS_CHANGED"))q.add(e);});return q;}
    private void event(BlockingQueue<ServerConnection.Event> q,long id,boolean online)throws Exception{var e=q.poll(3,TimeUnit.SECONDS);assertNotNull(e);assertEquals(id,e.payload().get("userId").getAsLong());assertEquals(online,e.payload().get("online").getAsBoolean());assertEquals(online,online(id));assertEquals(Set.of("userId","online"),e.payload().keySet());}
    @Test void firstSessionAndLastLogoutOnlyEmitAfterCommit()throws Exception{
        try(var observer=client();var first=client();var second=client()){
            login(observer,"tranthib","Pass@123");var q=watch(observer);
            assertTrue(login(first,"nguyenvana","Pass@123").successful());event(q,2,true);
            assertTrue(login(second,"nguyenvana","Pass@123").successful());assertNull(q.poll(250,TimeUnit.MILLISECONDS));
            request(first,"LOGOUT",data());assertTrue(online(2));assertNull(q.poll(250,TimeUnit.MILLISECONDS));
            request(second,"LOGOUT",data());event(q,2,false);assertEquals(0,application.sessions().countForUser(2));
        }
    }
    @Test void recipientsDeduplicateFriendsAndDirectPeersAndHideBlocksBothWays()throws Exception{
        sql("DELETE FROM friendships WHERE user1_id=2 OR user2_id=2; INSERT INTO friendships(user1_id,user2_id) VALUES(2,3); INSERT INTO conversations(id,type) VALUES(92001,'DIRECT'),(92002,'DIRECT'),(92003,'DIRECT'),(92004,'GROUP'),(92005,'DIRECT'),(92006,'DIRECT'); INSERT INTO conversation_members(conversation_id,user_id) VALUES(92001,2),(92001,3),(92002,2),(92002,18),(92003,2),(92003,4),(92004,2),(92004,6),(92005,2),(92005,7),(92006,2),(92006,5); UPDATE conversation_members SET left_at=now() WHERE conversation_id=92005 AND user_id=7; INSERT INTO blocks(blocker_id,blocked_id) VALUES(2,4),(5,2)");
        assertEquals(List.of(3L,18L),new PresenceRepository().recipients(2));
        try(var friend=client();var peer=client();var blocked=client();var stranger=client();var actor=client()){
            login(friend,"tranthib","Pass@123");login(peer,"khac_demo","Pass@123");login(blocked,"lequangc","Pass@123");login(stranger,"hoangvane","Pass@123");
            var fq=watch(friend);var pq=watch(peer);var bq=watch(blocked);var sq=watch(stranger);
            login(actor,"nguyenvana","Pass@123");event(fq,2,true);event(pq,2,true);assertNull(fq.poll(100,TimeUnit.MILLISECONDS));assertNull(bq.poll(200,TimeUnit.MILLISECONDS));assertNull(sq.poll(200,TimeUnit.MILLISECONDS));
            actor.close();event(fq,2,false);event(pq,2,false);
        }
    }
    @Test void failedLoginEmitsNothingAndDeliveryFailureDoesNotBreakAuthentication()throws Exception{
        try(var observer=client();var actor=client()){
            login(observer,"tranthib","Pass@123");var q=watch(observer);
            assertFalse(login(actor,"nguyenvana","wrong").successful());assertNull(q.poll(200,TimeUnit.MILLISECONDS));assertFalse(online(2));
            application.chatEventSink((id,event,excluded)->{throw new IllegalStateException("Simulated unreachable recipient");});
            assertTrue(login(actor,"nguyenvana","Pass@123").successful());assertTrue(request(actor,"WHOAMI",data()).successful());assertTrue(online(2));
        }
        awaitOffline(2);
    }
    @Test void u05AndU09RefreshFromEventsWithPollingStopped()throws Exception{
        ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","nguyenvana","password","Pass@123"));
        new RemoteChatData().open(2,3);
        JFrame friends=edt(()->{var f=new JFrame("U05 presence");f.setSize(1280,800);f.setContentPane(new FriendListPanel(ClientRuntime.currentUser()));f.setVisible(true);return f;});
        JFrame chats=edt(()->{var f=new JFrame("U09 presence");f.setSize(1280,800);f.setContentPane(new ChatPanel(ClientRuntime.currentUser()));f.setVisible(true);return f;});
        var fp=(FriendListPanel)friends.getContentPane();var cp=(ChatPanel)chats.getContentPane();
        try{
            edt(()->{((javax.swing.Timer)field(fp,"poll")).stop();((javax.swing.Timer)field(cp,"refreshTimer")).stop();return null;});
            await(()->find(fp,"presence_3")!=null&&!fp.isBusy());
            await(()->((JList<?>)field(cp,"conversationList")).getModel().getSize()>0);
            edt(()->{((JList<?>)field(cp,"conversationList")).setSelectedIndex(0);return null;});
            await(()->header(cp).contains("Offline"));assertTrue(edt(()->((JLabel)find(fp,"presence_3")).getText()).contains("Offline"));
            try(var other=client()){
                login(other,"tranthib","Pass@123");
                await(()->!fp.isBusy()&&((JLabel)find(fp,"presence_3")).getText().contains("Đang online")&&header(cp).contains("Đang online"));
                other.close();
                await(()->!fp.isBusy()&&((JLabel)find(fp,"presence_3")).getText().contains("Offline")&&header(cp).contains("Offline"));
            }
            assertFalse(edt(()->((javax.swing.Timer)field(fp,"poll")).isRunning()));assertFalse(edt(()->((javax.swing.Timer)field(cp,"refreshTimer")).isRunning()));
        }finally{edt(()->{friends.dispose();chats.dispose();return null;});}
    }
    private static String header(ChatPanel p){var label=(JLabel)field(p,"headerState");return label==null?"":label.getText();}
    static Object field(Object object,String name){try{var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
}
