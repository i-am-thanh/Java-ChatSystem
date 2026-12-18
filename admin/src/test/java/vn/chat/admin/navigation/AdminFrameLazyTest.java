package vn.chat.admin.navigation;

import org.junit.jupiter.api.Test;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.mock.MockDataSeeder;
import javax.swing.*;
import java.util.concurrent.FutureTask;
import static org.junit.jupiter.api.Assertions.*;

class AdminFrameLazyTest {
    @Test void createsOnlySelectedScreensAndReusesThem() throws Exception {
        AdminRuntime.disable();
        MockDataSeeder.seedIfEmpty();
        FutureTask<Void> test = new FutureTask<>(() -> {
            AdminFrame frame = new AdminFrame();
            frame.setVisible(true);
            try {
                var field = AdminFrame.class.getDeclaredField("pnlCards");
                field.setAccessible(true);
                JPanel cards = (JPanel) field.get(frame);
                assertEquals(1, cards.getComponentCount(), "login must not construct all nine screens");
                assertEquals("USER", frame.getCurrentCardName());
                Object users = cards.getComponent(0);
                frame.selectMenu("SPAM");
                assertEquals(2, cards.getComponentCount());
                frame.selectMenu("USER");
                assertEquals(2, cards.getComponentCount(), "revisiting must retain the same screen");
                assertSame(users, cards.getComponent(0));
            } finally { frame.dispose(); }
            return null;
        });
        SwingUtilities.invokeAndWait(test);
        test.get();
    }
}
