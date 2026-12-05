package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.user.bus.FriendBUS;
import vn.chat.user.gui.friend.FriendListPanel;
import vn.chat.user.net.ClientRuntime;
import javax.swing.*;
import java.awt.Container;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;
import static vn.chat.server.phase2.Phase2PasswordResetTest.*;

@Timeout(30)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class Phase2FriendActionsTest extends PostgresServerSupport {
    @AfterEach void runtime(){ClientRuntime.disable();}
    private FriendBUS connect()throws Exception{ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","nguyenvana","password","Pass@123"));return new FriendBUS();}
    @Test void detachedBusNeverMutatesNextLoginOrFallsBackToMock()throws Exception{
        FriendBUS old=connect();assertEquals(5,old.load(2).friends().size());
        ClientRuntime.logout();ClientRuntime.call("LOGIN",ClientRuntime.data("username","tranthib","password","Pass@123"));
        assertThrows(CancellationException.class,()->old.unfriendOrBlock(2,7,false));
        assertThrows(CancellationException.class,()->old.searchUsers(2,"lequangc"));
        assertEquals(1,queryCount("SELECT count(*) FROM friendships WHERE user1_id=3 AND user2_id=7"));
        ClientRuntime.disable();assertThrows(CancellationException.class,()->old.unblock(2,14));assertThrows(CancellationException.class,()->old.loadRequests(2));
    }
    @Test void swingCancelKeepsFriendThenConfirmRemovesAndPushesToPeer()throws Exception{
        try(var peer=client()){
            login(peer,"tranthib","Pass@123");var events=new LinkedBlockingQueue<String>();peer.addEventListener(e->{if(e.name().equals("FRIEND_UPDATED"))events.add(e.name());});
            var bus=connect();var frame=frame(bus);var panel=(FriendListPanel)frame.getContentPane();
            try{
                await(()->find(panel,"friendMore_3")!=null);action(panel,3,1);
                click(panel,"cancelFriendConfirmation");assertEquals(1,queryCount("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=3"));
                action(panel,3,1);click(panel,"confirmFriendAction");
                await(()->!panel.isBusy()&&find(panel,"friendRow_3")==null);
                assertEquals(0,queryCount("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=3"));
                assertEquals("FRIEND_UPDATED",events.poll(3,TimeUnit.SECONDS));
                assertTrue(bus.load(2).friends().stream().noneMatch(p->p.id()==3));
            }finally{edt(()->{frame.dispose();return null;});}
        }
    }
    @Test void swingBlockClearsFriendAndPendingAndUnblockDoesNotRestoreFriendship()throws Exception{
        try(var db=jdbc();var st=db.createStatement()){st.executeUpdate("DELETE FROM friend_requests WHERE (sender_id=2 AND receiver_id=4) OR (sender_id=4 AND receiver_id=2)");st.executeUpdate("INSERT INTO friend_requests(sender_id,receiver_id,status) VALUES(4,2,'PENDING')");}
        var bus=connect();var frame=frame(bus);var panel=(FriendListPanel)frame.getContentPane();
        try{
            await(()->find(panel,"friendMore_4")!=null);action(panel,4,2);click(panel,"cancelFriendConfirmation");
            assertEquals(0,queryCount("SELECT count(*) FROM blocks WHERE blocker_id=2 AND blocked_id=4"));
            action(panel,4,2);click(panel,"confirmFriendAction");await(()->!panel.isBusy()&&find(panel,"friendRow_4")==null);
            assertEquals(1,queryCount("SELECT count(*) FROM blocks WHERE blocker_id=2 AND blocked_id=4"));
            assertEquals(0,queryCount("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=4"));
            assertEquals(0,queryCount("SELECT count(*) FROM friend_requests WHERE ((sender_id=2 AND receiver_id=4) OR (sender_id=4 AND receiver_id=2)) AND status='PENDING'"));
            assertFalse(bus.sendFriendRequest(2,4));assertTrue(bus.searchUsers(2,"lequangc").isEmpty());
            click(panel,"tabBLOCKED");await(()->find(panel,"unblock_4")!=null);click(panel,"unblock_4");click(panel,"confirmFriendAction");
            await(()->!panel.isBusy()&&find(panel,"unblock_4")==null);
            assertEquals(0,queryCount("SELECT count(*) FROM blocks WHERE blocker_id=2 AND blocked_id=4"));
            assertEquals(0,queryCount("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=4"));assertTrue(bus.sendFriendRequest(2,4));
        }finally{edt(()->{frame.dispose();return null;});}
    }
    static long queryCount(String sql)throws Exception{try(var c=jdbc();var st=c.createStatement();var rs=st.executeQuery(sql)){rs.next();return rs.getLong(1);}}
    private JFrame frame(FriendBUS bus)throws Exception{return edt(()->{var f=new JFrame("U08 integration");f.setSize(1280,800);f.setContentPane(new FriendListPanel(ClientRuntime.currentUser(),bus));f.setVisible(true);return f;});}
    private void action(FriendListPanel panel,long id,int index)throws Exception{click(panel,"friendMore_"+id);edt(()->{var field=FriendListPanel.class.getDeclaredField("popup");field.setAccessible(true);((AbstractButton)find((Container)field.get(panel),"friendAction"+index)).doClick();return null;});}
    static void click(Container root,String name)throws Exception{edt(()->{var button=(AbstractButton)find(root,name);assertNotNull(button,name);assertTrue(button.isEnabled(),name);button.doClick();return null;});}
    static void await(BooleanSupplier check)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(System.nanoTime()<end){if(edt(check::getAsBoolean))return;Thread.sleep(25);}assertTrue(edt(check::getAsBoolean));}
}
