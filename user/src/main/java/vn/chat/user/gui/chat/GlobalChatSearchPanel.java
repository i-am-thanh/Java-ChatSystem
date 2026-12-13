package vn.chat.user.gui.chat;

import com.google.gson.*;
import vn.chat.common.enums.ConversationType;
import vn.chat.user.bus.ChatBUS;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.List;
import java.util.function.*;

/** Four search tabs. Message counts load only on explicit selection of the Messages tab. */
final class GlobalChatSearchPanel extends JPanel {
    private final ChatBUS bus;
    private final long actor;
    private final LongConsumer openConversation;
    private final BiConsumer<Long,String> openMatches;
    private final SearchResultRows rows=new SearchResultRows();
    private final JTextArea status=ChatStyles.text("",ChatStyles.MUTED);
    private final JButton more=ChatStyles.button("Tải thêm hội thoại",false);
    private final JButton[] tabs=new JButton[4];
    private final javax.swing.Timer debounce;
    private final Map<Long,JsonObject> groups=new LinkedHashMap<>();
    private List<ChatBUS.ConversationItem> items=List.of();
    private String query="",plainCursor,localCursor,plainError,localError;
    private boolean closed,loading,first=true,local;
    private int pending,tab,renderWidth;
    private long generation;
    private Long selectedGroup;

