package vn.chat.user.gui.chat;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** U10 search controls and results. All exchanges run in workers; selection/confirmation stay on EDT. */
public class MessageSearchDeletePanel {
    public enum Confirmation { DELETE_FOR_ME, RECALL, CLEAR_HISTORY }
    private vn.chat.user.bus.ChatBUS bus;
    private long actor;
    private java.util.function.Supplier<Long> conversation;
    private java.util.function.BiConsumer<com.google.gson.JsonObject,java.util.function.Consumer<Throwable>> jump;
    private long generation,senderGeneration;
    private boolean open,controlsLoading;
    private JPanel results,noticeRow,resultCountRow,senderHost;
    private LoadingSkeleton resultSkeleton;
    private JPanel filterRow;
    private JButton dateFilter;
    private JPopupMenu senderPopup,datePopup;
    private JList<Sender> senderChoices;
    private JTextField senderFind;
    private final javax.swing.Timer searchDebounce;
    private final String selfName;
    private JTextField keyword,fromDate,toDate;
    public String searchKeyword(){return keyword==null?"":keyword.getText().trim();}
    private Long searchConversation;
    private DefaultComboBoxModel<Sender> sender;
    private JButton senderFilter;
    private JLabel resultCount;
    private JTextArea notice;
    private JButton more,moreSenders;
    private String nextCursor,senderCursor;
    private String appliedFrom="",appliedTo="";
    private com.google.gson.JsonObject activeCriteria;
    private String activeCommand;
    private record Sender(Long id,String label){public String toString(){return label;}}
    public MessageSearchDeletePanel(User user){selfName=user==null?"Bạn":user.getFullName();searchDebounce=new javax.swing.Timer(350,e->submit(false));searchDebounce.setRepeats(false);}
    public void bind(vn.chat.user.bus.ChatBUS bus,long actor,java.util.function.Supplier<Long> conversation,
                     java.util.function.BiConsumer<com.google.gson.JsonObject,java.util.function.Consumer<Throwable>> jump){this.bus=bus;this.actor=actor;this.conversation=conversation;this.jump=jump;}
    public long version(){return generation;}
    public JPanel createPanel(Runnable onClose){
        return createPanel(onClose,"");
    }
    public JPanel createPanel(Runnable onClose,String initialKeyword){
        hideFilters();searchDebounce.stop();
        searchConversation=conversation==null?null:conversation.get();
        appliedFrom="";appliedTo="";
        open=true;generation++;senderGeneration++;nextCursor=null;senderCursor=null;
        JPanel dock=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);dock.setPreferredSize(new Dimension(320,0));dock.setMinimumSize(new Dimension(300,0));dock.setBorder(BorderFactory.createMatteBorder(0,1,0,0,ChatStyles.LINE));dock.setName("messageSearch");
        JPanel heading=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);heading.setPreferredSize(new Dimension(320,86));heading.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,ChatStyles.LINE),BorderFactory.createEmptyBorder(0,14,0,14)));
        heading.add(ChatStyles.label("Tìm kiếm trong trò chuyện",14,true,ChatStyles.TEXT));JButton close=ChatStyles.iconButton("close",22,24,"Đóng tìm kiếm",ChatStyles.WHITE);close.addActionListener(e->onClose.run());heading.add(close,BorderLayout.EAST);dock.add(heading,BorderLayout.NORTH);
        JPanel body=ChatStyles.panel(new BorderLayout(0,10),ChatStyles.WHITE);body.setBorder(BorderFactory.createEmptyBorder(12,14,12,14));JPanel controls=vertical();
        keyword=new JTextField();keyword.setName("searchKeyword");keyword.setFont(AppFont.regular(12));keyword.putClientProperty("JTextField.placeholderText","Tìm tin nhắn");keyword.setBorder(BorderFactory.createEmptyBorder());
        JPanel keywordRow=new ChatStyles.RoundedPanel(new BorderLayout(6,0),ChatStyles.WHITE,true,10);keywordRow.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ChatStyles.ACCENT,1,true),BorderFactory.createEmptyBorder(2,7,2,7)));
        JButton find=ChatStyles.iconButton("search",16,24,"Tìm",ChatStyles.WHITE);find.setName("searchSubmit");find.addActionListener(e->submit(false));keywordRow.add(find,BorderLayout.WEST);keywordRow.add(keyword);
        JButton clear=ChatStyles.link("Xóa");clear.setName("searchClear");clear.setFont(AppFont.bold(11));clear.addActionListener(e->{keyword.setText("");submit(false);});keywordRow.add(clear,BorderLayout.EAST);controls.add(fixed(keywordRow,36));controls.add(Box.createVerticalStrut(8));
        filterRow=ChatStyles.panel(new BorderLayout(8,0),ChatStyles.WHITE);filterRow.add(ChatStyles.label("Lọc theo:",10,false,ChatStyles.MUTED),BorderLayout.WEST);
        JPanel chips=ChatStyles.panel(new GridLayout(1,2,6,0),ChatStyles.WHITE);
        sender=new DefaultComboBoxModel<>();sender.addElement(new Sender(null,"Tất cả người gửi"));sender.addElement(new Sender(actor,selfName==null?"Bạn":selfName));
        senderFilter=ChatStyles.button("Người gửi",false);senderFilter.setName("searchSender");senderFilter.setFont(AppFont.regular(11));senderFilter.putClientProperty("chat.flat",true);senderFilter.setBackground(new Color(0xF5F1ED));senderFilter.setBorder(chipBorder());senderFilter.setBorderPainted(true);senderFilter.setIcon(smallIcon("u09-person",13));senderFilter.setIconTextGap(4);senderFilter.addActionListener(e->showSenderFilter());
        senderHost=ChatStyles.panel(new CardLayout(),ChatStyles.WHITE);senderHost.add(senderFilter,"READY");senderHost.add(new LoadingSkeleton(LoadingSkeleton.Kind.LINE,1),"LOADING");chips.add(senderHost);
        moreSenders=ChatStyles.link("Tải thêm người gửi");moreSenders.setName("searchMoreSenders");moreSenders.setVisible(false);moreSenders.addActionListener(e->loadSenders(false));
        fromDate=new JTextField();toDate=new JTextField();fromDate.setName("searchFrom");toDate.setName("searchTo");fromDate.putClientProperty("JTextField.placeholderText","yyyy-MM-dd");toDate.putClientProperty("JTextField.placeholderText","yyyy-MM-dd");
        dateFilter=ChatStyles.button("Ngày gửi",false);dateFilter.setName("searchDateFilter");dateFilter.putClientProperty("chat.flat",true);dateFilter.setBackground(new Color(0xF5F1ED));dateFilter.setFont(AppFont.regular(11));dateFilter.setBorder(chipBorder());dateFilter.setBorderPainted(true);dateFilter.setIcon(calendarIcon());dateFilter.setIconTextGap(4);dateFilter.addActionListener(e->showDateFilter());chips.add(dateFilter);
        filterRow.add(chips);controls.add(fixed(filterRow,30));controls.add(Box.createVerticalStrut(6));
        resultCount=ChatStyles.label("",12,true,ChatStyles.TEXT);resultCountRow=fixed(resultCount,24);resultCountRow.setVisible(false);controls.add(resultCountRow);notice=ChatStyles.text("",ChatStyles.MUTED);notice.setRows(3);noticeRow=fixed(notice,58);noticeRow.setVisible(false);controls.add(noticeRow);body.add(controls,BorderLayout.NORTH);
        results=new SearchResultRows();JScrollPane scroll=new JScrollPane(results);scroll.getViewport().setBackground(ChatStyles.WHITE);scroll.setBorder(null);scroll.getVerticalScrollBar().setUnitIncrement(20);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);body.add(scroll,BorderLayout.CENTER);
        more=ChatStyles.button("Tải thêm kết quả",false);more.setName("searchMore");more.setVisible(false);more.addActionListener(e->search(false));body.add(more,BorderLayout.SOUTH);dock.add(body);
        keyword.getDocument().addDocumentListener(changes(()->changed(true)));keyword.addActionListener(e->submit(false));
        sender.addListDataListener(new javax.swing.event.ListDataListener(){public void intervalAdded(javax.swing.event.ListDataEvent e){}public void intervalRemoved(javax.swing.event.ListDataEvent e){}public void contentsChanged(javax.swing.event.ListDataEvent e){updateSenderChip();if(!controlsLoading)changed(true);}});
        if(initialKeyword!=null&&!initialKeyword.isBlank()){keyword.setText(initialKeyword);submit(false);}else loadSenders(true);return dock;
    }
    private void changed(){changed(true);}
    private void changed(boolean automatic){
        if(!open||results==null)return;searchDebounce.stop();setNotice("");if(senderHost!=null)((CardLayout)senderHost.getLayout()).show(senderHost,"READY");generation++;senderGeneration++;senderCursor=null;moreSenders.setVisible(false);nextCursor=null;more.setVisible(false);results.removeAll();
        boolean empty=keyword.getText().isBlank()&&appliedFrom.isBlank()&&appliedTo.isBlank()&&(!(sender.getSelectedItem() instanceof Sender person)||person.id()==null);
        setResultCount(empty?"Nhập từ khóa hoặc chọn bộ lọc.":"");
        if(!empty&&automatic){resultSkeleton=new LoadingSkeleton(LoadingSkeleton.Kind.LIST,3);results.add(resultSkeleton);searchDebounce.restart();}
        results.revalidate();results.repaint();
    }
    private com.google.gson.JsonObject criteria(boolean facet){
        var p=new com.google.gson.JsonObject();if(searchConversation==null)throw new IllegalArgumentException("Chọn hội thoại để tìm tin nhắn.");p.addProperty("conversationId",searchConversation);
        p.addProperty("keyword",keyword.getText().trim());
        if(!appliedFrom.isBlank())p.addProperty("fromDate",appliedFrom);if(!appliedTo.isBlank())p.addProperty("toDate",appliedTo);
        Sender selected=(Sender)sender.getSelectedItem();if(!facet&&selected!=null&&selected.id()!=null)p.addProperty("senderId",selected.id());p.addProperty("limit",20);return p;
    }
    public void refresh(){if(open)submit(true);}
    /** A background context reload can discover a stale hit before its click callback returns. */
    public void refreshUnavailable(){if(open){setNotice("Tin không còn hiển thị hoặc quyền đã đổi. Đã làm mới kết quả.");submit(true);}}
    private void submit(boolean keepNotice){
        searchDebounce.stop();if(!open)return;if(!keepNotice)setNotice("");
        try{activeCriteria=criteria(false);activeCommand="MESSAGE_SEARCH";
            boolean any=!keyword.getText().isBlank()||activeCriteria.has("senderId")||activeCriteria.has("fromDate")||activeCriteria.has("toDate");
            if(!any){changed();setResultCount("Nhập từ khóa hoặc chọn bộ lọc.");loadSenders(true);return;}
            search(true);loadSenders(true);
        }catch(RuntimeException error){setNotice(error.getMessage());}
    }
    private void search(boolean first){
        if(!open||activeCriteria==null)return;long request=++generation;var p=activeCriteria.deepCopy();String command=activeCommand;
        if(first){nextCursor=null;results.removeAll();}else if(nextCursor==null)return;
        if(!first)p.addProperty("cursor",nextCursor);more.setEnabled(false);if(first)setResultCount("");
        resultSkeleton=new LoadingSkeleton(LoadingSkeleton.Kind.LIST,3);results.add(resultSkeleton);results.revalidate();results.repaint();
        if(bus==null||!bus.isRemote()){results.remove(resultSkeleton);setNotice("Tìm kiếm cần kết nối server V2.");results.revalidate();results.repaint();return;}
        ChatTasks.run(()->bus.searchPage(command,actor,p),page->{
            if(!open||request!=generation)return;
            results.remove(resultSkeleton);
            for(var e:page.getAsJsonArray("messages")){var hit=e.getAsJsonObject();long id=hit.get("id").getAsLong();
                String text=(hit.get("senderId").getAsLong()==actor?"Bạn: ":"")+hit.get("content").getAsString();
                JButton row=new SearchResultRow(hit.get("senderName").getAsString(),text,GlobalChatSearchPanel.date(hit.get("createdAt").getAsString()),keyword.getText().trim(),false,false);row.setName("searchResult_"+id);
                row.addActionListener(event->{if(jump!=null)jump.accept(hit,error->{if(!open)return;setNotice("Tin không còn hiển thị hoặc quyền đã đổi. Đã làm mới kết quả.");submit(true);});});results.add(row);results.add(Box.createVerticalStrut(6));
            }
            nextCursor=token(page,"nextCursor");more.setVisible(nextCursor!=null);more.setEnabled(true);setResultCount("Tin nhắn ("+(results.getComponentCount()/2)+")");results.revalidate();results.repaint();

        },error->{if(open&&request==generation){results.remove(resultSkeleton);results.revalidate();results.repaint();setNotice(ChatTasks.message(error));setResultCount("Không tải được kết quả");more.setEnabled(true);}});
    }
    private void loadSenders(boolean first){
        if(!open||bus==null||!bus.isRemote())return;com.google.gson.JsonObject p;try{p=criteria(true);}catch(RuntimeException e){return;}
        String key=p.toString();if(!first&&senderCursor==null)return;if(!first)p.addProperty("cursor",senderCursor);long version=++senderGeneration;moreSenders.setEnabled(false);if(first)((CardLayout)senderHost.getLayout()).show(senderHost,"LOADING");
        ChatTasks.run(()->bus.searchPage("MESSAGE_SEARCH_SENDERS",actor,p),page->{
            if(!open||version!=senderGeneration)return;try{if(!criteria(true).toString().equals(key))return;}catch(RuntimeException e){return;}
            Sender oldSelection=(Sender)sender.getSelectedItem();Long selected=oldSelection==null?null:oldSelection.id();controlsLoading=true;
            if(first){sender.removeAllElements();sender.addElement(new Sender(null,"Tất cả người gửi"));sender.addElement(new Sender(actor,selfName==null?"Bạn":selfName));}
            for(var e:page.getAsJsonArray("senders")){var person=e.getAsJsonObject();long id=person.get("id").getAsLong();boolean exists=false;for(int i=0;i<sender.getSize();i++)if(java.util.Objects.equals(sender.getElementAt(i).id(),id)){exists=true;if(id==actor){sender.removeElementAt(i);sender.insertElementAt(new Sender(id,"@"+person.get("username").getAsString()+" · "+person.get("name").getAsString()),i);}break;}if(!exists)sender.addElement(new Sender(id,"@"+person.get("username").getAsString()+" · "+person.get("name").getAsString()));}
            boolean found=false;for(int i=0;i<sender.getSize();i++)if(java.util.Objects.equals(sender.getElementAt(i).id(),selected)){sender.setSelectedItem(sender.getElementAt(i));found=true;}
            if(!found&&selected!=null){sender.addElement(oldSelection);sender.setSelectedItem(oldSelection);}
            controlsLoading=false;updateSenderChip();((CardLayout)senderHost.getLayout()).show(senderHost,"READY");senderCursor=token(page,"nextCursor");moreSenders.setVisible(senderCursor!=null);moreSenders.setEnabled(true);refreshSenderChoices();
        },error->{if(open&&version==senderGeneration){((CardLayout)senderHost.getLayout()).show(senderHost,"READY");moreSenders.setEnabled(true);setNotice(ChatTasks.message(error));}});
    }
    private void setNotice(String text){text=text==null?"Không tải được dữ liệu.":text;notice.setText(text);if(noticeRow!=null){noticeRow.setVisible(!text.isBlank());noticeRow.revalidate();}}
    private void updateSenderChip(){if(senderFilter!=null){Sender person=(Sender)sender.getSelectedItem();senderFilter.setText(person==null||person.id()==null?"Người gửi":senderName(person));senderFilter.setToolTipText(person==null||person.id()==null?"Lọc theo người gửi":person.label());}}
    private String senderName(Sender person){if(person.id()!=null&&person.id()==actor)return "Bạn";int split=person.label().indexOf(" · ");return split<0?person.label():person.label().substring(split+3);}
    private void showSenderFilter(){
        if(senderFilter==null||!senderFilter.isShowing())return;
        if(datePopup!=null)datePopup.setVisible(false);
        senderPopup=filterPopup();int width=Math.max(250,filterRow.getWidth());
        JPanel body=ChatStyles.panel(new BorderLayout(0,8),ChatStyles.WHITE);
        senderFind=new JTextField();senderFind.setName("searchSenderFind");senderFind.setFont(AppFont.regular(11));senderFind.putClientProperty("JTextField.placeholderText","Tìm người gửi");senderFind.putClientProperty("JTextField.leadingIcon",smallIcon("search",13));senderFind.putClientProperty("FlatLaf.style","arc: 28; borderWidth: 0; focusWidth: 0");senderFind.setBackground(new Color(0xF5F3F1));senderFind.setPreferredSize(new Dimension(width-24,32));body.add(senderFind,BorderLayout.NORTH);
        senderChoices=new JList<>();senderChoices.setName("searchSenderChoices");senderChoices.setBackground(ChatStyles.WHITE);senderChoices.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);senderChoices.setFixedCellHeight(42);senderChoices.setFixedCellWidth(width-28);
        senderChoices.setCellRenderer((list,person,index,selected,focus)->{
            JPanel row=ChatStyles.panel(new BorderLayout(10,0),selected?ChatStyles.SOFT:ChatStyles.WHITE);row.setBorder(BorderFactory.createEmptyBorder(6,3,6,3));
            String name=senderName(person);JPanel avatarBox=ChatStyles.panel(new GridBagLayout(),row.getBackground());avatarBox.add(new ChatStyles.Avatar(person.id()!=null&&person.id()==actor&&selfName!=null?selfName:name,24,false));row.add(avatarBox,BorderLayout.WEST);row.add(ChatStyles.label(name,11,false,ChatStyles.TEXT));return row;
        });
        senderFind.getDocument().addDocumentListener(changes(this::refreshSenderChoices));
        senderFind.addActionListener(e->chooseSender());
        senderChoices.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){int index=senderChoices.locationToIndex(e.getPoint());if(index>=0&&senderChoices.getCellBounds(index,index).contains(e.getPoint()))chooseSender();}});
        senderChoices.addKeyListener(new java.awt.event.KeyAdapter(){@Override public void keyPressed(java.awt.event.KeyEvent e){if(e.getKeyCode()==java.awt.event.KeyEvent.VK_ENTER)chooseSender();}});
        JScrollPane scroll=new JScrollPane(senderChoices);scroll.setBorder(null);scroll.getViewport().setBackground(ChatStyles.WHITE);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);scroll.setPreferredSize(new Dimension(width-24,Math.min(168,Math.max(42,(sender.getSize()-1)*42))));body.add(scroll);
        JPanel footer=ChatStyles.panel(new BorderLayout(0,4),ChatStyles.WHITE);footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,ChatStyles.LINE),BorderFactory.createEmptyBorder(5,0,0,0)));
        footer.add(moreSenders,BorderLayout.NORTH);JButton all=ChatStyles.link("Tất cả người gửi");all.setName("searchAllSenders");all.setHorizontalAlignment(SwingConstants.LEFT);all.setFont(AppFont.bold(11));all.setPreferredSize(new Dimension(0,28));all.addActionListener(e->{sender.setSelectedItem(sender.getElementAt(0));senderPopup.setVisible(false);submit(false);});footer.add(all);body.add(footer,BorderLayout.SOUTH);
        senderPopup.add(body);refreshSenderChoices();senderPopup.show(filterRow,0,filterRow.getHeight()+6);SwingUtilities.invokeLater(senderFind::requestFocusInWindow);
    }
    private void refreshSenderChoices(){
        if(senderChoices==null||senderFind==null)return;String query=senderFind.getText().trim().toLowerCase(java.util.Locale.ROOT);DefaultListModel<Sender> model=new DefaultListModel<>();
        for(int i=0;i<sender.getSize();i++){Sender person=sender.getElementAt(i);if(person.id()!=null&&(person.label().toLowerCase(java.util.Locale.ROOT).contains(query)||senderName(person).toLowerCase(java.util.Locale.ROOT).contains(query)))model.addElement(person);}
        senderChoices.setModel(model);
        if(senderPopup!=null&&senderPopup.isVisible()){senderPopup.revalidate();senderPopup.pack();}
    }
    private void chooseSender(){Sender chosen=senderChoices.getSelectedValue();if(chosen==null&&senderChoices.getModel().getSize()>0)chosen=senderChoices.getModel().getElementAt(0);if(chosen!=null){sender.setSelectedItem(chosen);senderPopup.setVisible(false);submit(false);}}
    private void showDateFilter(){
        if(dateFilter==null||!dateFilter.isShowing())return;if(senderPopup!=null)senderPopup.setVisible(false);
        fromDate.setText(appliedFrom);toDate.setText(appliedTo);
        datePopup=filterPopup();
        datePopup.add(new SearchDateFilter(fromDate,toDate,Math.max(240,filterRow.getWidth()-22),()->{
            appliedFrom=fromDate.getText().trim();appliedTo=toDate.getText().trim();
            updateDateChip();changed(false);datePopup.setVisible(false);submit(false);
        }));
        datePopup.show(filterRow,0,filterRow.getHeight()+6);
    }
    private void updateDateChip(){if(dateFilter!=null){boolean active=!appliedFrom.isBlank()||!appliedTo.isBlank();dateFilter.setText(active?"Ngày gửi •":"Ngày gửi");dateFilter.setToolTipText(active?appliedFrom+" → "+appliedTo:"Lọc theo ngày gửi");}}
    private void hideFilters(){if(senderPopup!=null)senderPopup.setVisible(false);if(datePopup!=null)datePopup.setVisible(false);}
    private static JPopupMenu filterPopup(){JPopupMenu popup=new JPopupMenu();popup.setLayout(new BorderLayout());popup.setBackground(ChatStyles.WHITE);popup.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xF0E7DE),3,true),BorderFactory.createEmptyBorder(8,8,8,8)));return popup;}
    private static javax.swing.event.DocumentListener changes(Runnable action){return new javax.swing.event.DocumentListener(){public void insertUpdate(javax.swing.event.DocumentEvent e){action.run();}public void removeUpdate(javax.swing.event.DocumentEvent e){action.run();}public void changedUpdate(javax.swing.event.DocumentEvent e){action.run();}};}
    private static Icon smallIcon(String name,int size){Icon icon=UserDesignAssets.icon(name);return new Icon(){public int getIconWidth(){return size;}public int getIconHeight(){return size;}public void paintIcon(Component c,Graphics graphics,int x,int y){Graphics2D g=(Graphics2D)graphics.create();g.translate(x,y);g.scale((double)size/icon.getIconWidth(),(double)size/icon.getIconHeight());icon.paintIcon(c,g,0,0);g.dispose();}};}
    private static javax.swing.border.Border chipBorder(){return new javax.swing.border.AbstractBorder(){
        @Override public Insets getBorderInsets(Component c){return new Insets(0,3,0,15);}
        @Override public Insets getBorderInsets(Component c,Insets insets){insets.set(0,3,0,15);return insets;}
        @Override public void paintBorder(Component c,Graphics graphics,int x,int y,int width,int height){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(ChatStyles.ACCENT);int right=x+width-7,middle=y+height/2;g.drawLine(right-5,middle-1,right-2,middle+2);g.drawLine(right-2,middle+2,right+1,middle-1);g.dispose();}
    };}
    static Icon calendarIcon(){return new Icon(){public int getIconWidth(){return 13;}public int getIconHeight(){return 13;}public void paintIcon(Component c,Graphics graphics,int x,int y){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.translate(x,y);g.setColor(ChatStyles.ACCENT);g.drawRoundRect(1,2,10,9,2,2);g.drawLine(1,5,11,5);g.drawLine(4,0,4,3);g.drawLine(8,0,8,3);g.dispose();}};}
    private void setResultCount(String text){resultCount.setText(text);if(resultCountRow!=null){resultCountRow.setVisible(!text.isBlank());resultCountRow.revalidate();}}
    private static String token(com.google.gson.JsonObject p,String field){var v=p.get(field);return v==null||v.isJsonNull()?null:v.getAsString();}
    private static String html(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\n","<br>");}
    public void showEmptyPresentation(boolean empty){if(resultCount!=null)setResultCount("Nhập từ khóa hoặc chọn bộ lọc.");}
    public void showDialog(JFrame parent){JDialog d=new JDialog(parent,"Tìm kiếm",true);d.setContentPane(createPanel(d::dispose));d.setSize(336,740);d.setLocationRelativeTo(parent);d.setVisible(true);closePopover();}
    public void closePopover(){open=false;generation++;senderGeneration++;searchDebounce.stop();hideFilters();}
    public void resume(){if(results!=null){open=true;generation++;senderGeneration++;submit(true);}}

    /** Thanh chọn chỉ thay đổi hình thức chọn của GUI; các callback chỉ mở/đóng UI. */
    public JPanel createSelectionToolbar(int count, boolean allOwn, Runnable cancel, Runnable delete, Runnable recall) {
        JPanel toolbar = ChatStyles.panel(new BorderLayout(0, 14), ChatStyles.WHITE);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(16, 16, 28, 16)));
        JPanel heading = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        heading.add(ChatStyles.label("Đã chọn " + count + " tin nhắn", 13, true, ChatStyles.TEXT), BorderLayout.WEST);
        JButton stop = textButton("Hủy chọn"); stop.addActionListener(event -> cancel.run());
        heading.add(stop, BorderLayout.EAST); toolbar.add(heading, BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new GridLayout(1, 2, 16, 0), ChatStyles.WHITE);
        JButton remove = ChatStyles.button("Xóa phía tôi", true); remove.setEnabled(count > 0);
        remove.addActionListener(event -> delete.run()); actions.add(remove);
        if (allOwn && count > 0) {
            JButton undo = ChatStyles.button("Thu hồi", true); undo.addActionListener(event -> recall.run()); actions.add(undo);
        } else actions.add(ChatStyles.label("Chỉ thu hồi tin bạn gửi và chưa thu hồi.", 11, false, ChatStyles.MUTED));
        toolbar.add(actions, BorderLayout.CENTER);
        return toolbar;
    }

    public JCheckBox createSelectionBox() {
        JCheckBox checkbox = new JCheckBox();
        checkbox.setOpaque(false);
        checkbox.setIcon(checkIcon(false)); checkbox.setSelectedIcon(checkIcon(true));
        checkbox.setPreferredSize(new Dimension(20, 20)); checkbox.setBorder(BorderFactory.createEmptyBorder());
        checkbox.getAccessibleContext().setAccessibleName("Chọn tin nhắn");
        return checkbox;
    }

    public javax.swing.border.Border selectionOutline() { return outline(ChatStyles.ACCENT); }

    private Icon checkIcon(boolean selected) {
        return new Icon() {
            public int getIconWidth() { return 18; }
            public int getIconHeight() { return 18; }
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? ChatStyles.PEACH : ChatStyles.WHITE); g.fillRoundRect(x, y, 18, 18, 5, 5);
                g.setColor(selected ? ChatStyles.ACCENT : ChatStyles.LINE); g.drawRoundRect(x, y, 18, 18, 5, 5);
                if (selected) {
                    g.setColor(ChatStyles.TEXT); g.drawLine(x + 4, y + 9, x + 7, y + 12); g.drawLine(x + 7, y + 12, x + 13, y + 6);
                }
                g.dispose();
            }
        };
    }

    /** Hộp xác nhận chỉ có nút đóng/quay lại; nút xác nhận chưa gắn xử lý dữ liệu. */
    public void showConfirmation(Component anchor, Confirmation kind, String conversation, String excerpt) {
        showConfirmation(anchor,kind,conversation,excerpt,null,()->{});
    }
    public void showConfirmation(Component anchor,Confirmation kind,String conversation,String excerpt,
                                 java.util.function.Supplier<java.util.concurrent.CompletableFuture<com.google.gson.JsonObject>> mutation,Runnable success){
        Window owner = SwingUtilities.getWindowAncestor(anchor);
        boolean recall = kind == Confirmation.RECALL, clear = kind == Confirmation.CLEAR_HISTORY;
        String title = clear ? "Xóa toàn bộ lịch sử?" : recall ? "Thu hồi tin nhắn?" : "Xóa tin nhắn phía tôi?";
        String action = clear ? "Xóa toàn bộ" : recall ? "Thu hồi" : "Xóa phía tôi";
        JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.getRootPane().putClientProperty("u10.mutation",true);
        dialog.setUndecorated(true); dialog.setBackground(new Color(0, 0, 0, 0));
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new BorderLayout(0, 18), ChatStyles.WHITE, true, 28);
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        JPanel top = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
        top.add(ChatStyles.label(title, 22, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton close = ChatStyles.iconButton("close", 18, 22, "Đóng", ChatStyles.WHITE);
        close.addActionListener(event -> dialog.dispose()); top.add(close, BorderLayout.EAST); panel.add(top, BorderLayout.NORTH);
        JPanel details = vertical();
        details.add(ChatStyles.label(conversation, 14, true, ChatStyles.TEXT)); details.add(Box.createVerticalStrut(14));
        JTextArea description = ChatStyles.text(clear ? "Chỉ xóa toàn bộ lịch sử của bạn trong hội thoại này.\nTin nhắn phía người khác vẫn được giữ."
                : recall ? "Chỉ thu hồi tin do bạn gửi.\nMọi người sẽ thấy thông báo thay cho nội dung cũ."
                : "Chỉ bạn không còn thấy các tin nhắn đã chọn.\nNhững người khác vẫn xem được nội dung.", ChatStyles.MUTED);
        description.setFont(AppFont.regular(12)); details.add(fixed(description, 40));
        details.add(Box.createVerticalStrut(16));
        ChatStyles.RoundedPanel preview = new ChatStyles.RoundedPanel(new BorderLayout(12, 8), clear ? ChatStyles.SOFT : ChatStyles.CANVAS, !clear);
        preview.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        if (clear) {
            preview.add(new JLabel(UserDesignAssets.icon("u10-warning")), BorderLayout.WEST);
            preview.add(ChatStyles.label("Bạn không thể khôi phục lịch sử đã xóa.", 12, false, ChatStyles.ACCENT), BorderLayout.CENTER);
            preview.add(ChatStyles.label("Thao tác này không xóa cuộc trò chuyện của người khác.", 11, false, ChatStyles.MUTED), BorderLayout.SOUTH);
        } else {
            JTextArea text = ChatStyles.text(excerpt, ChatStyles.TEXT); text.setFont(AppFont.regular(11)); text.setRows(3);
            preview.add(text, BorderLayout.CENTER);
        }
        details.add(fixed(preview, clear ? 64 : 74)); details.add(Box.createVerticalGlue()); panel.add(details, BorderLayout.CENTER);
        JPanel actions = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
        JButton back = ChatStyles.button("Quay lại", false); back.setForeground(ChatStyles.TEXT);
        back.addActionListener(event -> dialog.dispose());
        JButton confirm = ChatStyles.button(action, true);
        confirm.setEnabled(mutation!=null);
        confirm.addActionListener(event->{
            confirm.setEnabled(false);
            try{mutation.get().whenComplete((result,error)->SwingUtilities.invokeLater(()->{
                if(error==null){success.run();dialog.dispose();}
                else if(dialog.isDisplayable()){Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();description.setText(cause.getMessage());description.setForeground(ChatStyles.ERROR);confirm.setText("Thử lại");confirm.setEnabled(true);}
            }));}catch(RuntimeException error){description.setText(error.getMessage());confirm.setEnabled(true);}
        });
        if (!recall) { confirm.setBackground(ChatStyles.ERROR); confirm.setForeground(ChatStyles.WHITE); }
        GridBagConstraints constraints = new GridBagConstraints(); constraints.fill = GridBagConstraints.BOTH;
        constraints.weightx = 1; constraints.gridx = 0; constraints.insets = new Insets(0, 0, 0, 16); actions.add(back, constraints);
        constraints.weightx = 2; constraints.gridx = 1; constraints.insets = new Insets(0, 0, 0, 0); actions.add(confirm, constraints);
        actions.setPreferredSize(new Dimension(0, 40)); panel.add(actions, BorderLayout.SOUTH);
        dialog.setContentPane(panel);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(536, 354); dialog.setLocationRelativeTo(anchor);
        JRootPane root = owner instanceof RootPaneContainer container ? container.getRootPane() : null;
        Component oldGlass = root == null ? null : root.getGlassPane();
        boolean oldVisible = oldGlass != null && oldGlass.isVisible();
        if (root != null) {
            Rectangle area = SwingUtilities.convertRectangle(anchor.getParent(), anchor.getBounds(), root);
            JComponent shade = new JComponent() {
                @Override protected void paintComponent(Graphics graphics) {
                    graphics.setColor(new Color(48, 37, 31, 55)); graphics.fillRect(area.x, area.y, area.width, area.height);
                }
            };
            root.setGlassPane(shade); shade.setVisible(true);
        }
        try { dialog.setVisible(true); }
        finally { if (root != null && oldGlass != null) { root.setGlassPane(oldGlass); oldGlass.setVisible(oldVisible); } }
    }

    private static JPanel vertical() {
        return new Column();
    }
    private static final class Column extends JPanel implements Scrollable {
        Column() { setBackground(ChatStyles.WHITE); setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setAlignmentX(Component.LEFT_ALIGNMENT); }
        @Override protected void addImpl(Component component, Object constraints, int index) {
            if (component instanceof JComponent child) child.setAlignmentX(Component.LEFT_ALIGNMENT);
            super.addImpl(component, constraints, index);
        }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 20; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(20, visible.height - 20); }
    }
    private static JPanel fixed(JComponent component, int height) {
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        row.setOpaque(false);
        row.add(component); row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(0, height)); row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        row.setMinimumSize(new Dimension(0,height));
        return row;
    }
    private static JPanel rule() {
        JPanel line = ChatStyles.panel(null, ChatStyles.LINE);
        line.setAlignmentX(Component.LEFT_ALIGNMENT); line.setPreferredSize(new Dimension(0, 1));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1)); return line;
    }
    private static JButton textButton(String title) {
        JButton button = ChatStyles.link(title); button.setFont(AppFont.bold(11));
        button.setHorizontalAlignment(SwingConstants.LEFT); return button;
    }
    private static JLabel centerLabel(String text, boolean bold) {
        JLabel label = ChatStyles.label(text, 10, bold, ChatStyles.MUTED);
        label.setHorizontalAlignment(SwingConstants.CENTER); return label;
    }
    private static javax.swing.border.Border outline(Color color) {
        return new javax.swing.border.AbstractBorder() {
            @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
                Graphics2D g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color); g.drawRoundRect(x, y, width - 1, height - 1, 16, 16); g.dispose();
            }
        };
    }
}
