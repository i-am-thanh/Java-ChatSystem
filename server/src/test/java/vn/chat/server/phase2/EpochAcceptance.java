package vn.chat.server.phase2;

import com.google.gson.*;
import vn.chat.common.crypto.EpochCrypto;
import vn.chat.common.net.*;
import vn.chat.user.e2ee.*;
import vn.chat.user.net.ClientRuntime;
import javax.swing.SwingUtilities;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Explicit opt-in acceptance runner. No seeds, shared DB, mock, or automatic migration. */
public final class EpochAcceptance {
    static final Gson JSON=new Gson();
    static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    static JsonObject object(Object... values){JsonObject j=new JsonObject();for(int i=0;i<values.length;i+=2){String k=(String)values[i];Object v=values[i+1];if(v instanceof JsonElement e)j.add(k,e);else if(v instanceof Number n)j.addProperty(k,n);else if(v instanceof Boolean b)j.addProperty(k,b);else j.addProperty(k,String.valueOf(v));}return j;}
    static JsonObject call(ServerConnection c,String command,JsonObject p)throws Exception{var r=c.request(command,p).get(12,TimeUnit.SECONDS);if(!r.successful())throw new IllegalStateException(r.error().code());return r.payload();}
    static String java(){return Path.of(System.getProperty("java.home"),"bin","java.exe").toString();}
    static void worker(String[] args)throws Exception{
        Properties p=new Properties();try(var in=Files.newInputStream(Path.of(args[1]))){p.load(in);}
        var tls=TlsContexts.client(Path.of(p.getProperty("tls.truststore")),System.getenv("E2EE_TLS_PASSWORD").toCharArray());
        Path vaultPath=Path.of(args[2]);long user=Long.parseLong(args[3]);
        try(var connection=ServerConnection.connect(tls,"localhost",Integer.parseInt(p.getProperty("server.port"))).get(8,TimeUnit.SECONDS)){
            call(connection,"LOGIN",object("username",args[4],"password",System.getenv("E2EE_LOGIN_PASSWORD")));
            var localVault=LocalKeyVault.open(vaultPath,System.getenv("E2EE_VAULT_PASSWORD").toCharArray(),user,!Files.exists(vaultPath));
            try(var client=new EpochClient(localVault,(cmd,payload)->call(connection,cmd,payload))){
                var received=new CopyOnWriteArrayList<JsonObject>();client.register();client.start(connection,received::add);
                System.out.println(object("ready",true,"pid",ProcessHandle.current().pid(),"runtime",System.getProperty("java.version"),"device",client.device()));
                var input=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
                for(String line;(line=input.readLine())!=null;){try{
                    var q=JsonParser.parseString(line).getAsJsonObject();String op=q.get("op").getAsString();JsonObject result;
                    switch(op){
                        case "TRUST_STATE" -> result=object("state",client.trustStatus(q.get("user").getAsLong()).name());
                        case "TRUST" -> {client.verifyDevice(q.get("user").getAsLong(),q.get("fingerprint").getAsString());result=object("ok",true);}
                        case "CREATE" -> {List<Long> users=new ArrayList<>();q.getAsJsonArray("users").forEach(v->users.add(v.getAsLong()));result=client.create("Acceptance group",users);}
                        case "SEND" -> result=client.send(q.get("group").getAsString(),q.get("text").getAsString());
                        case "PREPARE" -> result=client.prepare(q.get("group").getAsString(),q.get("text").getAsString());
                        case "LOCAL_LIMIT" -> {
                            String group=q.get("group").getAsString();long epoch=client.fetch(group,0).getAsJsonObject("manifest").get("epoch").getAsLong();String slot=group+":"+epoch;
                            long sent=localVault.snapshot().getAsJsonObject("epochs").getAsJsonObject(slot).get("sent").getAsLong();int pending=client.pendingOperations().size();boolean blocked=false;
                            localVault.update(s->s.getAsJsonObject("epochs").getAsJsonObject(slot).addProperty("sent",100000));
                            try{client.prepare(group,"must-not-be-sent");}catch(IllegalStateException expected){blocked=expected.getMessage().contains("exhausted epoch");}
                            finally{localVault.update(s->s.getAsJsonObject("epochs").getAsJsonObject(slot).addProperty("sent",sent));}
                            require(blocked&&pending==client.pendingOperations().size(),"Local exhausted epoch blocks before creating an outbox message");result=object("blocked",true);
                        }
                        case "SEND_PREPARED" -> result=client.sendPrepared(q.get("id").getAsString());
                        case "ACCEPT" -> result=object("text",client.accept(q.getAsJsonObject("message")));
                        case "TRY_OLD_KEYS" -> {
                            // Adversarial removed client: bypass server authorization and try every retained AES key.
                            JsonObject cipher=JsonParser.parseString(q.getAsJsonObject("message").get("content").getAsString().substring(EpochCrypto.PREFIX.length())).getAsJsonObject();boolean decrypted=false;
                            for(var entry:localVault.snapshot().getAsJsonObject("epochs").entrySet()){
                                byte[] retained=EpochCrypto.decode(entry.getValue().getAsJsonObject().get("key").getAsString());
                                try{EpochCrypto.aes(javax.crypto.Cipher.DECRYPT_MODE,retained,EpochCrypto.decode(cipher.get("nonce").getAsString()),EpochCrypto.header(cipher),EpochCrypto.decode(cipher.get("ciphertext").getAsString()));decrypted=true;}
                                catch(GeneralSecurityException expected){}finally{Arrays.fill(retained,(byte)0);}
                            }result=object("decrypted",decrypted);
                        }
                        case "ROTATE" -> result=client.rotate(q.get("group").getAsString(),q.get("action").getAsString(),q.get("target").getAsLong());
                        case "PREPARE_ROTATION" -> result=client.prepareRotation(q.get("group").getAsString(),q.get("action").getAsString(),q.get("target").getAsLong());
                        case "FETCH" -> {result=client.fetch(q.get("group").getAsString(),q.has("epoch")?q.get("epoch").getAsLong():0);client.install(result.getAsJsonObject("manifest"));}
                        case "SYNC" -> {client.sync(received::add);SwingUtilities.invokeAndWait(()->{});JsonArray a=new JsonArray();received.forEach(a::add);result=object("messages",a);}
                        case "RAW" -> result=call(connection,q.get("command").getAsString(),q.getAsJsonObject("payload"));
                        case "CONCURRENT" -> {
                            try(var second=ServerConnection.connect(tls,"localhost",Integer.parseInt(p.getProperty("server.port"))).get(8,TimeUnit.SECONDS)){
                                call(second,"LOGIN",object("username",args[4],"password",System.getenv("E2EE_LOGIN_PASSWORD")));
                                String cmd=q.get("command").getAsString();JsonObject payload=q.getAsJsonObject("payload");
                                var first=connection.request(cmd,payload);var next=second.request(cmd,payload);
                                var r1=first.get(10,TimeUnit.SECONDS);var r2=next.get(10,TimeUnit.SECONDS);
                                require(r1.successful()&&r2.successful(),"Concurrent requests rejected");require(r1.payload().equals(r2.payload()),"Concurrent idempotent responses differ");result=r1.payload();
                            }
                        }
                        case "STOREFAIL" -> {
                            // Failure injection only into this run's private encrypted fixture file.
                            Path backup=vaultPath.resolveSibling(vaultPath.getFileName()+".bak");Files.move(vaultPath,backup);Files.createDirectory(vaultPath);
                            try{client.prepare(q.get("group").getAsString(),"must-not-leave-client");throw new AssertionError("Save unexpectedly succeeded");}
                            catch(Exception expected){result=object("saveFailed",true);}
                            finally{Files.delete(vaultPath);Files.move(backup,vaultPath);}
                        }
                        case "STOP" -> {System.out.println(object("ok",true));return;}
                        default -> throw new IllegalArgumentException("Unknown operation");
                    }
                    System.out.println(object("ok",true,"result",result));
                }catch(Exception e){System.out.println(object("ok",false,"error",e instanceof GeneralSecurityException?"CRYPTO_ERROR":e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}}
            }
        }
    }
    static final class Peer implements AutoCloseable{
        final Process process;final PrintWriter input;final BufferedReader output;final JsonObject ready;
        Peer(Path jar,Path config,Path vault,long id,String username,Map<String,String> secrets)throws Exception{
            var pb=new ProcessBuilder(java(),"-jar",jar.toString(),"worker",config.toString(),vault.toString(),Long.toString(id),username);pb.environment().putAll(secrets);pb.redirectError(config.getParent().resolve(username+"-stderr.log").toFile());process=pb.start();
            input=new PrintWriter(new OutputStreamWriter(process.getOutputStream(),StandardCharsets.UTF_8),true);output=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8));ready=read();require(ready.get("ready").getAsBoolean(),"Worker startup");require(ready.get("runtime").getAsString().startsWith("17."),"Worker must run Java 17");
        }
        JsonObject read()throws Exception{var executor=Executors.newSingleThreadExecutor();try{String line=executor.submit(output::readLine).get(25,TimeUnit.SECONDS);if(line==null)throw new IOException("Worker exited (see isolated stderr)");return JsonParser.parseString(line).getAsJsonObject();}finally{executor.shutdownNow();}}
        JsonObject raw(JsonObject command)throws Exception{input.println(command);return read();}
        JsonObject ok(JsonObject command)throws Exception{JsonObject r=raw(command);require(r.get("ok").getAsBoolean(),"Worker operation "+command.get("op")+" failed: "+r.get("error"));return r.getAsJsonObject("result");}
        public void close()throws Exception{if(process.isAlive()){input.println(object("op","STOP"));if(!process.waitFor(8,TimeUnit.SECONDS))process.destroyForcibly().waitFor();}input.close();output.close();}
    }
    static Connection db()throws SQLException{
        String url=System.getenv("E2EE_DB_URL");if(!"jdbc:postgresql://127.0.0.1:55433/chatme_e2ee_test".equals(url))throw new IllegalStateException("Only dedicated loopback acceptance DB allowed");
        return DriverManager.getConnection(url,"postgres",System.getenv("E2EE_DB_PASSWORD"));
    }
    static long scalar(String sql,Object... args)throws SQLException{try(var c=db();var s=c.prepareStatement(sql)){for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);try(var r=s.executeQuery()){r.next();return r.getLong(1);}}}
    static void pass(String text){System.out.println("PASS "+text);}
    static void trust(Peer peer,Peer other)throws Exception{var d=other.ready.getAsJsonObject("device");peer.ok(object("op","TRUST","user",d.get("userId").getAsLong(),"fingerprint",EpochCrypto.fingerprint(d)));}
    static void epochLimit(Peer peer,String group,long conversation)throws Exception{
        peer.ok(object("op","LOCAL_LIMIT","group",group));
        JsonObject cipher=peer.ok(object("op","PREPARE","group",group,"text","boundary-after-cleanup"));long epoch=cipher.get("epoch").getAsLong();
        long count=scalar("SELECT count(*) FROM e2ee_messages WHERE group_id=?::uuid AND epoch=?",group,epoch);
        String fixture="E2EE1:limit-fixture-"+UUID.randomUUID();
        try{
            // Synthetic rows ONLY in db()'s dedicated local DB, without deliverable receipts.
            try(var c=db();var s=c.prepareStatement("WITH filler AS (INSERT INTO messages(conversation_id,sender_id,content) SELECT ?,?,? FROM generate_series(1,?) RETURNING id) INSERT INTO e2ee_messages(message_id,group_id,epoch,message_db_id,cipher) SELECT gen_random_uuid(),?::uuid,?,id,'{}'::jsonb FROM filler")){
                s.setLong(1,conversation);s.setLong(2,cipher.get("senderId").getAsLong());s.setString(3,fixture);s.setInt(4,Math.toIntExact(100000-count));s.setString(5,group);s.setLong(6,epoch);s.executeUpdate();
            }
            require(scalar("SELECT count(*) FROM e2ee_messages WHERE group_id=?::uuid AND epoch=?",group,epoch)==100000,"Actual 100000-row epoch boundary");
            JsonObject rejected=peer.raw(object("op","RAW","command","E2EE_MESSAGE_SEND","payload",object("cipher",cipher)));
            require(!rejected.get("ok").getAsBoolean()&&rejected.get("error").getAsString().equals("EPOCH_CONFLICT"),"Server blocks exhausted epoch");
            require(scalar("SELECT count(*) FROM e2ee_messages WHERE message_id=?::uuid",cipher.get("messageId").getAsString())==0,"Rejected message was not committed");
        }finally{try(var c=db();var s=c.prepareStatement("DELETE FROM messages WHERE conversation_id=? AND content=?")){s.setLong(1,conversation);s.setString(2,fixture);s.executeUpdate();}}
        peer.ok(object("op","SEND_PREPARED","id",cipher.get("messageId").getAsString()));
        pass("100000/epoch: client and server reject safely, no new committed message/plaintext fallback; synthetic fixture removed");
    }
    static void controller(Path serverJar,Path clientJar,Path directory)throws Exception{
        require(System.getProperty("java.version").startsWith("17."),"Controller must run on Java 17");Files.createDirectories(directory);
        String loginPass=UUID.randomUUID().toString(),vaultPass=UUID.randomUUID().toString(),tlsPass=UUID.randomUUID().toString();
        var secrets=Map.of("E2EE_LOGIN_PASSWORD",loginPass,"E2EE_VAULT_PASSWORD",vaultPass,"E2EE_TLS_PASSWORD",tlsPass);
        long[] ids=new long[3];String suffix=UUID.randomUUID().toString().substring(0,8);String[] names={"epoch_a_"+suffix,"epoch_b_"+suffix,"epoch_c_"+suffix};
        try(var c=db()) {for(int i=0;i<3;i++)try(var s=c.prepareStatement("INSERT INTO users(username,password_hash,full_name,email) VALUES (?,crypt(?,gen_salt('bf',4)),?,?) RETURNING id")){s.setString(1,names[i]);s.setString(2,loginPass);s.setString(3,"Epoch fixture "+i);s.setString(4,names[i]+"@example.invalid");try(var r=s.executeQuery()){r.next();ids[i]=r.getLong(1);}}}
        Path keys=directory.resolve("tls.p12"),trust=directory.resolve("trust.p12"),config=directory.resolve("server.properties");
        var kp=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","keytool.exe").toString(),"-genkeypair","-alias","server","-keyalg","RSA","-keysize","2048","-storetype","PKCS12","-keystore",keys.toString(),"-storepass:env","E2EE_TLS_PASSWORD","-dname","CN=localhost","-ext","SAN=dns:localhost","-validity","2","-noprompt");kp.environment().putAll(secrets);Process generated=kp.redirectErrorStream(true).redirectOutput(directory.resolve("keytool.log").toFile()).start();require(generated.waitFor(30,TimeUnit.SECONDS)&&generated.exitValue()==0,"TLS keytool");
        KeyStore store=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(keys)){store.load(in,tlsPass.toCharArray());}KeyStore ts=KeyStore.getInstance("PKCS12");ts.load(null,tlsPass.toCharArray());ts.setCertificateEntry("server",store.getCertificate("server"));try(var out=Files.newOutputStream(trust)){ts.store(out,tlsPass.toCharArray());}
        int port;try(var socket=new java.net.ServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"))){port=socket.getLocalPort();}
        Properties cfg=new Properties();cfg.setProperty("server.host","127.0.0.1");cfg.setProperty("server.port",Integer.toString(port));cfg.setProperty("tls.keystore",keys.toString());cfg.setProperty("tls.truststore",trust.toString());cfg.setProperty("tls.storePassword",tlsPass);cfg.setProperty("db.url",System.getenv("E2EE_DB_URL"));cfg.setProperty("db.username","postgres");cfg.setProperty("db.password",System.getenv("E2EE_DB_PASSWORD"));cfg.setProperty("db.showSql","false");cfg.setProperty("e2ee.server.enabled","true");cfg.setProperty("e2ee.server.id","acceptance-"+directory.getFileName());cfg.setProperty("e2ee.gui.enabled",Boolean.toString(Boolean.getBoolean("chat.e2ee.guiAcceptance")));try(var out=Files.newOutputStream(config)){cfg.store(out,"ISOLATED ACCEPTANCE DATABASE ONLY");}
        var sp=new ProcessBuilder(java(),"-jar",serverJar.toString(),"--config="+config);sp.environment().keySet().removeIf(k->k.startsWith("CHAT_"));Path serverLog=directory.resolve("server.log");Process server=sp.redirectErrorStream(true).redirectOutput(serverLog.toFile()).start();
        Peer a=null,b=null,c=null;
        try{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);while(!Files.readString(serverLog).contains("listening on")&&server.isAlive()&&System.nanoTime()<deadline)Thread.sleep(100);require(server.isAlive()&&Files.readString(serverLog).contains("listening on"),"Real ServerApp startup");
            if(Boolean.getBoolean("chat.e2ee.retryGui")){EpochGuiRetryAcceptance.run(clientJar,config,directory,ids,names,secrets);return;}
            if(Boolean.getBoolean("chat.e2ee.guiAcceptance")){EpochGuiAcceptance.run(clientJar,config,directory,ids,names,secrets,serverLog);return;}
            // Legacy flag alone must not enable the E2EE badge in the actual A03 DTO adapter.
            long legacy;String legacyName="legacy-"+suffix,adminName="epoch_admin_"+suffix;
            try(var dbc=db()){
                try(var s=dbc.prepareStatement("INSERT INTO users(username,password_hash,full_name,email,role) VALUES (?,crypt(?,gen_salt('bf',4)),'Epoch admin fixture',?,'ADMIN')")){s.setString(1,adminName);s.setString(2,loginPass);s.setString(3,adminName+"@example.invalid");s.executeUpdate();}
                try(var s=dbc.prepareStatement("INSERT INTO conversations(name,type,is_encrypted) VALUES (?,'GROUP',true) RETURNING id")){s.setString(1,legacyName);try(var r=s.executeQuery()){r.next();legacy=r.getLong(1);}}
                try(var s=dbc.prepareStatement("INSERT INTO conversation_members(conversation_id,user_id,role) VALUES (?,?,'ADMIN'),(?,?,'MEMBER')")){s.setLong(1,legacy);s.setLong(2,ids[0]);s.setLong(3,legacy);s.setLong(4,ids[1]);s.executeUpdate();}
                try(var s=dbc.prepareStatement("INSERT INTO messages(conversation_id,sender_id,content) VALUES (?,?,'legacy fixture plaintext')")){s.setLong(1,legacy);s.setLong(2,ids[0]);s.executeUpdate();}
            }
            vn.chat.admin.net.AdminRuntime.enable(TlsContexts.client(trust,tlsPass.toCharArray()),"localhost",port);
            try{vn.chat.admin.net.AdminRuntime.login(adminName,loginPass);var summaries=new vn.chat.admin.dao.AdminGroupDAO().searchRemote(legacyName,vn.chat.admin.bus.AdminGroupBUS.GroupSort.CREATED_NEWEST);require(summaries.size()==1&&!summaries.get(0).getGroup().isEncrypted(),"A03 legacy metadata cannot show E2EE enabled");}
            finally{vn.chat.admin.net.AdminRuntime.disable();}
            require(scalar("SELECT count(*) FROM conversations WHERE id=? AND is_encrypted",legacy)==1,"Legacy DB flag is preserved, not relabeled");pass("LEGACY_PLAINTEXT remains unchanged in DB and is not labeled E2EE by the real A03 adapter");
            Path av=directory.resolve("a.vault"),bv=directory.resolve("b.vault"),cv=directory.resolve("c.vault");
            a=new Peer(clientJar,config,av,ids[0],names[0],secrets);b=new Peer(clientJar,config,bv,ids[1],names[1],secrets);
            JsonObject badLeave=a.raw(object("op","RAW","command","E2EE_GROUP_LEAVE","payload",new JsonObject()));require(!badLeave.get("ok").getAsBoolean()&&badLeave.get("error").getAsString().equals("INVALID_REQUEST"),"Malformed leave payload has a bounded protocol error");
            JsonArray members=new JsonArray();members.add(ids[1]);JsonObject created=a.ok(object("op","CREATE","users",members));String group=created.getAsJsonObject("manifest").get("groupId").getAsString();long conversation=created.get("conversationId").getAsLong();
            b.ok(object("op","FETCH","group",group));require(a.ok(object("op","TRUST_STATE","user",ids[1])).get("state").getAsString().equals("TOFU"),"First-use peer pin is TOFU, not manually verified");String first="private-"+UUID.randomUUID();JsonObject firstMessage=a.ok(object("op","SEND","group",group,"text",first)).getAsJsonObject("message");require(b.ok(object("op","ACCEPT","message",firstMessage)).get("text").getAsString().equals(first),"Online plaintext equality");
            require(scalar("SELECT count(*) FROM messages WHERE conversation_id=? AND content LIKE ?",conversation,"%"+first+"%")==0,"No DB plaintext");require(!Files.readString(serverLog).contains(first),"No server log plaintext");require(b.ok(object("op","TRUST_STATE","user",ids[0])).get("state").getAsString().equals("TOFU"),"Receiver automatically pins first sender");pass("1 real ServerApp + PostgreSQL + independent Java17 clients: TOFU without fingerprint entry; ciphertext exchange; no plaintext in DB/server log");
            JsonObject durablePending=a.ok(object("op","PREPARE","group",group,"text","outbox-survives-restart"));
            a.close();b.close();a=null;b=null;
            a=new Peer(clientJar,config,av,ids[0],names[0],secrets);b=new Peer(clientJar,config,bv,ids[1],names[1],secrets);
            JsonObject resumed=a.ok(object("op","SEND_PREPARED","id",durablePending.get("messageId").getAsString())).getAsJsonObject("message");
            require(b.ok(object("op","ACCEPT","message",resumed)).get("text").getAsString().equals("outbox-survives-restart"),"Durable exact ciphertext outbox survives process restart");
            require(b.ok(object("op","ACCEPT","message",firstMessage)).get("text").getAsString().equals(first),"Read old ciphertext after restart");
            JsonObject response=b.ok(object("op","SEND","group",group,"text","after-restart"));require(a.ok(object("op","ACCEPT","message",response.getAsJsonObject("message"))).get("text").getAsString().equals("after-restart"),"Continue after restart");pass("2 both client processes exited/restarted: old history and bidirectional send work from encrypted vaults");
            c=new Peer(clientJar,config,cv,ids[2],names[2],secrets);a.ok(object("op","ROTATE","group",group,"action","ADD","target",ids[2]));c.ok(object("op","FETCH","group",group));
            require(!c.raw(object("op","ACCEPT","message",firstMessage)).get("ok").getAsBoolean(),"New C cannot read old epoch");JsonObject addedMessage=a.ok(object("op","SEND","group",group,"text","epoch-two")).getAsJsonObject("message");require(c.ok(object("op","ACCEPT","message",addedMessage)).get("text").getAsString().equals("epoch-two"),"C reads granted epoch");
            JsonObject removal=a.ok(object("op","PREPARE_ROTATION","group",group,"action","REMOVE","target",ids[2]));
            a.ok(object("op","CONCURRENT","command","E2EE_GROUP_ROTATE","payload",object("manifest",removal)));
            require(scalar("SELECT count(*) FROM e2ee_epochs WHERE group_id=?::uuid AND epoch=3",group)==1,"Concurrent rotation creates one epoch");
            JsonObject removedMessage=a.ok(object("op","SEND","group",group,"text","epoch-three")).getAsJsonObject("message");require(!c.raw(object("op","ACCEPT","message",removedMessage)).get("ok").getAsBoolean(),"Removed C rejected");
            require(!c.ok(object("op","TRY_OLD_KEYS","message",removedMessage)).get("decrypted").getAsBoolean(),"Removed C cannot decrypt even when bypassing server checks and using retained keys");
            a.close();b.close();a=null;b=null;a=new Peer(clientJar,config,av,ids[0],names[0],secrets);b=new Peer(clientJar,config,bv,ids[1],names[1],secrets);require(b.ok(object("op","ACCEPT","message",removedMessage)).get("text").getAsString().equals("epoch-three"),"Rotation survives restart");pass("3 ADD/REMOVE rotates epochs, new member cannot read earlier epoch, removal and restart preserve authorization");
            epochLimit(a,group,conversation);
            b.close();b=null;JsonObject offline=a.ok(object("op","SEND","group",group,"text","offline-backlog")).getAsJsonObject("message");require(scalar("SELECT count(*) FROM message_receipts WHERE message_id=? AND delivered_at IS NULL",offline.get("id").getAsLong())==1,"No socket delivery ACK");b=new Peer(clientJar,config,bv,ids[1],names[1],secrets);JsonObject synced=b.ok(object("op","SYNC"));require(synced.getAsJsonArray("messages").asList().stream().anyMatch(m->m.getAsJsonObject().get("content").getAsString().equals("offline-backlog")),"Offline automatic-worker entrypoint");require(scalar("SELECT count(*) FROM message_receipts WHERE message_id=? AND delivered_at IS NOT NULL",offline.get("id").getAsLong())==1,"ACK after vault persistence");
            JsonObject cipher=JsonParser.parseString(EpochCrypto.str(offline,"content").substring(EpochCrypto.PREFIX.length())).getAsJsonObject();cipher.addProperty("signature",EpochCrypto.b64(new byte[64]));JsonObject bad=offline.deepCopy();bad.addProperty("content",EpochCrypto.PREFIX+cipher);require(!b.raw(object("op","ACCEPT","message",bad)).get("ok").getAsBoolean(),"Tampered signature rejected");
            JsonObject changedCipher=JsonParser.parseString(EpochCrypto.str(offline,"content").substring(EpochCrypto.PREFIX.length())).getAsJsonObject();byte[] altered=EpochCrypto.decode(changedCipher.get("ciphertext").getAsString());altered[0]^=1;changedCipher.addProperty("ciphertext",EpochCrypto.b64(altered));JsonObject changedMessage=offline.deepCopy();changedMessage.addProperty("content",EpochCrypto.PREFIX+changedCipher);require(!b.raw(object("op","ACCEPT","message",changedMessage)).get("ok").getAsBoolean(),"Ciphertext modification rejected");
            require(!a.raw(object("op","TRUST","user",ids[1],"fingerprint","0".repeat(64))).get("ok").getAsBoolean(),"Wrong fingerprint rejected");
            JsonObject originalDevice=b.ready.getAsJsonObject("device"),replacement=c.ready.getAsJsonObject("device").deepCopy();replacement.addProperty("userId",ids[1]);
            JsonObject pinnedPending=a.ok(object("op","PREPARE","group",group,"text","pending-before-key-change"));long beforeKeyChange=scalar("SELECT count(*) FROM messages WHERE conversation_id=?",conversation);
            try(var dbc=db();var update=dbc.prepareStatement("UPDATE e2ee_devices SET device=?::jsonb WHERE user_id=?")){
                update.setString(1,replacement.toString());update.setLong(2,ids[1]);update.executeUpdate();
                try{
                    require(!a.raw(object("op","TRUST","user",ids[1],"fingerprint",EpochCrypto.fingerprint(originalDevice))).get("ok").getAsBoolean(),"Registry replacement detected against saved pin");
                    require(!a.raw(object("op","TRUST","user",ids[1],"fingerprint",EpochCrypto.fingerprint(replacement))).get("ok").getAsBoolean(),"Even manually entering replacement fingerprint cannot overwrite saved pin");
                    require(!a.raw(object("op","SEND","group",group,"text","must-not-send-changed-key")).get("ok").getAsBoolean(),"Changed registry blocks a fresh send");
                    require(!a.raw(object("op","SEND_PREPARED","id",pinnedPending.get("messageId").getAsString())).get("ok").getAsBoolean(),"Changed registry blocks durable outbox retry");
                    require(scalar("SELECT count(*) FROM messages WHERE conversation_id=?",conversation)==beforeKeyChange,"No changed-key send reached DB");
                }
                finally{update.setString(1,originalDevice.toString());update.executeUpdate();}
            }
            a.ok(object("op","SEND_PREPARED","id",pinnedPending.get("messageId").getAsString()));pass("TOFU pin replacement blocks fresh/retry sends; original pin and exact outbox survive; no plaintext fallback");
            JsonObject concurrentCipher=a.ok(object("op","PREPARE","group",group,"text","concurrent-idempotency"));
            a.ok(object("op","CONCURRENT","command","E2EE_MESSAGE_SEND","payload",object("cipher",concurrentCipher)));
            require(scalar("SELECT count(*) FROM e2ee_messages WHERE message_id=?::uuid",concurrentCipher.get("messageId").getAsString())==1,"Concurrent send creates one message");
            // Exercise the actual shared UserApp runtime hook, with no ChatPanel opened.
            b.close();b=null;JsonObject runtimeOffline=a.ok(object("op","SEND","group",group,"text","runtime-offline")).getAsJsonObject("message");
            ClientRuntime.enable(TlsContexts.client(trust,tlsPass.toCharArray()),"localhost",port);
            try{
                ClientRuntime.call("LOGIN",object("username",names[1],"password",loginPass));
                ClientRuntime.unlockGroupKeys(bv,vaultPass.toCharArray(),false);
                long ackDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
                while(scalar("SELECT count(*) FROM message_receipts WHERE message_id=? AND delivered_at IS NOT NULL",runtimeOffline.get("id").getAsLong())==0&&System.nanoTime()<ackDeadline)Thread.sleep(50);
                require(scalar("SELECT count(*) FROM message_receipts WHERE message_id=? AND delivered_at IS NOT NULL",runtimeOffline.get("id").getAsLong())==1,"ClientRuntime automatically syncs after LOGIN + unlock without opening chat");
                JsonObject runtimeReply=ClientRuntime.groupKeys().send(group,"runtime-reply").getAsJsonObject("message");
                require(a.ok(object("op","ACCEPT","message",runtimeReply)).get("text").getAsString().equals("runtime-reply"),"ClientRuntime sends E2EE");
            }finally{ClientRuntime.disable();}
            long logoutDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(scalar("SELECT count(*) FROM users WHERE id=? AND is_online",ids[1])>0&&System.nanoTime()<logoutDeadline)Thread.sleep(50);
            b=new Peer(clientJar,config,bv,ids[1],names[1],secrets);pass("ClientRuntime LOGIN + explicit vault unlock starts background sync without opening chat");
            a.ok(object("op","RAW","command","GROUP_ASSIGN_ADMIN","payload",object("conversationId",conversation,"targetId",ids[1])));
            JsonObject competingA=a.ok(object("op","PREPARE_ROTATION","group",group,"action","ADD","target",ids[2]));
            JsonObject competingB=b.ok(object("op","PREPARE_ROTATION","group",group,"action","ADD","target",ids[2]));
            long before=scalar("SELECT count(*) FROM messages WHERE conversation_id=?",conversation);a.ok(object("op","STOREFAIL","group",group));require(scalar("SELECT count(*) FROM messages WHERE conversation_id=?",conversation)==before,"Failed vault save sends nothing");pass("4 offline/backlog, ACK after durable save, invalid signature, wrong fingerprint and vault write failure fail closed");
            final Peer peerA=a,peerB=b;var race=Executors.newFixedThreadPool(2);
            try{
                var f1=race.submit(()->peerA.raw(object("op","RAW","command","E2EE_GROUP_ROTATE","payload",object("manifest",competingA))));
                var f2=race.submit(()->peerB.raw(object("op","RAW","command","E2EE_GROUP_ROTATE","payload",object("manifest",competingB))));
                JsonObject r1=f1.get(15,TimeUnit.SECONDS),r2=f2.get(15,TimeUnit.SECONDS);
                require(r1.get("ok").getAsBoolean()!=r2.get("ok").getAsBoolean(),"Exactly one competing epoch may commit");
                JsonObject loser=r1.get("ok").getAsBoolean()?r2:r1;require(loser.get("error").getAsString().equals("EPOCH_CONFLICT"),"Competing loser has explicit epoch conflict");
                require(scalar("SELECT count(*) FROM e2ee_epochs WHERE group_id=?::uuid AND epoch=4",group)==1,"One durable competing epoch");
            }finally{race.shutdownNow();}
            require(scalar("SELECT count(*) FROM messages WHERE conversation_id=? AND content NOT LIKE 'E2EE1:%'",conversation)==0,"All messages in new group are ciphertext envelopes");
            pass("4b actual ciphertext mutation, registry key replacement, concurrent rotation and duplicate sends");
            pass("4c two different Admin-signed manifests race: one commits, the other gets EPOCH_CONFLICT");
            System.out.println("Core checks passed. GUI is verified by the separate -Gui acceptance run; defaults remain opt-in.");
        }finally{if(a!=null)a.close();if(b!=null)b.close();if(c!=null)c.close();server.destroy();if(!server.waitFor(8,TimeUnit.SECONDS))server.destroyForcibly().waitFor();}
    }
    public static void main(String[] args)throws Exception{
        if(args[0].equals("worker")){worker(args);return;}
        try{controller(Path.of(args[0]).toAbsolutePath(),Path.of(args[1]).toAbsolutePath(),Path.of(args[2]).toAbsolutePath());}
        catch(Throwable e){System.out.println("GATE_FAILED "+e.getClass().getSimpleName()+": "+e.getMessage());throw e;}
    }
}
