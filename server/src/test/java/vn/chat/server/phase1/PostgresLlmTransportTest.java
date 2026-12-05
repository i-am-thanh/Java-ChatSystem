package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.config.AppConfig;
import vn.chat.server.handler.llm.LlmService;
import vn.chat.server.app.Phase1Application;
import vn.chat.common.net.JsonLineChannel;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** API fixture local bằng blocking socket; không dùng API key/dịch vụ bên ngoài. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresLlmTransportTest extends PostgresServerSupport {
    @Test void liveHttpUsesExistingProviderContractAndFallbackNeedsNoHttpClient() throws Exception {
        try(var client=client()){
            login(client,"nguyenvana","Pass@123");
            assertEquals("FALLBACK_NO_API_KEY",request(client,"LLM_REWRITE",data("draft","Xin chào")).payload().get("mode").getAsString());
            try(var api=new Api(200,"Xin chào bạn.")){
                configure(api);var result=request(client,"LLM_REWRITE",data("draft","Lời nhắn UTF-8","tone","FRIENDLY"));
                assertTrue(result.successful());assertEquals("LIVE_API",result.payload().get("mode").getAsString());
                assertEquals("Xin chào bạn.",result.payload().get("suggestion").getAsString());
                String wire=api.received.get(4,TimeUnit.SECONDS);assertTrue(wire.contains("x-goog-api-key: local-fixture"));assertTrue(wire.contains("Lời nhắn UTF-8"));
            }
        }
    }
    @Test void apiErrorDoesNotLeakBodyOrBreakChatConnection() throws Exception {
        try(var client=client();var api=new Api(503,"private fixture body")){
            login(client,"nguyenvana","Pass@123");configure(api);
            var result=request(client,"LLM_REWRITE",data("draft","Test lỗi"));
            assertEquals("INTERNAL_ERROR",result.error().code());assertFalse(result.error().message().contains("private fixture"));
            assertTrue(request(client,"PING",data()).successful());
        }
    }
    @Test void escapedSuggestionFitsTlsFrame() throws Exception {
        try(var client=client();var api=new Api(200,"<".repeat(2000))){
            login(client,"nguyenvana","Pass@123");configure(api);
            var result=request(client,"LLM_REWRITE",data("draft","Tên dài"));assertTrue(result.successful());
            assertTrue(result.payload().get("suggestion").getAsString().length()>0);
            assertTrue(new Gson().toJson(result.payload()).length()<JsonLineChannel.MAX_LINE_CHARS-256);
            assertTrue(request(client,"PING",data()).successful());
        }
    }
    private void configure(Api api) throws Exception {
        configure(application,root,api);
    }
    static void configure(Phase1Application application,java.nio.file.Path root,Api api) throws Exception {
        Properties p=new Properties();p.setProperty("llm.apiUrl","http://127.0.0.1:"+api.socket.getLocalPort()+"/generate");
        p.setProperty("llm.apiKey","local-fixture");p.setProperty("llm.provider","gemini");
        var path=root.resolve(".local/integration-llm.properties");try(var out=java.nio.file.Files.newBufferedWriter(path)){p.store(out,"Local API test fixture");}
        var service=new LlmService(new vn.chat.server.handler.auth.LoginService(new vn.chat.server.dao.account.AccountRepository(),application.sessions()),AppConfig.load(path));
        application.dispatcher().registerAuthenticated("LLM_REWRITE",Phase1Application.safe((ctx,req)->vn.chat.common.protocol.Packet.ok(req.id(),service.rewrite(ctx,req.payload()))));
    }
    static final class Api implements AutoCloseable {
        final ServerSocket socket=new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"));
        final CompletableFuture<String> received=new CompletableFuture<>();
        final ExecutorService worker=Executors.newSingleThreadExecutor();
        Api(int status,String text)throws Exception{
            this(status,text,0);
        }
        Api(int status,String text,long delayMillis)throws Exception{
            socket.setSoTimeout(7000);
            worker.submit(()->{try(var peer=socket.accept()){
                peer.setSoTimeout(5000);var in=new BufferedInputStream(peer.getInputStream());var header=new ByteArrayOutputStream();
                while(!header.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")){int b=in.read();if(b<0||header.size()>8192)throw new IOException();header.write(b);}
                String headers=header.toString(StandardCharsets.ISO_8859_1);int length=0;
                for(String line:headers.split("\r\n"))if(line.toLowerCase(Locale.ROOT).startsWith("content-length:"))length=Integer.parseInt(line.substring(15).trim());
                received.complete(headers+new String(in.readNBytes(length),StandardCharsets.UTF_8));
                if(delayMillis>0)Thread.sleep(delayMillis);
                JsonObject value=new JsonObject();value.addProperty("text",text);JsonArray parts=new JsonArray();parts.add(value);JsonObject content=new JsonObject();content.add("parts",parts);JsonObject candidate=new JsonObject();candidate.add("content",content);JsonArray candidates=new JsonArray();candidates.add(candidate);JsonObject result=new JsonObject();result.add("candidates",candidates);
                byte[] body=result.toString().getBytes(StandardCharsets.UTF_8);var out=peer.getOutputStream();out.write(("HTTP/1.1 "+status+" Result\r\nContent-Type: application/json\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
            }catch(Exception e){received.completeExceptionally(e);}});
        }
        public void close()throws Exception{socket.close();worker.shutdownNow();assertTrue(worker.awaitTermination(3,TimeUnit.SECONDS));}
    }
}