    GlobalChatSearchPanel(ChatBUS bus,long actor,LongConsumer openConversation,BiConsumer<Long,String> openMatches){
        super(new BorderLayout(0,10));this.bus=bus;this.actor=actor;this.openConversation=openConversation;this.openMatches=openMatches;
        setName("globalChatSearch");setBackground(ChatStyles.WHITE);setBorder(BorderFactory.createEmptyBorder(0,12,8,12));
        JPanel top=ChatStyles.panel(new BorderLayout(0,0),ChatStyles.WHITE);
        JPanel buttons=ChatStyles.panel(new GridLayout(1,4,4,0),ChatStyles.WHITE);
        String[] labels={"Tất cả","Người","Nhóm","Tin nhắn"},names={"All","People","Groups","Messages"};
        for(int i=0;i<4;i++){final int index=i;tabs[i]=ChatStyles.button(labels[i],false);tabs[i].putClientProperty("chat.flat",true);tabs[i].setName("globalTab"+names[i]);tabs[i].setBorder(BorderFactory.createEmptyBorder(7,2,7,2));tabs[i].setFont(vn.chat.common.ui.AppFont.regular(11));tabs[i].addActionListener(e->{if(tab!=index){tab=index;restart();}});buttons.add(tabs[i]);}
        top.add(buttons,BorderLayout.NORTH);status.setName("globalSearchStatus");status.setFont(vn.chat.common.ui.AppFont.regular(11));status.setRows(1);top.add(status);add(top,BorderLayout.NORTH);
        JScrollPane scroll=new JScrollPane(rows);scroll.setBorder(null);scroll.getViewport().setBackground(ChatStyles.WHITE);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);scroll.getVerticalScrollBar().setUnitIncrement(20);add(scroll);
        rows.addComponentListener(new ComponentAdapter(){public void componentResized(ComponentEvent e){if(renderWidth!=rows.getWidth()){renderWidth=rows.getWidth();render();}}});
        more.setName("globalSearchMore");more.addActionListener(e->{if(plainError!=null||localError!=null)restart();else load();});add(more,BorderLayout.SOUTH);
        debounce=new javax.swing.Timer(350,e->load());debounce.setRepeats(false);more.setVisible(false);
    }
    long version(){return generation;}
    boolean active(){return !closed&&!query.isEmpty();}
    void query(String value,List<ChatBUS.ConversationItem> conversations){
        items=List.copyOf(conversations);String next=value.trim();
        if(next.equals(query)&&!closed){if(local!=items.stream().anyMatch(ChatBUS.ConversationItem::encrypted)&&tab==3)restart();else render();return;}
        if(closed)tab=0;
        query=next;closed=false;restart();
    }
    void refresh(){if(active())restart();}
    /** setText/select-all replacement emits a temporary empty document on the EDT. */
    void clearQuery(){
        query="";generation++;debounce.stop();closed=false;loading=false;first=true;groups.clear();
        SwingUtilities.invokeLater(()->{if(query.isEmpty())tab=0;});
    }
    void close(){closed=true;generation++;debounce.stop();}
    private void restart(){
        generation++;debounce.stop();groups.clear();plainCursor=null;localCursor=null;plainError=null;localError=null;first=true;loading=false;
        local=items.stream().anyMatch(ChatBUS.ConversationItem::encrypted);render();
        if(active()&&tab==3)debounce.restart();
    }
    private void load(){
        if(!active()||tab!=3||loading||!first&&plainCursor==null&&localCursor==null)return;
        if(!bus.isRemote()){plainError="Tìm tin nhắn cần server V2.";render();return;}
        long request=generation;String keyword=query,pc=plainCursor,lc=localCursor;boolean start=first;
        pending=(start||pc!=null?1:0)+(local&&(start||lc!=null)?1:0);
        loading=true;first=false;render();
        if(start||pc!=null)loadSource(keyword,pc,false,request);
        if(local&&(start||lc!=null))loadSource(keyword,lc,true,request);
    }
    private void loadSource(String keyword,String cursor,boolean encrypted,long request){
        var criteria=new JsonObject();criteria.addProperty("keyword",keyword);criteria.addProperty("limit",20);criteria.addProperty("groupByConversation",true);
        if(cursor!=null)criteria.addProperty("cursor",cursor);if(encrypted)criteria.addProperty("localE2ee",true);
        ChatTasks.run(()->bus.searchPage("MESSAGE_SEARCH_ALL",actor,criteria),page->{
            if(!active()||request!=generation||tab!=3)return;
            for(var value:page.getAsJsonArray("conversations")){var group=value.getAsJsonObject();groups.put(group.get("conversationId").getAsLong(),group);}
            if(encrypted){localCursor=cursor(page);localError=null;}else{plainCursor=cursor(page);plainError=null;}
            loading=--pending>0;render();
        },error->{
            if(!active()||request!=generation||tab!=3)return;
            if(encrypted)localError=ChatTasks.message(error);else plainError=ChatTasks.message(error);
            loading=--pending>0;render();
        });
    }
    private static String cursor(JsonObject p){var c=p.get("nextCursor");return c==null||c.isJsonNull()?null:c.getAsString();}
    private void render(){
        rows.removeAll();for(int i=0;i<4;i++){tabs[i].setBackground(i==tab?ChatStyles.SOFT:ChatStyles.WHITE);tabs[i].setFont(i==tab?vn.chat.common.ui.AppFont.bold(11):vn.chat.common.ui.AppFont.regular(11));}
        status.setRows(2);
        status.setVisible(tab==3&&(plainError!=null||localError!=null));
        if(tab!=3){
            String keyword=query.toLowerCase(Locale.ROOT);
            var matches=items.stream().filter(c->(tab==0||tab==1&&c.type()==ConversationType.DIRECT||tab==2&&c.type()==ConversationType.GROUP)&&c.title().toLowerCase(Locale.ROOT).contains(keyword)).toList();
            status.setText(matches.size()+" hội thoại khớp tên");
            if(tab==0||tab==1)nameSection("Người dùng",ConversationType.DIRECT,matches);
            if(tab==0||tab==2)nameSection("Nhóm",ConversationType.GROUP,matches);
            if(matches.isEmpty())note("Không có người/nhóm trong danh sách trò chuyện khớp tên.");
            more.setVisible(false);
        }else{
            status.setText(plainError!=null||localError!=null?"Kết quả chưa đầy đủ. Có nguồn chưa tải được.":"");
            heading("Tin nhắn"+(groups.isEmpty()?"":" ("+groups.size()+" hội thoại)"));
            if(plainError!=null)note("Tìm tin thường: "+plainError);
            if(localError!=null)note("Tìm E2EE tại máy: "+localError);
            groups.values().stream().sorted(Comparator.<JsonObject,OffsetDateTime>comparing(h->OffsetDateTime.parse(h.get("lastMatchAt").getAsString())).thenComparingLong(h->h.get("lastMessageId").getAsLong()).reversed()).forEach(group->{
                long id=group.get("conversationId").getAsLong();
                boolean isGroup=items.stream().anyMatch(item->item.id()==id&&item.type()==ConversationType.GROUP);
                JButton row=new SearchResultRow(group.get("conversationTitle").getAsString(),group.get("matchCount").getAsLong()+" tin nhắn trùng khớp",date(group.get("lastMatchAt").getAsString()),"",isGroup,Objects.equals(selectedGroup,id));
                row.setName("globalMessageConversation_"+id);
                long version=generation;String keyword=query;
                row.addActionListener(e->{if(active()&&version==generation){selectedGroup=id;render();openMatches.accept(id,keyword);}});rows.add(row);
            });
            if(first||loading)rows.add(new LoadingSkeleton(LoadingSkeleton.Kind.LIST,3));
            if(!first&&!loading&&groups.isEmpty()&&plainError==null&&localError==null)note("Không có tin nhắn khớp.");
            more.setVisible(plainCursor!=null||localCursor!=null||plainError!=null||localError!=null);more.setEnabled(!loading);
            more.setText(plainError!=null||localError!=null?"Thử lại tìm kiếm":"Tải thêm hội thoại");
        }
        rows.revalidate();rows.repaint();
    }
    private void note(String text){
        JTextArea note=ChatStyles.text(text,ChatStyles.MUTED);note.setAlignmentX(LEFT_ALIGNMENT);
        int width=Math.max(180,rows.getWidth()-16);int lines=2+note.getFontMetrics(note.getFont()).stringWidth(text)/width;int height=lines*note.getFontMetrics(note.getFont()).getHeight()+12;
        note.setMinimumSize(new Dimension(0,height));note.setPreferredSize(new Dimension(width,height));note.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));rows.add(note);
    }
    private void nameSection(String label,ConversationType type,List<ChatBUS.ConversationItem> matches){
        var section=matches.stream().filter(item->item.type()==type).toList();if(section.isEmpty())return;
        heading(label+" ("+section.size()+")");
        for(var item:section){JButton row=new SearchResultRow(item.title(),type==ConversationType.GROUP?item.memberCount()+" thành viên":"Trò chuyện cá nhân","","",type==ConversationType.GROUP,false);row.setName("globalConversation_"+item.id());row.addActionListener(e->openConversation.accept(item.id()));rows.add(row);}
    }
    private void heading(String text){JLabel label=ChatStyles.label(text,12,true,ChatStyles.TEXT);label.setAlignmentX(LEFT_ALIGNMENT);label.setBorder(BorderFactory.createEmptyBorder(0,0,4,0));label.setMinimumSize(new Dimension(0,24));label.setMaximumSize(new Dimension(Integer.MAX_VALUE,24));rows.add(label);}
    static String date(String value){var time=OffsetDateTime.parse(value).atZoneSameInstant(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));return java.time.format.DateTimeFormatter.ofPattern(time.toLocalDate().equals(java.time.LocalDate.now(time.getZone()))?"HH:mm":"dd/MM").format(time);}
}
