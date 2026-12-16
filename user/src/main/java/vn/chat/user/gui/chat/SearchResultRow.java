package vn.chat.user.gui.chat;

import vn.chat.common.ui.AppFont;
import javax.swing.*;
import java.awt.*;
import java.util.regex.*;

/** Flat, keyboard-accessible search item with avatar, preview and a subtle divider. */
final class SearchResultRow extends JButton {
    private final String title,preview,time,keyword;
    private final ChatStyles.Avatar avatar;
    SearchResultRow(String title,String preview,String time,String keyword,boolean group,boolean selected){
        super(title+"\n"+preview);
        this.title=title;this.preview=preview.replaceAll("\\s+"," ").trim();this.time=time;this.keyword=keyword;
        avatar=new ChatStyles.Avatar(title,36,group);avatar.setSize(36,36);
        setSelected(selected);setAlignmentX(LEFT_ALIGNMENT);setContentAreaFilled(false);setBorderPainted(false);setFocusPainted(false);setOpaque(false);setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setMinimumSize(new Dimension(0,86));setPreferredSize(new Dimension(270,86));setMaximumSize(new Dimension(Integer.MAX_VALUE,86));
        getAccessibleContext().setAccessibleName(title+", "+preview+(time.isEmpty()?"":", "+time));
        setToolTipText("<html>"+html(title)+"<br>"+html(preview)+"</html>");
    }
    @Override protected void paintComponent(Graphics graphics){
        Graphics2D g=(Graphics2D)graphics.create();
        try{
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(isSelected()||getModel().isRollover()||getModel().isPressed()?ChatStyles.SOFT:ChatStyles.WHITE);
            g.fillRoundRect(0,2,getWidth(),getHeight()-4,10,10);
            int titleBaseline=getHeight()/2-(g.getFontMetrics(AppFont.bold(11)).stringWidth(preview)>getWidth()-56?14:7);
            Graphics icon=g.create(0,(getHeight()-36)/2,36,36);avatar.paint(icon);icon.dispose();
            int x=48,right=getWidth()-8;
            g.setFont(AppFont.regular(10));int timeWidth=g.getFontMetrics().stringWidth(time);
            g.setColor(ChatStyles.MUTED);g.drawString(time,right-timeWidth,titleBaseline);
            g.setFont(AppFont.bold(12));g.setColor(ChatStyles.TEXT);
            g.drawString(fit(title,g.getFontMetrics(),right-x-(time.isEmpty()?0:timeWidth+10)),x,titleBaseline);
            int width=right-x;g.setFont(AppFont.bold(11));FontMetrics metrics=g.getFontMetrics();
            String first=preview;String second="";
            if(metrics.stringWidth(first)>width){
                int end=prefix(first,metrics,width);int space=first.lastIndexOf(' ',end);
                if(space>0)end=space;
                second=first.substring(end).trim();first=first.substring(0,end).trim();
            }


            drawPreview(g,first,x,titleBaseline+21);if(!second.isEmpty())drawPreview(g,fit(second,metrics,width),x,titleBaseline+38);
            g.setColor(ChatStyles.LINE);g.drawLine(x,getHeight()-1,right,getHeight()-1);
            if(hasFocus()){g.setColor(ChatStyles.ACCENT);g.drawRoundRect(1,2,getWidth()-3,getHeight()-5,10,10);}
        }finally{g.dispose();}
    }
    private void drawPreview(Graphics2D g,String text,int x,int y){
        int position=0;
        if(!keyword.isBlank()){
            var matcher=Pattern.compile(Pattern.quote(keyword),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(text);
            while(matcher.find()){
                x=draw(g,text.substring(position,matcher.start()),x,y,false);
                x=draw(g,text.substring(matcher.start(),matcher.end()),x,y,true);position=matcher.end();
            }
        }
        draw(g,text.substring(position),x,y,false);
    }
    private static int draw(Graphics2D g,String text,int x,int y,boolean highlight){g.setFont(highlight?AppFont.bold(11):AppFont.regular(11));g.setColor(highlight?ChatStyles.ACCENT:ChatStyles.MUTED);g.drawString(text,x,y);return x+g.getFontMetrics().stringWidth(text);}
    private static int prefix(String text,FontMetrics metrics,int width){int end=text.length();while(end>0&&metrics.stringWidth(text.substring(0,end))>Math.max(0,width))end=text.offsetByCodePoints(end,-1);return end;}
    private static String fit(String text,FontMetrics metrics,int width){if(metrics.stringWidth(text)<=width)return text;return text.substring(0,prefix(text,metrics,width-metrics.stringWidth("…")))+"…";}
    private static String html(String text){return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
}
