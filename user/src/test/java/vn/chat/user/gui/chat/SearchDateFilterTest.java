package vn.chat.user.gui.chat;

import org.junit.jupiter.api.Test;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class SearchDateFilterTest {
    @Test void calendarDraftsPresetsAndInvalidRanges() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            vn.chat.common.ui.AppTheme.setup();
            JTextField from=new JTextField(),to=new JTextField();AtomicInteger commits=new AtomicInteger();
            SearchDateFilter view=new SearchDateFilter(from,to,264,commits::incrementAndGet);
            JFrame frame=new JFrame("Date filter regression");frame.setContentPane(view);
            try {
                frame.pack();frame.setVisible(true);capture(view,"date-range");
                click(view,"searchFromCalendar");capture(view,"date-calendar");
                LocalDate today=LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
                click(view,"searchCalendarNext");click(view,"searchCalendarPrevious");
                click(view,"searchCalendarDay_"+today);click(view,"searchCalendarDone");
                assertEquals(today.toString(),from.getText());assertEquals(0,commits.get(),"Picking a date must not submit a search");
                to.setText(today.minusDays(1).toString());click(view,"searchDateApply");assertEquals(0,commits.get(),"Invalid ranges must not submit");
                to.setText(today.toString());click(view,"searchDateApply");assertEquals(1,commits.get());
                click(view,"searchDateSuggestions");capture(view,"date-suggestions");click(view,"searchDatePreset7");
                assertEquals(today.minusDays(6).toString(),from.getText());assertEquals(today.toString(),to.getText());assertEquals(2,commits.get());
                click(view,"searchDateRange");click(view,"searchDateClear");assertEquals("",from.getText());assertEquals("",to.getText());assertEquals(3,commits.get());
            } finally {frame.dispose();}
        });
    }
    private static void click(Container c,String name){JButton button=(JButton)find(c,name);assertNotNull(button,name);button.doClick();}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container p)for(Component child:p.getComponents()){Component found=find(child,name);if(found!=null)return found;}return null;}
    private static void capture(SearchDateFilter view,String name){
        try {view.setSize(view.getPreferredSize());layout(view);BufferedImage image=new BufferedImage(view.getWidth(),view.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();view.printAll(g);g.dispose();Path output=Path.of("target/search-ui/"+name+".png");Files.createDirectories(output.getParent());javax.imageio.ImageIO.write(image,"png",output.toFile());}
        catch(Exception e){throw new RuntimeException(e);}
    }
    private static void layout(Container c){c.doLayout();for(Component child:c.getComponents())if(child instanceof Container p)layout(p);}
}
