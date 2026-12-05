package vn.chat.server.phase2;

import javax.net.ssl.*;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** SMTP sink thật trên loopback: STARTTLS/AUTH/DATA, không chuyển thư ra Internet. */
final class LocalSmtpFixture implements AutoCloseable {
    enum Mode { ACCEPT,REJECT_AUTH,REJECT_DATA,NO_STARTTLS,HANG_GREETING }
    final ServerSocket listener;
    final BlockingQueue<MimeMessage> messages=new LinkedBlockingQueue<>();
    final AtomicInteger connections=new AtomicInteger();
    final AtomicBoolean authBeforeTls=new AtomicBoolean(),authenticated=new AtomicBoolean();
    private final Queue<Socket> sockets=new ConcurrentLinkedQueue<>();
    private final ExecutorService pool=Executors.newCachedThreadPool();
    private final SSLContext tls;
    private final Mode mode;
    private volatile boolean closed;
    LocalSmtpFixture(SSLContext tls,Mode mode)throws Exception{
        this.tls=tls;this.mode=mode;listener=new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"));
        pool.submit(()->{while(!closed)try{Socket peer=listener.accept();sockets.add(peer);connections.incrementAndGet();pool.submit(()->serve(peer));}catch(IOException e){if(!closed)throw new UncheckedIOException(e);}});
    }
    int port(){return listener.getLocalPort();}
    private void serve(Socket plain){
        Socket peer=plain;
        try{
            peer.setSoTimeout(6000);
            if(mode==Mode.HANG_GREETING){Thread.sleep(1500);return;}
            var in=new BufferedReader(new InputStreamReader(peer.getInputStream(),StandardCharsets.UTF_8));
            var out=new PrintWriter(new OutputStreamWriter(peer.getOutputStream(),StandardCharsets.UTF_8),true);
            reply(out,"220 localhost SMTP fixture");boolean secure=false,authed=false;
            for(String line;(line=in.readLine())!=null;){
                if(line.startsWith("EHLO")||line.startsWith("HELO")){
                    reply(out,"250-localhost");if(!secure&&mode!=Mode.NO_STARTTLS)reply(out,"250-STARTTLS");reply(out,"250 AUTH PLAIN");
                }else if(line.equals("STARTTLS")){
                    reply(out,"220 Ready for TLS");
                    SSLSocket upgraded=(SSLSocket)tls.getSocketFactory().createSocket(peer,"localhost",peer.getPort(),true);
                    upgraded.setUseClientMode(false);upgraded.setSoTimeout(6000);upgraded.startHandshake();peer=upgraded;sockets.add(upgraded);
                    in=new BufferedReader(new InputStreamReader(peer.getInputStream(),StandardCharsets.UTF_8));
                    out=new PrintWriter(new OutputStreamWriter(peer.getOutputStream(),StandardCharsets.UTF_8),true);secure=true;
                }else if(line.startsWith("AUTH")){
                    if(!secure){authBeforeTls.set(true);reply(out,"538 TLS required");continue;}
                    if(line.equals("AUTH PLAIN")){reply(out,"334 ");in.readLine();}
                    if(mode==Mode.REJECT_AUTH){reply(out,"535 Rejected test login");continue;}
                    authed=true;authenticated.set(true);reply(out,"235 Authenticated");
                }else if(line.startsWith("MAIL FROM:")||line.startsWith("RCPT TO:"))reply(out,authed?"250 OK":"530 Authentication required");
                else if(line.equals("DATA")){
                    reply(out,"354 End with dot");StringBuilder body=new StringBuilder();
                    for(String data;(data=in.readLine())!=null&&!data.equals(".");)body.append(data.startsWith("..")?data.substring(1):data).append("\r\n");
                    if(mode==Mode.REJECT_DATA)reply(out,"550 Rejected test message");
                    else{messages.add(new MimeMessage(Session.getInstance(new Properties()),new ByteArrayInputStream(body.toString().getBytes(StandardCharsets.UTF_8))));reply(out,"250 Accepted");}
                }else if(line.equals("QUIT")){reply(out,"221 Bye");break;}
                else reply(out,"250 OK");
            }
        }catch(IOException|jakarta.mail.MessagingException e){/* Timeout/không tin chứng chỉ là kịch bản cố ý. */}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        finally{try{peer.close();}catch(IOException ignored){}}
    }
    private static void reply(PrintWriter out,String line){out.print(line+"\r\n");out.flush();}
    @Override public void close()throws Exception{closed=true;listener.close();for(Socket s:sockets)try{s.close();}catch(IOException ignored){}pool.shutdownNow();if(!pool.awaitTermination(5,TimeUnit.SECONDS))throw new IllegalStateException("SMTP fixture did not stop");}
}
