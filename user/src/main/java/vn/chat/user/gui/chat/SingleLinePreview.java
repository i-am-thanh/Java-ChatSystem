package vn.chat.user.gui.chat;

import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.regex.Pattern;
import vn.chat.common.ui.AppFont;

/** Single-line, grapheme-safe preview, with the same bundled color emoji as messages. */
public final class SingleLinePreview extends JComponent {
    private final String text;
    public SingleLinePreview(String value){text=value==null?"":value.replace('\n',' ').replace('\r',' ');setFont(AppFont.regular(11));setForeground(ChatStyles.MUTED);setToolTipText(text);setAlignmentX(LEFT_ALIGNMENT);setPreferredSize(new Dimension(100,20));setMinimumSize(new Dimension(0,20));setMaximumSize(new Dimension(Integer.MAX_VALUE,20));}
    private java.util.List<String> clusters(){return Pattern.compile("\\X").matcher(text).results().map(m->m.group()).toList();}
    private int width(String cluster){Icon icon=ColorEmoji.icon(cluster,16);return icon==null?getFontMetrics(getFont()).stringWidth(cluster):16;}
    public String displayedText(int available){var parts=clusters();int full=parts.stream().mapToInt(this::width).sum();if(full<=available)return text;int room=available-getFontMetrics(getFont()).stringWidth("…");if(room<0)return "";StringBuilder result=new StringBuilder();int used=0;for(String part:parts){int size=width(part);if(used+size>room)break;result.append(part);used+=size;}return result.append('…').toString();}
    protected void paintComponent(Graphics graphics){super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();try{g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);g.setFont(getFont());g.setColor(getForeground());int x=0;var metrics=g.getFontMetrics();int baseline=(getHeight()-metrics.getHeight())/2+metrics.getAscent();var matcher=Pattern.compile("\\X").matcher(displayedText(getWidth()));while(matcher.find()){String part=matcher.group();Icon icon=ColorEmoji.icon(part,16);if(icon!=null)icon.paintIcon(this,g,x,(getHeight()-16)/2);else g.drawString(part,x,baseline);x+=width(part);}}finally{g.dispose();}}
}
