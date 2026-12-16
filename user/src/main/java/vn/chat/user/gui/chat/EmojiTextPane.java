package vn.chat.user.gui.chat;

import com.vdurmont.emoji.EmojiManager;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import java.awt.*;
import java.util.*;
import java.util.regex.*;

/** Icons style the original Unicode document: send/copy/caret retain its text. */
public final class EmojiTextPane extends JTextPane {
    private static final Map<Integer,java.util.List<String>> SEQUENCES=new HashMap<>();
    static {for(var emoji:EmojiManager.getAll()){String value=emoji.getUnicode();SEQUENCES.computeIfAbsent(value.codePointAt(0),k->new ArrayList<>()).add(value);}SEQUENCES.values().forEach(list->list.sort(Comparator.comparingInt(String::length).reversed()));}
    private boolean queued;
    public EmojiTextPane(){
        setEditorKit(new StyledEditorKit(){public ViewFactory getViewFactory(){ViewFactory base=super.getViewFactory();return element->(AbstractDocument.ContentElementName.equals(element.getName())||StyleConstants.IconElementName.equals(element.getName()))?new LabelView(element){
            private Icon emoji(){return StyleConstants.getIcon(getAttributes());}
            public float getPreferredSpan(int axis){Icon icon=emoji();return icon==null?super.getPreferredSpan(axis):axis==View.X_AXIS?icon.getIconWidth():icon.getIconHeight();}
            public float getAlignment(int axis){return emoji()!=null&&axis==View.Y_AXIS?0.8f:super.getAlignment(axis);}
            public float getTabbedSpan(float x,TabExpander expander){return emoji()==null?super.getTabbedSpan(x,expander):emoji().getIconWidth();}
            public float getPartialSpan(int start,int end){return emoji()==null?super.getPartialSpan(start,end):start==end?0:emoji().getIconWidth();}
            public float getMinimumSpan(int axis){return emoji()==null?super.getMinimumSpan(axis):getPreferredSpan(axis);}
            public float getMaximumSpan(int axis){return emoji()==null?super.getMaximumSpan(axis):getPreferredSpan(axis);}
            public void paint(Graphics graphics,Shape allocation){Icon icon=emoji();if(icon==null){super.paint(graphics,allocation);return;}Rectangle bounds=allocation.getBounds();icon.paintIcon(getContainer(),graphics,bounds.x,bounds.y+Math.max(0,bounds.height-icon.getIconHeight()));}
            public int getBreakWeight(int axis,float position,float length){return emoji()==null?super.getBreakWeight(axis,position,length):View.BadBreakWeight;}
        }:base.create(element);}});
        setOpaque(false);setBackground(Color.WHITE);putClientProperty("JComponent.minimumWidth",0);setBorder(null);setFont(vn.chat.common.ui.AppFont.body());
        getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){schedule();}public void removeUpdate(DocumentEvent e){schedule();}public void changedUpdate(DocumentEvent e){}});
        ColorEmoji.whenReady(this::schedule);
    }
    private void schedule(){if(queued)return;queued=true;SwingUtilities.invokeLater(()->{queued=false;decorate();});}
    @Override protected void paintComponent(Graphics graphics){super.paintComponent(graphics);if(isEditable()&&getDocument().getLength()==0){Graphics2D g=(Graphics2D)graphics.create();g.setColor(new Color(0xA58D80));g.setFont(getFont());g.drawString("Tin nhắn",3,g.getFontMetrics().getAscent()+2);g.dispose();}}
    public void decorate(){
        String value=getText();StyledDocument doc=getStyledDocument();
        int[] formats=new int[doc.getLength()];for(int i=0;i<formats.length;i++){AttributeSet a=doc.getCharacterElement(i).getAttributes();formats[i]=(StyleConstants.isBold(a)?1:0)|(StyleConstants.isItalic(a)?2:0)|(StyleConstants.isUnderline(a)?4:0);}
        doc.setCharacterAttributes(0,doc.getLength(),new SimpleAttributeSet(),true);
        for(int offset=0;offset<value.length();){
            String match=null;for(String candidate:SEQUENCES.getOrDefault(value.codePointAt(offset),java.util.List.of()))if(value.startsWith(candidate,offset)){match=candidate;break;}
            if(match!=null){Icon icon=ColorEmoji.icon(match,18);if(icon!=null){SimpleAttributeSet attrs=new SimpleAttributeSet();StyleConstants.setIcon(attrs,icon);attrs.addAttribute("emoji.offset",offset);doc.setCharacterAttributes(offset,match.length(),attrs,true);}offset+=match.length();}
            else offset+=Character.charCount(value.codePointAt(offset));
        }
        for(int i=0;i<formats.length;i++)if(formats[i]!=0){SimpleAttributeSet a=new SimpleAttributeSet();StyleConstants.setBold(a,(formats[i]&1)!=0);StyleConstants.setItalic(a,(formats[i]&2)!=0);StyleConstants.setUnderline(a,(formats[i]&4)!=0);doc.setCharacterAttributes(i,1,a,false);}
        invalidateMetrics(getUI().getRootView(this));revalidate();repaint();
    }
    public void formatSelection(char kind){int start=getSelectionStart(),end=getSelectionEnd();if(!isEditable())return;StyledDocument doc=getStyledDocument();AttributeSet old=start<doc.getLength()?doc.getCharacterElement(start).getAttributes():((StyledEditorKit)getEditorKit()).getInputAttributes();boolean on=kind=='B'?StyleConstants.isBold(old):kind=='I'?StyleConstants.isItalic(old):StyleConstants.isUnderline(old);SimpleAttributeSet attrs=new SimpleAttributeSet();StyleConstants.setBold(attrs,kind=='B'&&!on);StyleConstants.setItalic(attrs,kind=='I'&&!on);StyleConstants.setUnderline(attrs,kind=='U'&&!on);if(start==end)((StyledEditorKit)getEditorKit()).getInputAttributes().addAttributes(attrs);else doc.setCharacterAttributes(start,end-start,attrs,false);requestFocusInWindow();select(start,end);}
    public String wireText(){String value=getText();StyledDocument doc=getStyledDocument();StringBuilder out=new StringBuilder();int active=0;for(int i=0;i<value.length();i++){AttributeSet a=doc.getCharacterElement(i).getAttributes();int mode=StyleConstants.isBold(a)?1:StyleConstants.isItalic(a)?2:StyleConstants.isUnderline(a)?3:0;if(mode!=active){if(active!=0)out.append(active==1?"**":active==2?"*":"__");if(mode!=0)out.append(mode==1?"**":mode==2?"*":"__");active=mode;}out.append(value.charAt(i));}if(active!=0)out.append(active==1?"**":active==2?"*":"__");return out.toString();}
    public void setWireText(String value){String source=value==null?"":value;Pattern p=Pattern.compile("\\*\\*(.+?)\\*\\*|(?<!\\*)\\*(?!\\*)(.+?)\\*(?!\\*)|__(.+?)__",Pattern.DOTALL);Matcher m=p.matcher(source);StringBuilder plain=new StringBuilder();java.util.List<int[]> spans=new ArrayList<>();int end=0;while(m.find()){plain.append(source,end,m.start());int kind=m.group(1)!=null?1:m.group(2)!=null?2:3;String body=m.group(kind);int start=plain.length();plain.append(body);spans.add(new int[]{start,body.length(),kind});end=m.end();}plain.append(source,end,source.length());setText(plain.toString());SimpleAttributeSet reset=new SimpleAttributeSet();StyleConstants.setBold(reset,false);StyleConstants.setItalic(reset,false);StyleConstants.setUnderline(reset,false);((StyledEditorKit)getEditorKit()).getInputAttributes().addAttributes(reset);StyledDocument doc=getStyledDocument();for(int[] span:spans){SimpleAttributeSet a=new SimpleAttributeSet();if(span[2]==1)StyleConstants.setBold(a,true);if(span[2]==2)StyleConstants.setItalic(a,true);if(span[2]==3)StyleConstants.setUnderline(a,true);doc.setCharacterAttributes(span[0],span[1],a,false);}decorate();}
    private static void invalidateMetrics(View view){for(int i=0;i<view.getViewCount();i++)invalidateMetrics(view.getView(i));view.preferenceChanged(null,true,true);}
    public static EmojiTextPane message(String value,Color color){return message(value,color,"");}
    public static EmojiTextPane message(String value,Color color,String highlight){
        var pane=new EmojiTextPane();pane.setEditable(false);pane.setForeground(color);
        String source=value==null?"":value;
        Pattern syntax=Pattern.compile("\\*\\*(.+?)\\*\\*|~~(.+?)~~|`(.+?)`|(?<!\\*)\\*(?!\\*)(.+?)\\*(?!\\*)|__(.+?)__",Pattern.DOTALL);
        Matcher matcher=syntax.matcher(source);StringBuilder plain=new StringBuilder();java.util.List<int[]> styles=new ArrayList<>();int end=0;
        while(matcher.find()){plain.append(source,end,matcher.start());int start=plain.length();String body=null;int kind=0;for(int i=1;i<=5;i++)if(matcher.group(i)!=null){body=matcher.group(i);kind=i;break;}plain.append(body);styles.add(new int[]{start,body.length(),kind});end=matcher.end();}
        plain.append(source,end,source.length());pane.setText(plain.toString());pane.decorate();StyledDocument doc=pane.getStyledDocument();
        for(int[] span:styles){SimpleAttributeSet attrs=new SimpleAttributeSet();switch(span[2]){case 1->StyleConstants.setBold(attrs,true);case 2->StyleConstants.setStrikeThrough(attrs,true);case 3->StyleConstants.setFontFamily(attrs,"Monospaced");case 4->StyleConstants.setItalic(attrs,true);case 5->StyleConstants.setUnderline(attrs,true);}doc.setCharacterAttributes(span[0],span[1],attrs,false);}
        if(highlight!=null&&!highlight.isBlank()){String lower=plain.toString().toLowerCase(Locale.ROOT),needle=highlight.toLowerCase(Locale.ROOT);int offset=0;while((offset=lower.indexOf(needle,offset))>=0){SimpleAttributeSet attrs=new SimpleAttributeSet();StyleConstants.setBackground(attrs,new Color(0xFFE15A));StyleConstants.setForeground(attrs,new Color(0x30251F));doc.setCharacterAttributes(offset,needle.length(),attrs,false);offset+=needle.length();}}
        return pane;
    }
}
