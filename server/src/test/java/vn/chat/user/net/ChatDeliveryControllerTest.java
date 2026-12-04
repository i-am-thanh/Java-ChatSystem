package vn.chat.user.net;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import vn.chat.common.net.ServerConnection;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(8)
class ChatDeliveryControllerTest {
    private JsonObject message(){JsonObject m=new JsonObject();m.addProperty("id",1);m.addProperty("conversationId",7);m.addProperty("senderId",2);m.addProperty("content","offline");return m;}
    private JsonObject receipt(){JsonObject p=new JsonObject();p.add("receipts",new JsonArray());return p;}
    private JsonObject page(boolean present){JsonObject p=new JsonObject();JsonArray array=new JsonArray();if(present)array.add(message());p.add("messages",array);p.add("nextCursor",JsonNull.INSTANCE);return p;}
    @Test void failedAckRetainsInboxAndDuplicateLiveRetriesWithoutRenotifying() throws Exception {
        AtomicInteger acknowledgements=new AtomicInteger(),notifications=new AtomicInteger();CountDownLatch failed=new CountDownLatch(1),delivered=new CountDownLatch(1);
        try(var controller=new ChatDeliveryController((command,p)->{
            if(command.equals("MESSAGE_LIST"))return page(true);
            if(acknowledgements.incrementAndGet()==1){failed.countDown();throw new IllegalStateException("temporary transport failure");}
            delivered.countDown();return receipt();
        },e->{if(e.name().equals("NEW_MESSAGE"))notifications.incrementAndGet();})){
            controller.start(3);assertTrue(failed.await(3,TimeUnit.SECONDS));assertEquals(1,controller.messages().size());
            JsonObject event=new JsonObject();event.add("message",message());controller.event(new ServerConnection.Event("NEW_MESSAGE",event));
            assertTrue(delivered.await(3,TimeUnit.SECONDS));assertEquals(1,notifications.get());assertEquals(1,controller.messages().size());
        }
    }
    @Test void closeCompletesQueuedReadEvenWhenSyncIsBlocked() throws Exception {
        CountDownLatch blocked=new CountDownLatch(1),release=new CountDownLatch(1);
        var controller=new ChatDeliveryController((command,p)->{
            blocked.countDown();try{release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}return page(false);
        },e->{});
        try{
            controller.start(3);assertTrue(blocked.await(3,TimeUnit.SECONDS));var read=controller.markRead(7,List.of(1L));controller.close();
            assertTrue(read.isCompletedExceptionally());assertTrue(controller.messages().isEmpty());
        }finally{release.countDown();controller.close();}
    }
    @Test void loginSyncNeverMarksReadWithoutExplicitAction() throws Exception {
        AtomicBoolean delivered=new AtomicBoolean();AtomicInteger reads=new AtomicInteger();CountDownLatch acked=new CountDownLatch(1);
        try(var controller=new ChatDeliveryController((command,p)->{
            if(command.equals("MESSAGE_LIST"))return page(!delivered.get());
            if(command.equals("MESSAGE_MARK_DELIVERED")){delivered.set(true);acked.countDown();}
            if(command.equals("MESSAGE_MARK_READ"))reads.incrementAndGet();return receipt();
        },e->{})){
            controller.start(3);assertTrue(acked.await(3,TimeUnit.SECONDS));assertEquals(0,reads.get());
            controller.markRead(7,List.of(1L)).get(3,TimeUnit.SECONDS);assertEquals(1,reads.get());
        }
    }
}
