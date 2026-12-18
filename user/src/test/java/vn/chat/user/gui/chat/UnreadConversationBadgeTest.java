package vn.chat.user.gui.chat;

import org.junit.jupiter.api.Test;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.user.bus.ChatBUS.ConversationItem;
import vn.chat.user.navigation.MainFrame;
import vn.chat.user.net.ClientRuntime;

import javax.swing.*;
import java.awt.*;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.*;

class UnreadConversationBadgeTest {
    @Test void countsThreadsAcrossFiltersAndSynchronizesEverySidebar() throws Exception {
        ClientRuntime.disable();
        MockDataSeeder.seedIfEmpty();
        MainFrame[] window = new MainFrame[1];
        try {
            edt(() -> {
                var user = MockDatabase.getInstance().getUsers().stream()
                        .filter(u -> u.getUsername().equals("nguyenvana")).findFirst().orElseThrow();
                window[0] = new MainFrame(user);
                ChatPanel chat = (ChatPanel) field(window[0], "chatPanel");
                List<JLabel> badges = new ArrayList<>();
                badges(window[0], badges);
                assertEquals(4, badges.size(), "main, friends, requests and search navigation");

                replace(chat, List.of(item(1, ConversationType.DIRECT, 20),
                        item(2, ConversationType.GROUP, 3), item(3, ConversationType.DIRECT, 0)));
                assertEquals(2, chat.getUnreadConversationCount(), "23 messages in two threads count as two");
                assertBadges(badges, 2);

                set(chat, "filterType", ConversationType.DIRECT);
                ((JTextField) field(chat, "conversationSearch")).setText("no matching conversation");
                filter(chat);
                assertEquals(2, chat.getUnreadConversationCount(), "badge ignores list filters/search");
                assertBadges(badges, 2);

                replace(chat, List.of(item(1, ConversationType.DIRECT, 21),
                        item(2, ConversationType.GROUP, 3)));
                assertBadges(badges, 2);
                replace(chat, List.of(item(1, ConversationType.DIRECT, 0),
                        item(2, ConversationType.GROUP, 3)));
                assertBadges(badges, 1);
                replace(chat, List.of(item(1, ConversationType.DIRECT, 0),
                        item(2, ConversationType.GROUP, 0)));
                assertBadges(badges, 0);
                return null;
            });
        } finally {
            edt(() -> { if (window[0] != null) window[0].dispose(); return null; });
        }
    }

    private static ConversationItem item(long id, ConversationType type, int unread) {
        return new ConversationItem(id, type, "Thread " + id, false, false, 2, "", null, unread);
    }
    private static void assertBadges(List<JLabel> badges, int count) {
        for (JLabel badge : badges) {
            assertEquals(Integer.toString(count), badge.getText());
            assertEquals(count > 0, badge.isVisible());
        }
    }
    private static void replace(ChatPanel panel, List<ConversationItem> items) throws Exception {
        set(panel, "allItems", items);
        filter(panel);
    }
    private static void filter(ChatPanel panel) throws Exception {
        var method = ChatPanel.class.getDeclaredMethod("filterConversations");
        method.setAccessible(true);
        method.invoke(panel);
    }
    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
    private static void badges(Container parent, List<JLabel> found) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JLabel label && label.getName() != null
                    && label.getName().startsWith("unreadConversations_")) found.add(label);
            if (child instanceof Container container) badges(container, found);
        }
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
