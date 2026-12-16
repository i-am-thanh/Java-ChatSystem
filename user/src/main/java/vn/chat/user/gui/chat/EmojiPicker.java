package vn.chat.user.gui.chat;

import com.vdurmont.emoji.Emoji;
import com.vdurmont.emoji.EmojiManager;
import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

/** Offline Unicode catalogue; no message text or account data is persisted. */
public final class EmojiPicker {
    private EmojiPicker(){}
    private static final List<Emoji> ALL=EmojiManager.getAll().stream().sorted(Comparator.comparing(Emoji::getDescription)).toList();
    private static final String[] GROUPS={"Tất cả","Gần đây","Mặt cười / Con người","Động vật / Thiên nhiên","Đồ ăn","Hoạt động / Du lịch","Đồ vật / Ký hiệu","Cờ"};
    public static int catalogueSize(){ColorEmoji.preload();return ALL.size();}
    public static List<String> matches(String query){String q=query.strip().toLowerCase(Locale.ROOT);return ALL.stream().filter(e->search(e).contains(q)).map(Emoji::getUnicode).toList();}
    private static String search(Emoji e){return (e.getDescription()+" "+e.getAliases()+" "+e.getTags()+" "+e.getUnicode()).toLowerCase(Locale.ROOT);}
    private static int category(Emoji e){int cp=e.getUnicode().codePointAt(0);if(cp>=0x1F1E6&&cp<=0x1F1FF||cp==0x1F3F3||cp==0x1F3F4)return 7;if(cp>=0x1F600&&cp<=0x1F64F||cp>=0x1F440&&cp<=0x1F487||cp>=0x1F910&&cp<=0x1F92F||cp>=0x1F970&&cp<=0x1F97A||cp>=0x1F9D0&&cp<=0x1F9DF)return 2;if(cp>=0x1F330&&cp<=0x1F343||cp>=0x1F400&&cp<=0x1F43F||cp>=0x1F980&&cp<=0x1F9AF)return 3;if(cp>=0x1F344&&cp<=0x1F37F||cp>=0x1F950&&cp<=0x1F96F)return 4;if(cp>=0x1F380&&cp<=0x1F3FF||cp>=0x1F680&&cp<=0x1F6FF)return 5;return 6;}
    public static void show(JComponent anchor,Consumer<String> selected){
        JPopupMenu popup=new JPopupMenu();popup.setName("emojiPicker");
        JPanel body=new JPanel(new BorderLayout(6,6));body.setBackground(Color.WHITE);body.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));body.setPreferredSize(new Dimension(360,340));
        JTextField search=new JTextField();search.setName("emojiSearch");search.putClientProperty("JTextField.placeholderText","Tìm emoji (smile, heart, cat…)");
        int[] category={2};JLabel heading=ChatStyles.label(GROUPS[2],12,true,ChatStyles.TEXT);
        JPanel top=new JPanel(new GridLayout(2,1,0,6));top.add(search);top.add(heading);body.add(top,BorderLayout.NORTH);
        JPanel grid=new JPanel(new GridLayout(0,7,3,3));grid.setBackground(Color.WHITE);JPanel surface=new JPanel(new BorderLayout());surface.setBackground(Color.WHITE);surface.add(grid,BorderLayout.NORTH);JScrollPane scroll=new JScrollPane(surface);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);scroll.getVerticalScrollBar().setUnitIncrement(32);body.add(scroll);
        List<String> recent=new ArrayList<>();boolean[] edited={false};
        Runnable render=()->{grid.removeAll();String q=search.getText().strip().toLowerCase(Locale.ROOT);int group=category[0];
            for(Emoji e:ALL){String value=e.getUnicode();if(!search(e).contains(q)||group==1&&!recent.contains(value)||group>1&&category(e)!=group)continue;
                JButton b=new JButton(value);Icon icon=ColorEmoji.icon(value,28);if(icon!=null){b.setText("");b.setIcon(icon);}b.getAccessibleContext().setAccessibleName(value);b.putClientProperty("emoji.unicode",value);b.setName("emoji_"+e.getAliases().get(0));b.setFont(new Font("Segoe UI Emoji",Font.PLAIN,23));b.setToolTipText(e.getDescription());b.setPreferredSize(new Dimension(40,40));
                b.addActionListener(event->{edited[0]=true;recent.remove(value);recent.add(0,value);while(recent.size()>28)recent.remove(recent.size()-1);String saved=String.join("|",recent);new SwingWorker<Void,Void>(){protected Void doInBackground(){try{Preferences.userNodeForPackage(EmojiPicker.class).put("recent",saved);}catch(SecurityException ignored){}return null;}}.execute();popup.setVisible(false);selected.accept(value);});grid.add(b);
            }grid.revalidate();grid.repaint();scroll.getVerticalScrollBar().setValue(0);};
        search.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){render.run();}public void removeUpdate(DocumentEvent e){render.run();}public void changedUpdate(DocumentEvent e){render.run();}});JPanel categories=new JPanel(new GridLayout(1,8,2,0));categories.setBackground(Color.WHITE);ButtonGroup selection=new ButtonGroup();String[] symbols={"🔎","🕘","😊","🐾","🍎","⚽","💡","🚩"};for(int i=0;i<GROUPS.length;i++){final int index=i;JToggleButton tab=new JToggleButton();tab.setName("emojiCategory_"+i);tab.setToolTipText(GROUPS[i]);tab.getAccessibleContext().setAccessibleName(GROUPS[i]);Icon icon=ColorEmoji.icon(symbols[i],21);if(icon!=null)tab.setIcon(icon);else tab.setText(symbols[i]);tab.setPreferredSize(new Dimension(36,32));tab.setMargin(new Insets(2,2,2,2));selection.add(tab);tab.setSelected(i==2);tab.addActionListener(e->{category[0]=index;heading.setText(GROUPS[index]);render.run();});categories.add(tab);}body.add(categories,BorderLayout.SOUTH);render.run();popup.add(body);popup.show(anchor,Math.min(0,anchor.getWidth()-380),-360);SwingUtilities.invokeLater(search::requestFocusInWindow);
        new SwingWorker<List<String>,Void>(){protected List<String> doInBackground(){try{return Arrays.asList(Preferences.userNodeForPackage(EmojiPicker.class).get("recent","").split("\\|"));}catch(SecurityException e){return List.of();}}protected void done(){if(!popup.isVisible()||edited[0])return;try{recent.addAll(get());if(category[0]==1)render.run();}catch(Exception ignored){}}}.execute();
    }
}
