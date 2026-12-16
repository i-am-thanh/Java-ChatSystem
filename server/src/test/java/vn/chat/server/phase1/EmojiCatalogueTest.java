package vn.chat.server.phase1;

import org.junit.jupiter.api.Test;
import vn.chat.user.gui.chat.EmojiPicker;
import static org.junit.jupiter.api.Assertions.*;

class EmojiCatalogueTest {
    @Test void previewIsOneLineAndDoesNotSplitEmojiSequences()throws Exception{
        vn.chat.user.gui.chat.ColorEmoji.preload();javax.swing.SwingUtilities.invokeAndWait(()->{
            var preview=new vn.chat.user.gui.chat.SingleLinePreview("👨‍👩‍👧‍👦 Tin dài\nkhông được cắt thành dòng thứ hai");
            assertTrue(preview.displayedText(90).endsWith("…"));assertFalse(preview.displayedText(1000).contains("\n"));
            assertTrue(preview.displayedText(90).startsWith("👨‍👩‍👧‍👦"));assertEquals(20,preview.getPreferredSize().height);
            assertEquals("…",preview.displayedText(preview.getFontMetrics(preview.getFont()).stringWidth("…")));
        });
    }
    @Test void sequentialAndRepeatedIconsKeepSeparateRunsAndOneBaseline()throws Exception{
        vn.chat.user.gui.chat.ColorEmoji.preload();
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var pane=new vn.chat.user.gui.chat.EmojiTextPane();pane.setSize(240,50);
            for(String emoji:java.util.List.of("😊","😊","😄","👨‍👩‍👧‍👦","😊")){pane.setCaretPosition(pane.getDocument().getLength());pane.replaceSelection(emoji);pane.decorate();}
            var image=new java.awt.image.BufferedImage(240,50,java.awt.image.BufferedImage.TYPE_INT_RGB);var graphics=image.createGraphics();pane.printAll(graphics);graphics.dispose();
            java.util.List<java.awt.Rectangle> bounds=new java.util.ArrayList<>();collectIcons(pane.getUI().getRootView(pane),new java.awt.Rectangle(0,0,240,50),bounds);
            assertEquals(5,bounds.size(),"Repeated emoji must not merge into one rendered icon");
            assertEquals(1,bounds.stream().map(b->b.y).distinct().count(),"All icon allocations must share the same baseline: "+bounds);
            assertTrue(bounds.stream().allMatch(b->b.width==18));
            assertEquals("😊😊😄👨‍👩‍👧‍👦😊",pane.getText());
        });
    }
    private static void collectIcons(javax.swing.text.View view,java.awt.Shape allocation,java.util.List<java.awt.Rectangle> bounds){
        if(view.getViewCount()==0&&javax.swing.text.StyleConstants.getIcon(view.getAttributes())!=null){bounds.add(allocation.getBounds());return;}
        for(int i=0;i<view.getViewCount();i++){var child=view.getChildAllocation(i,allocation);if(child!=null)collectIcons(view.getView(i),child,bounds);}
    }
    @Test void paintedMessageContainsColorPixelsNotOnlyIconAttributes()throws Exception{
        vn.chat.user.gui.chat.ColorEmoji.preload();
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var pane=vn.chat.user.gui.chat.EmojiTextPane.message("😊",java.awt.Color.BLACK);pane.setSize(80,40);
            var image=new java.awt.image.BufferedImage(80,40,java.awt.image.BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,80,40);pane.printAll(g);g.dispose();
            int colored=0;for(int y=0;y<40;y++)for(int x=0;x<80;x++){var c=new java.awt.Color(image.getRGB(x,y));if(c.getRed()>150&&c.getGreen()>80&&c.getBlue()<100)colored++;}
            assertTrue(colored>10,"Actual message paint must contain the yellow PNG, not a monochrome font glyph");
        });
    }
    @Test void colorAssetsAndStyledUnicodeSurviveEditing()throws Exception{
        vn.chat.user.gui.chat.ColorEmoji.preload();
        assertNotNull(vn.chat.user.gui.chat.ColorEmoji.icon("😊",28));
        assertNotNull(vn.chat.user.gui.chat.ColorEmoji.icon("👨‍👩‍👧‍👦",18));
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var pane=new vn.chat.user.gui.chat.EmojiTextPane();String value="Xin chào 😊 ❤️ 👨‍👩‍👧‍👦";
            pane.setText(value);pane.decorate();assertEquals(value,pane.getText());
            int start=value.indexOf("😊");assertNotNull(javax.swing.text.StyleConstants.getIcon(pane.getStyledDocument().getCharacterElement(start).getAttributes()));
            pane.select(start,start+2);pane.replaceSelection("👍");pane.decorate();assertEquals(value.replace("😊","👍"),pane.getText());
        });
    }
    @Test void packagedCatalogueIsSearchableAndPreservesUnicodeSequences(){
        assertTrue(EmojiPicker.catalogueSize()>1000);
        assertTrue(EmojiPicker.matches("smile").contains("😄"));
        assertEquals(EmojiPicker.matches("HEART"),EmojiPicker.matches("heart"));
        assertTrue(EmojiPicker.matches("👨‍👩‍👧‍👦").contains("👨‍👩‍👧‍👦"));
        assertTrue(EmojiPicker.matches("no_such_emoji_tv2_12345").isEmpty());
    }
}
