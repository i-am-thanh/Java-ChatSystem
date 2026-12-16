package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.net.TlsContexts;
import vn.chat.server.app.ServerApp;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

/** Three production entry points, three independent JVMs; no mock database/relay. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(180)
class TwoUserAppChatTest extends PostgresTestSupport {
    @TempDir Path temporary;
    Path evidence,clientConfig;String classpath;Process server;
    private final List<String> results=new ArrayList<>();
    private static JsonObject command(String op,Object... pairs){JsonObject p=new JsonObject();p.addProperty("op",op);for(int i=0;i<pairs.length;i+=2){Object v=pairs[i+1];if(v instanceof Number n)p.addProperty((String)pairs[i],n);else if(v instanceof Boolean b)p.addProperty((String)pairs[i],b);else p.addProperty((String)pairs[i],v.toString());}return p;}
    private String java(){return Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();}
    private void launch()throws Exception {
        evidence=root.resolve("server/target/milestone5");Files.createDirectories(evidence);
        Set<String> paths=new LinkedHashSet<>();for(ClassLoader loader=ServerApp.class.getClassLoader();loader!=null;loader=loader.getParent())if(loader instanceof URLClassLoader urls)for(URL url:urls.getURLs())if(url.getProtocol().equals("file"))paths.add(Path.of(url.toURI()).toString());
        // AppClassLoader từ JDK 9 không còn là URLClassLoader; Surefire vẫn cung cấp classpath hệ thống.
        if(paths.isEmpty()){
            String system=System.getProperty("java.class.path","");
            if(!system.isBlank())paths.addAll(Arrays.asList(system.split(java.util.regex.Pattern.quote(File.pathSeparator))));
        }
        assertFalse(paths.isEmpty(),"Test launcher must expose runtime classpath");classpath=String.join(File.pathSeparator,paths);
        String password=UUID.randomUUID().toString();Path keys=temporary.resolve("server.p12"),trustFile=temporary.resolve("trust.p12");
        var builder=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"keytool.exe":"keytool").toString(),"-genkeypair","-alias","server","-keyalg","RSA","-storetype","PKCS12","-keystore",keys.toString(),"-storepass:env","TV2_TEST_TLS_PASSWORD","-dname","CN=localhost","-ext","SAN=dns:localhost","-validity","2","-noprompt");
        builder.environment().put("TV2_TEST_TLS_PASSWORD",password);Process keytool=builder.redirectErrorStream(true).redirectOutput(temporary.resolve("keytool.log").toFile()).start();if(!keytool.waitFor(15,TimeUnit.SECONDS)){keytool.destroyForcibly();fail("keytool timeout");}assertEquals(0,keytool.exitValue());
        var source=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(keys)){source.load(in,password.toCharArray());}var trust=KeyStore.getInstance("PKCS12");trust.load(null,password.toCharArray());trust.setCertificateEntry("server",source.getCertificate("server"));try(var out=Files.newOutputStream(trustFile)){trust.store(out,password.toCharArray());}
        int port;try(var free=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=free.getLocalPort();}
        Properties config=new Properties();config.setProperty("server.host","127.0.0.1");config.setProperty("server.port",Integer.toString(port));config.setProperty("tls.keystore",keys.toString());config.setProperty("tls.storePassword",password);config.setProperty("db.url",url);config.setProperty("db.username",System.getenv().getOrDefault("CHAT_TEST_DB_USER","postgres"));config.setProperty("db.password",System.getenv().getOrDefault("CHAT_TEST_DB_PASSWORD",""));Path serverFile=temporary.resolve("server.properties");try(var out=Files.newBufferedWriter(serverFile)){config.store(out,"Isolated test");}
        server=new ProcessBuilder(java(),"-Dfile.encoding=UTF-8","-cp",classpath,ServerApp.class.getName(),"--config="+serverFile).redirectErrorStream(true).redirectOutput(evidence.resolve("server.log").toFile()).start();
        var tls=TlsContexts.client(trustFile,password.toCharArray());long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);boolean ready=false;while(!ready&&System.nanoTime()<end&&server.isAlive()){try(var socket=tls.getSocketFactory().createSocket("localhost",port)){((javax.net.ssl.SSLSocket)socket).startHandshake();ready=true;}catch(IOException e){Thread.sleep(100);}}assertTrue(ready,()->read(evidence.resolve("server.log")));
        config=new Properties();config.setProperty("server.host","localhost");config.setProperty("server.port",Integer.toString(port));config.setProperty("tls.truststore",trustFile.toString());config.setProperty("tls.storePassword",password);clientConfig=temporary.resolve("client.properties");try(var out=Files.newBufferedWriter(clientConfig)){config.store(out,"Real UserApps test");}
    }
    private final class Gui implements AutoCloseable {
        final Process process;final Writer input;final BlockingQueue<JsonObject> replies=new LinkedBlockingQueue<>();final String label;
        Gui(String label)throws Exception{this.label=label;process=new ProcessBuilder(java(),"-Dfile.encoding=UTF-8","-cp",classpath,UserAppProbe.class.getName(),"--config="+clientConfig).redirectError(evidence.resolve(label+"-stderr.log").toFile()).start();input=new OutputStreamWriter(process.getOutputStream(),StandardCharsets.UTF_8);Thread reader=new Thread(()->{try(var in=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8));var log=Files.newBufferedWriter(evidence.resolve(label+".log"))){for(String line;(line=in.readLine())!=null;){log.write(line);log.newLine();log.flush();if(line.startsWith("@@GUI@@"))replies.add(JsonParser.parseString(line.substring(7)).getAsJsonObject());}}catch(IOException ignored){}});reader.setDaemon(true);reader.start();}
        JsonObject raw(JsonObject command)throws Exception{input.write(command+"\n");input.flush();JsonObject result=replies.poll(8,TimeUnit.SECONDS);assertNotNull(result,()->label+" stalled: "+read(evidence.resolve(label+"-stderr.log")));return result;}
        JsonObject act(String op,Object... pairs)throws Exception{var r=raw(command(op,pairs));assertTrue(r.get("ok").getAsBoolean(),r::toString);return r;}
        JsonObject await(Predicate<JsonObject> condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);JsonObject latest=null;while(System.nanoTime()<end){latest=act("snapshot");if(condition.test(latest))return latest;Thread.sleep(80);}fail(label+" UI timeout: "+latest+" stderr="+read(evidence.resolve(label+"-stderr.log")));return null;}
        void click(String text)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);JsonObject r=null;while(System.nanoTime()<end){r=raw(command("click","text",text));if(r.get("ok").getAsBoolean())return;Thread.sleep(80);}fail("Button "+text+": "+r);}
        void capture(String name)throws Exception{act("capture","path",evidence.resolve(name+".png").toString());}
        public void close()throws Exception{input.close();if(!process.waitFor(5,TimeUnit.SECONDS)){process.destroy();if(!process.waitFor(3,TimeUnit.SECONDS))process.destroyForcibly();}}
    }
    private static boolean has(JsonObject r,String text){return r.has("messages")&&r.getAsJsonArray("messages").asList().stream().anyMatch(e->e.getAsJsonObject().get("content").getAsString().equals(text));}
    private static boolean status(JsonObject r,String text,String status){return r.has("messages")&&r.getAsJsonArray("messages").asList().stream().anyMatch(e->e.getAsJsonObject().get("content").getAsString().equals(text)&&e.getAsJsonObject().getAsJsonArray("receipts").asList().stream().anyMatch(v->v.getAsString().equals(status)));}
    private static String read(Path file){try{return Files.readString(file);}catch(IOException e){return e.toString();}}
    private void pass(String scenario)throws IOException{results.add("PASS "+scenario);Files.write(evidence.resolve("results.txt"),results,StandardCharsets.UTF_8);System.out.println("PASS "+scenario);}
    @Test void chatRelationshipActionsAcrossTwoRealUserApps()throws Exception {
        PostgresMessageSendTest.sql("DELETE FROM conversations");
        try{launch();try(Gui a=new Gui("social-A");Gui b=new Gui("social-B")){
            a.act("login","username","nguyenvana");b.act("login","username","tranthib");a.await(r->r.get("main").getAsBoolean());b.await(r->r.get("main").getAsBoolean());
            a.act("open","target",3);long conversation=a.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("composerEnabled").getAsBoolean()).get("selected").getAsLong();
            a.act("emoji");a.await(r->r.get("emojiPopup").getAsBoolean());a.act("captureEmoji","path",evidence.resolve("emoji-picker.png").toString());a.click("😊");a.await(r->r.get("composerText").getAsString().equals("😊"));
            a.act("emoji");a.await(r->r.get("emojiPopup").getAsBoolean());a.act("emojiFilter","group",1,"query","");a.click("😊");a.await(r->r.get("composerText").getAsString().equals("😊😊"));
            a.act("emoji");a.await(r->r.get("emojiPopup").getAsBoolean());a.act("emojiFilter","group",0,"query","smile");a.click("😄");a.await(r->r.get("composerText").getAsString().equals("😊😊😄"));
            a.act("send","text","Emoji catalogue 😊 ❤️ 👨‍👩‍👧‍👦");
            b.act("open","target",2);b.await(r->has(r,"Emoji catalogue 😊 ❤️ 👨‍👩‍👧‍👦"));
            a.capture("colored-message-A");b.capture("colored-message-B");
            var narrow=a.act("resizeConversationList","width",280);assertEquals(280,narrow.get("width").getAsInt());assertTrue(narrow.get("chatWidth").getAsInt()>=340);
            var wide=a.act("resizeConversationList","width",420);assertEquals(420,wide.get("width").getAsInt());assertEquals(conversation,a.act("snapshot").get("selected").getAsLong());
            String longPreview="Đây là một tin nhắn rất dài để kiểm tra phần xem trước chỉ có một dòng và dấu ba chấm, kể cả khi thu hẹp danh sách hội thoại 😊 👨‍👩‍👧‍👦";a.act("send","text",longPreview);b.await(r->has(r,longPreview));a.act("resizeConversationList","width",280);a.capture("preview-single-line");a.act("resizeConversationList","width",420);
            a.act("resizeConversationList","width",280);a.act("search");var searchSize=a.act("resizeSearch","width",360);assertEquals(360,searchSize.get("width").getAsInt());assertTrue(searchSize.get("searchWidth").getAsInt()>=260);a.act("resizeSearch","width",420);a.capture("chat-search-divider");a.act("closeSearch");assertEquals(conversation,a.act("snapshot").get("selected").getAsLong());
            int step=0;for(String command:List.of("FRIEND_REMOVE","BLOCK","BLOCK")){
                if(step==2)a.act("press","name","chatUnblock");else{a.act("press","name","chatConversationMore");a.click(step==0?"Hủy kết bạn":"Chặn");}a.click("OK");a.click("OK");
                a.await(r->!r.get("composerEnabled").getAsBoolean());b.await(r->!r.get("composerEnabled").getAsBoolean());
                assertEquals("FORBIDDEN",b.act("apiSend","conversation",conversation).get("code").getAsString());
                long expected=step++==1?1:0;assertEquals(expected,PostgresMessageSendTest.scalar("SELECT count(*) FROM blocks WHERE blocker_id=2 AND blocked_id=3"));
                final boolean ownBlocked=expected==1;a.await(r->r.get("lockedNotice").getAsBoolean()&&r.get("unblockVisible").getAsBoolean()==ownBlocked);b.await(r->r.get("lockedNotice").getAsBoolean()&&!r.get("unblockVisible").getAsBoolean());
                if(ownBlocked){a.capture("blocked-footer-A");b.capture("blocked-footer-B");}
                assertEquals(0,PostgresMessageSendTest.scalar("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=3"));
                assertTrue(has(a.act("snapshot"),"Emoji catalogue 😊 ❤️ 👨‍👩‍👧‍👦"));assertTrue(has(b.act("snapshot"),"Emoji catalogue 😊 ❤️ 👨‍👩‍👧‍👦"));
                pass("chat action "+command+"; both composers disabled, history preserved, blocks="+expected);
            }
            assertEquals(0,PostgresMessageSendTest.scalar("SELECT count(*) FROM blocks WHERE blocker_id=2 AND blocked_id=3"));
            var security=a.act("securityCheck");assertTrue(security.get("fits").getAsBoolean());assertFalse(security.get("decorated").getAsBoolean());assertTrue(security.get("closed").getAsBoolean());assertTrue(security.get("moves").getAsBoolean());
        }}finally{if(server!=null&&server.isAlive()){server.destroy();server.waitFor(6,TimeUnit.SECONDS);}}
    }
    @Test void realUserAppsChatHistoryGroupsAndDisconnect()throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());PostgresMessageSendTest.sql("DELETE FROM conversations");
        try{launch();try(Gui a=new Gui("A")){
            Thread.sleep(800);a.act("login","username","nguyenvana");a.await(r->r.get("main").getAsBoolean());
            try(Gui b=new Gui("B-online")){
                Thread.sleep(800);b.act("login","username","tranthib");b.await(r->r.get("main").getAsBoolean());a.act("open","target",3);long conversation=a.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("composerEnabled").getAsBoolean()).get("selected").getAsLong();b.act("open","target",2);b.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("composerEnabled").getAsBoolean());
                a.act("send","text","Online qua hai UserApp thật 😀");b.await(r->has(r,"Online qua hai UserApp thật 😀"));b.act("focus");a.await(r->status(r,"Online qua hai UserApp thật 😀","READ"));a.capture("online-A");b.capture("online-B");pass("online: A GUI send -> B GUI render; sender displays READ; ServerConnection correlates UUID response");
            }
            PostgresDeliveryTest.await(()->{try{return PostgresMessageSendTest.scalar("SELECT count(*) FROM users WHERE id=3 AND is_online")==0;}catch(Exception e){throw new IllegalStateException(e);}});
            a.act("focus");a.act("send","text","Offline tự đồng bộ sau LOGIN");a.await(r->status(r,"Offline tự đồng bộ sau LOGIN","SENT"));
            try(Gui b=new Gui("B-relogin")){
                Thread.sleep(800);b.act("login","username","tranthib");b.await(r->r.get("main").getAsBoolean()&&r.get("inbox").getAsInt()>=1);a.await(r->status(r,"Offline tự đồng bộ sau LOGIN","DELIVERED"));assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts r JOIN messages m ON m.id=r.message_id WHERE m.content='Offline tự đồng bộ sau LOGIN' AND r.delivered_at IS NOT NULL AND r.read_at IS NULL"));b.capture("offline-before-open");
                b.act("open","target",2);b.await(r->has(r,"Offline tự đồng bộ sau LOGIN"));b.act("focus");a.await(r->status(r,"Offline tự đồng bộ sau LOGIN","READ"));pass("offline: B LOGIN with no open chat -> auto delivered; open/visible -> READ on A");
                long conversation=a.act("snapshot").get("selected").getAsLong();a.act("burst","conversation",conversation);b.act("open","target",7);b.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("selected").getAsLong()!=conversation&&r.get("composerEnabled").getAsBoolean());b.act("open","target",2);b.act("focus");b.await(r->r.has("older")&&r.get("older").getAsBoolean()&&r.getAsJsonArray("messages").size()>=20);b.act("older");b.await(r->r.getAsJsonArray("messages").size()==27);b.capture("history-page2");pass("history: 27 real stored messages, stable next page, no duplicate messageId");
                int listeners=b.act("snapshot").get("listeners").getAsInt();for(int i=0;i<3;i++)b.act("cycle");assertEquals(listeners,b.act("snapshot").get("listeners").getAsInt());pass("listener lifecycle: three detach/attach cycles keep one packet subscription; EDT stays responsive");
                a.act("create");a.act("candidate","username","tranthib");a.click("Chọn");a.act("createSubmit");long group=a.await(r->r.has("group")&&!r.get("group").isJsonNull()&&r.has("members")&&r.get("members").getAsInt()==2).get("group").getAsLong();
                b.act("manage","group",group);b.await(r->r.has("members")&&r.get("members").getAsInt()==2);assertEquals("FORBIDDEN",b.act("apiRename","group",group).get("code").getAsString());
                a.act("addDialog");a.act("candidate","username","lequangc","adding",true);a.click("Thêm");a.await(r->r.has("members")&&r.get("members").getAsInt()==3);
                a.act("assignDialog","target",3);a.click("Gán admin");a.await(r->r.has("adminCount")&&r.get("adminCount").getAsInt()==2);b.await(r->r.has("admin")&&r.get("admin").getAsBoolean());a.capture("group-admin");
                a.act("select","conversation",group);b.act("select","conversation",group);a.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("composerEnabled").getAsBoolean()&&r.get("selected").getAsLong()==group);b.await(r->r.has("selected")&&!r.get("selected").isJsonNull()&&r.get("composerEnabled").getAsBoolean()&&r.get("selected").getAsLong()==group);a.act("send","text","Tin nhóm PostgreSQL");b.await(r->has(r,"Tin nhóm PostgreSQL"));a.await(r->r.getAsJsonArray("messages").asList().stream().anyMatch(e->e.getAsJsonObject().get("content").getAsString().equals("Tin nhóm PostgreSQL")&&e.getAsJsonObject().getAsJsonArray("receipts").size()==2));b.capture("group-message");pass("groups: create/get/add via GUI; MEMBER forged rename FORBIDDEN; assign admin event refreshes B; group send renders B");
                server.destroy();assertTrue(server.waitFor(6,TimeUnit.SECONDS));b.await(r->r.getAsJsonArray("dialogs").toString().contains("Kết nối")||(r.has("error")&&!r.get("error").getAsString().isEmpty()));b.capture("disconnected");pass("disconnect: GUI reports connection loss; no mock fallback");
            }
        }}finally{if(server!=null&&server.isAlive()){server.destroy();if(!server.waitFor(5,TimeUnit.SECONDS))server.destroyForcibly();}}
    }
}
