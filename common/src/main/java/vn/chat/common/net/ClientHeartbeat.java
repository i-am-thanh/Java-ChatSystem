package vn.chat.common.net;

import com.google.gson.JsonObject;
import javax.swing.SwingUtilities;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Heartbeat độc lập ServerConnection của TV2; lỗi được báo một lần trên EDT. */
public final class ClientHeartbeat implements AutoCloseable {
    private final ServerConnection connection;
    private final Runnable lost;
    private final ScheduledExecutorService clock;
    private final AtomicBoolean closed=new AtomicBoolean(),pending=new AtomicBoolean();
    private final long timeoutNanos;
    private volatile long lastPong=System.nanoTime();
    public ClientHeartbeat(ServerConnection connection,Runnable lost){this(connection,Duration.ofSeconds(10),Duration.ofSeconds(30),lost);}
    public ClientHeartbeat(ServerConnection connection,Duration interval,Duration timeout,Runnable lost){
        this.connection=Objects.requireNonNull(connection);this.lost=Objects.requireNonNull(lost);timeoutNanos=timeout.toNanos();
        if(interval.isZero()||interval.isNegative()||timeout.compareTo(interval)<=0)throw new IllegalArgumentException("Heartbeat timeout must exceed interval");
        clock=Executors.newSingleThreadScheduledExecutor(task->{Thread t=new Thread(task,"client-heartbeat");t.setDaemon(true);return t;});
        clock.scheduleAtFixedRate(this::tick,0,interval.toNanos(),TimeUnit.NANOSECONDS);
    }
    private void tick(){
        if(closed.get())return;
        if(!connection.isOpen()||System.nanoTime()-lastPong>=timeoutNanos){fail();return;}
        if(!pending.compareAndSet(false,true))return;
        connection.request("PING",new JsonObject(),Duration.ofNanos(timeoutNanos)).whenComplete((response,error)->{
            pending.set(false);if(closed.get())return;
            if(error!=null||!response.successful()||!response.payload().has("pong")||!response.payload().get("pong").isJsonPrimitive()
                    ||!response.payload().get("pong").getAsJsonPrimitive().isBoolean()||!response.payload().get("pong").getAsBoolean()){fail();return;}
            lastPong=System.nanoTime();
        });
    }
    private void fail(){if(closed.compareAndSet(false,true)){clock.shutdown();connection.close();SwingUtilities.invokeLater(lost);}}
    @Override public void close(){if(closed.compareAndSet(false,true))clock.shutdownNow();}
}
