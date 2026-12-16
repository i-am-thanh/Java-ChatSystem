package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.admin.bus.AdminGroupBUS;
import vn.chat.admin.gui.groupmanagement.GroupListPanel;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.*;
import vn.chat.server.net.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Isolated PostgreSQL only: overrides seed-based support with explicit A03 fixtures. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:55433/chatme_phase1_test")
@Timeout(45)
class PostgresAdminGroupTest extends PostgresServerSupport {
    long group,direct;
    @Override @BeforeEach void resetPostgres()throws Exception {
        // Superclass verifies the exact dedicated database name before this method can run.
        sql("TRUNCATE users RESTART IDENTITY CASCADE");
        sql("TRUNCATE conversations RESTART IDENTITY CASCADE");
        String hash=org.mindrot.jbcrypt.BCrypt.hashpw("Pass@123",org.mindrot.jbcrypt.BCrypt.gensalt(4));
        try(var c=jdbc();var s=c.prepareStatement("INSERT INTO users(id,username,password_hash,full_name,email,role,status) VALUES (?,?,?,?,?,?,?)")){
            for(int i=1;i<=4;i++){s.setInt(1,i);s.setString(2,i==1?"a03_admin":"a03_user"+i);s.setString(3,hash);s.setString(4,"Người "+i);s.setString(5,"a03_"+i+"@example.test");s.setString(6,i==1?"ADMIN":"USER");s.setString(7,i==3?"LOCKED":"ACTIVE");s.executeUpdate();}
        }
        group=insertGroup("DB_ONLY Đồ án", "GROUP");direct=insertGroup("DIRECT_HIDDEN","DIRECT");
        sql("INSERT INTO conversation_members(conversation_id,user_id,role,left_at) VALUES ("+group+",2,'ADMIN',NULL),("+group+",3,'ADMIN',NULL),("+group+",4,'MEMBER',clock_timestamp())");
        for(int i=0;i<35;i++)insertGroup(String.format("Trang %02d ",35-i)+"\\\"".repeat(55),"GROUP");
        // Two equal-name/equal-time groups require ID as the final tie breaker.
        insertGroup("Trùng","GROUP");insertGroup("Trùng","GROUP");
        sql("UPDATE conversations SET created_at='2026-01-01T00:00:00Z'");
    }
    @AfterEach void clearClient()throws Exception {
        AdminRuntime.disable();edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});MockDatabase.getInstance().clear();
    }
    private static void sql(String query)throws Exception{try(var c=jdbc();var s=c.createStatement()){s.execute(query);}}
    private static long insertGroup(String name,String type)throws Exception{try(var c=jdbc();var s=c.prepareStatement("INSERT INTO conversations(name,type) VALUES (?,?) RETURNING id")){s.setString(1,name);s.setString(2,type);try(var r=s.executeQuery()){r.next();return r.getLong(1);}}}
    private static JsonObject p(Object... pairs){return AdminRuntime.data(pairs);}
    private static JsonObject ok(ServerConnection c,String command,JsonObject p)throws Exception{
        var r=request(c,command,p);assertTrue(r.successful(),()->String.valueOf(r.error()));
        assertTrue(new GsonBuilder().serializeNulls().create().toJson(Packet.ok(r.id(),r.payload()).toJsonObject()).length()<=8192);
        return r.payload();
    }
    private ServerConnection admin()throws Exception{var c=client();assertTrue(login(c,"a03_admin","Pass@123").successful());return c;}
    private void runtime(){AdminRuntime.enable(trustedContext,"localhost",server.port());AdminRuntime.login("a03_admin","Pass@123");}

    @Test void systemAdminOnlyCurrentMembershipCountsAndMetadataOnly()throws Exception {
        try(var anonymous=client();var member=client();var admin=admin()){
            assertEquals("UNAUTHENTICATED",request(anonymous,Commands.ADMIN_GROUP_LIST,p()).error().code());
            assertTrue(login(member,"a03_user2","Pass@123").successful());
            for(String cmd:List.of(Commands.ADMIN_GROUP_LIST,Commands.ADMIN_GROUP_DETAIL))
                assertEquals("FORBIDDEN",request(member,cmd,p("groupId",group,"role","ADMIN","actorId",1)).error().code());
            var detail=ok(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group));
            var g=detail.getAsJsonObject("group");assertEquals(2,g.get("memberCount").getAsInt());assertEquals(2,g.get("adminCount").getAsInt());
            assertEquals(Set.of("id","name","createdAt","encrypted","cryptoMode","memberCount","adminCount"),g.keySet());
            assertEquals("PLAINTEXT",g.get("cryptoMode").getAsString());
            assertFalse(g.get("encrypted").getAsBoolean());
            sql("UPDATE conversations SET is_encrypted=true WHERE id="+group);
            var legacy=ok(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group)).getAsJsonObject("group");
            assertEquals(g.keySet(),legacy.keySet()); // Metadata only, even for legacy encrypted=true.
            assertEquals("LEGACY_PLAINTEXT",legacy.get("cryptoMode").getAsString());
            assertTrue(legacy.get("encrypted").getAsBoolean());
            var members=detail.getAsJsonArray("members");assertEquals(2,members.size());assertEquals("LOCKED",members.get(1).getAsJsonObject().get("status").getAsString());
            assertEquals(Set.of("id","fullName","username","role","status"),members.get(0).getAsJsonObject().keySet());
            assertEquals("NOT_FOUND",request(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",direct)).error().code());
            var filtered=ok(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group,"query","nguoi 3","adminsOnly",true));
            assertEquals(1,filtered.get("total").getAsInt());assertEquals(2,filtered.getAsJsonObject("group").get("memberCount").getAsInt());
            var first=ok(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group,"limit",1));
            var next=ok(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group,"limit",1,"cursor",first.get("nextCursor").getAsString()));
            assertEquals(3,next.getAsJsonArray("members").get(0).getAsJsonObject().get("id").getAsLong());assertTrue(next.get("nextCursor").isJsonNull());
            assertEquals("INVALID_REQUEST",request(admin,Commands.ADMIN_GROUP_DETAIL,p("groupId",group,"adminsOnly",true,"cursor",first.get("nextCursor").getAsString())).error().code());
            sql("UPDATE users SET role='USER' WHERE id=1");
            assertEquals("FORBIDDEN",request(admin,Commands.ADMIN_GROUP_LIST,p()).error().code());
        }
    }
    @Test void globalFilteringSortingSnapshotPaginationAndFrameBudget()throws Exception {
        try(var admin=admin()){
            var first=ok(admin,Commands.ADMIN_GROUP_LIST,p("sort","NAME_AZ","limit",50));
            assertTrue(first.getAsJsonArray("groups").size()<38);assertFalse(first.get("nextCursor").isJsonNull());
            insertGroup("AAA later","GROUP");
            List<JsonObject> all=new ArrayList<>();JsonObject page=first;Set<Long> ids=new HashSet<>();
            while(true){for(var v:page.getAsJsonArray("groups")){var g=v.getAsJsonObject();assertTrue(ids.add(g.get("id").getAsLong()));all.add(g);}if(page.get("nextCursor").isJsonNull())break;page=ok(admin,Commands.ADMIN_GROUP_LIST,p("sort","NAME_AZ","limit",2,"cursor",page.get("nextCursor").getAsString()));}
            assertEquals(38,all.size());assertEquals("DB_ONLY Đồ án",all.get(0).get("name").getAsString());
            var ties=all.stream().filter(g->g.get("name").getAsString().equals("Trùng")).toList();assertTrue(ties.get(0).get("id").getAsLong()<ties.get(1).get("id").getAsLong());
            var matched=ok(admin,Commands.ADMIN_GROUP_LIST,p("query","do an","limit",1));assertEquals(group,matched.getAsJsonArray("groups").get(0).getAsJsonObject().get("id").getAsLong());
            var reverse=ok(admin,Commands.ADMIN_GROUP_LIST,p("sort","NAME_ZA","limit",1));assertEquals("Trùng",reverse.getAsJsonArray("groups").get(0).getAsJsonObject().get("name").getAsString());
            for(String sort:List.of("CREATED_NEWEST","CREATED_OLDEST")){
                var sorted=ok(admin,Commands.ADMIN_GROUP_LIST,p("sort",sort,"query","Trùng","limit",1));assertEquals(ties.get(0).get("id"),sorted.getAsJsonArray("groups").get(0).getAsJsonObject().get("id"));
            }
            assertEquals("INVALID_REQUEST",request(admin,Commands.ADMIN_GROUP_LIST,p("sort","NAME_ZA","cursor",first.get("nextCursor").getAsString())).error().code());
            assertEquals("CONFLICT",request(admin,Commands.ADMIN_GROUP_LIST,p("cursor","expired")).error().code());
            assertEquals("INVALID_REQUEST",request(admin,Commands.ADMIN_GROUP_LIST,p("limit",51)).error().code());
        }
    }
    @Test void creationDateRangeUsesVietnamDaysBeforePagingAndReachesGui()throws Exception {
        long before=insertGroup("Date boundary before","GROUP"),start=insertGroup("Date boundary start","GROUP"),end=insertGroup("Date boundary end","GROUP"),after=insertGroup("Date boundary after","GROUP");
        sql("UPDATE conversations SET created_at='2026-05-09T16:59:59Z' WHERE id="+before);
        sql("UPDATE conversations SET created_at='2026-05-09T17:00:00Z' WHERE id="+start);
        sql("UPDATE conversations SET created_at='2026-05-10T16:59:59.999999Z' WHERE id="+end);
        sql("UPDATE conversations SET created_at='2026-05-10T17:00:00Z' WHERE id="+after);
        try(var admin=admin()){
            var first=ok(admin,Commands.ADMIN_GROUP_LIST,p("query","Date boundary","fromDate","2026-05-10","toDate","2026-05-10","sort","CREATED_OLDEST","limit",1));
            assertEquals(2,first.get("total").getAsInt());assertEquals(start,first.getAsJsonArray("groups").get(0).getAsJsonObject().get("id").getAsLong());
            String cursor=first.get("nextCursor").getAsString();
            var next=ok(admin,Commands.ADMIN_GROUP_LIST,p("query","Date boundary","fromDate","2026-05-10","toDate","2026-05-10","sort","CREATED_OLDEST","cursor",cursor));
            assertEquals(end,next.getAsJsonArray("groups").get(0).getAsJsonObject().get("id").getAsLong());assertTrue(next.get("nextCursor").isJsonNull());
            assertEquals("INVALID_REQUEST",request(admin,Commands.ADMIN_GROUP_LIST,p("query","Date boundary","fromDate","2026-05-11","toDate","2026-05-11","sort","CREATED_OLDEST","cursor",cursor)).error().code());
            assertEquals(3,ok(admin,Commands.ADMIN_GROUP_LIST,p("query","Date boundary","fromDate","2026-05-10")).get("total").getAsInt());
            assertEquals(3,ok(admin,Commands.ADMIN_GROUP_LIST,p("query","Date boundary","toDate","2026-05-10")).get("total").getAsInt());
            assertEquals(0,ok(admin,Commands.ADMIN_GROUP_LIST,p("query","missing","fromDate","2026-05-10")).get("total").getAsInt());
            for(var invalid:List.of(p("fromDate","2026-02-30"),p("fromDate","2026-05-11","toDate","2026-05-10")))
                assertEquals("INVALID_REQUEST",request(admin,Commands.ADMIN_GROUP_LIST,invalid).error().code());
        }
        runtime();
        assertEquals(2,new AdminGroupBUS().searchGroups("Date boundary",java.time.LocalDate.parse("2026-05-10"),java.time.LocalDate.parse("2026-05-10"),AdminGroupBUS.GroupSort.CREATED_NEWEST).size());
        GroupListPanel panel=edt(()->{var v=new GroupListPanel();var f=new JFrame("A03 date filter");f.setContentPane(v);f.setSize(1024,720);f.setVisible(true);return v;});
        waitUi(()->model(panel,"groupModel").getRowCount()==42);
        edt(()->{((JTextField)field(panel,"txtSearch")).setText("Date boundary");
            ((vn.chat.admin.gui.statistics.AdminUi.DateField)field(panel,"dateFrom")).setDate(java.time.LocalDate.parse("2026-05-10"));
            ((vn.chat.admin.gui.statistics.AdminUi.DateField)field(panel,"dateTo")).setDate(java.time.LocalDate.parse("2026-05-10"));
            invoke(panel,"loadGroups",new Class[]{});return null;});
        waitUi(()->model(panel,"groupModel").getRowCount()==2);
        edt(()->{assertEquals("Date boundary end",model(panel,"groupModel").getValueAt(0,0));capture(panel,"date-filter");return null;});
    }
    @Test void guiUsesPostgresNotMockAndShowsRealCounts()throws Exception {
        assertFalse(GraphicsEnvironment.isHeadless(),"A03 requires a real Swing desktop for this acceptance test");
        MockDatabase.getInstance().clear();MockDatabase.getInstance().getConversations().add(new Conversation(900001L,"MOCK_ONLY must never appear",ConversationType.GROUP,false));
        runtime();GroupListPanel panel=edt(()->{var v=new GroupListPanel();var frame=new JFrame("A03 PostgreSQL");frame.setContentPane(v);frame.setSize(1080,760);frame.setVisible(true);return v;});
        waitUi(()->model(panel,"groupModel").getRowCount()==38);
        edt(()->{var model=model(panel,"groupModel");boolean found=false;for(int i=0;i<model.getRowCount();i++){String title=model.getValueAt(i,0).toString();assertFalse(title.contains("MOCK_ONLY"));if(title.equals("DB_ONLY Đồ án")){found=true;assertEquals("2",model.getValueAt(i,2));assertEquals("2",model.getValueAt(i,3));}}assertTrue(found);capture(panel,"list");
            var groups=(List<AdminGroupBUS.GroupSummary>)field(panel,"groups");invoke(panel,"openDetail",new Class[]{Conversation.class},groups.stream().filter(g->g.getGroup().getId()==group).findFirst().orElseThrow().getGroup());return null;});
        waitUi(()->model(panel,"memberModel").getRowCount()==2);edt(()->{capture(panel,"detail");return null;});
        var old=new AdminGroupBUS();server.close();assertThrows(AdminRuntime.RemoteFailure.class,()->old.searchGroups("",null));
        assertTrue(new AdminGroupBUS().isRemote()); // Connection failure does not select mock mode.
        edt(()->{((JTextField)field(panel,"txtSearch")).setText("refresh");invoke(panel,"loadGroups",new Class[]{});((CardLayout)field(panel,"pages")).show(panel,"LIST");return null;});
        waitUi(()->((JLabel)field(panel,"lblCount")).getText().equals("Lỗi tải nhóm"));assertEquals(0,edt(()->model(panel,"groupModel").getRowCount()));
        edt(()->{capture(panel,"disconnected");return null;});
        AdminRuntime.disable();assertThrows(AdminRuntime.RemoteFailure.class,()->old.searchGroups("",null));
        // Explicit mock mode still works, using exactly the mock-only fixture.
        assertEquals("MOCK_ONLY must never appear",new AdminGroupBUS().searchGroups("",null).get(0).getGroup().getName());
    }
    @Test void newerFilterWinsWhileOldWorkerCompletes()throws Exception {
        runtime();CountDownLatch slowStarted=new CountDownLatch(1),releaseSlow=new CountDownLatch(1),newStarted=new CountDownLatch(1),releaseNew=new CountDownLatch(1);
        var routes=application.dispatcher().getClass().getDeclaredField("routes");routes.setAccessible(true);
        var route=((Map<?,?>)routes.get(application.dispatcher())).get(Commands.ADMIN_GROUP_LIST);
        var getter=route.getClass().getDeclaredMethod("handler");getter.setAccessible(true);RequestHandler original=(RequestHandler)getter.invoke(route);
        application.dispatcher().registerAdmin(Commands.ADMIN_GROUP_LIST,(ctx,req)->{
            String query=req.payload().has("query")?req.payload().get("query").getAsString():"";
            if(query.equals("slow")){slowStarted.countDown();assertTrue(releaseSlow.await(5,TimeUnit.SECONDS));}
            if(query.equals("DB_ONLY")){newStarted.countDown();assertTrue(releaseNew.await(5,TimeUnit.SECONDS));}
            return original.handle(ctx,req);
        });
        GroupListPanel panel=edt(()->{var p=new GroupListPanel();var f=new JFrame();f.setContentPane(p);f.setSize(1080,760);f.setVisible(true);return p;});
        try{
            waitUi(()->model(panel,"groupModel").getRowCount()==38);
            edt(()->{((JTextField)field(panel,"txtSearch")).setText("slow");invoke(panel,"loadGroups",new Class[]{});return null;});assertTrue(slowStarted.await(5,TimeUnit.SECONDS));
            edt(()->{((JTextField)field(panel,"txtSearch")).setText("DB_ONLY");invoke(panel,"loadGroups",new Class[]{});return null;});releaseSlow.countDown();assertTrue(newStarted.await(5,TimeUnit.SECONDS));
            Thread.sleep(150);assertEquals("Đang tải nhóm…",edt(()->((JLabel)field(panel,"lblCount")).getText()));assertEquals(0,edt(()->model(panel,"groupModel").getRowCount()));
            releaseNew.countDown();waitUi(()->model(panel,"groupModel").getRowCount()==1);assertEquals("DB_ONLY Đồ án",edt(()->model(panel,"groupModel").getValueAt(0,0)));
        }finally{releaseSlow.countDown();releaseNew.countDown();}
    }
    private static Object field(Object o,String name){try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new IllegalStateException(e);}}
    private static DefaultTableModel model(Object o,String name){return (DefaultTableModel)field(o,name);}
    private static void invoke(Object o,String name,Class<?>[] args,Object... values){try{var m=o.getClass().getDeclaredMethod(name,args);m.setAccessible(true);m.invoke(o,values);}catch(Exception e){throw new IllegalStateException(e);}}
    private static <T>T edt(Callable<T> work)throws Exception{var future=new FutureTask<T>(work);SwingUtilities.invokeAndWait(future);return future.get(2,TimeUnit.SECONDS);}
    private static void waitUi(BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(System.nanoTime()<end){if(edt(condition::getAsBoolean))return;Thread.sleep(30);}fail("A03 Swing timeout");}
    private static void capture(JPanel panel,String name){try{Path dir=Path.of("target/a03-ui");Files.createDirectories(dir);var image=new BufferedImage(panel.getWidth(),panel.getHeight(),BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();panel.printAll(g);g.dispose();javax.imageio.ImageIO.write(image,"png",dir.resolve(name+".png").toFile());}catch(Exception e){throw new IllegalStateException(e);}}
}
