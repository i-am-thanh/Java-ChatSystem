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
    private JPanel results;
    private JTextField keyword,fromDate,toDate;
    private JComboBox<String> scope;
    private JComboBox<Sender> sender;
    private JLabel resultCount;
    private JTextArea notice;
    private JButton more,moreSenders;
    private String nextCursor,senderCursor;
    private com.google.gson.JsonObject activeCriteria;
    private String activeCommand;
    private record Sender(Long id,String label){public String toString(){return label;}}
    public MessageSearchDeletePanel(User user){}
    public void bind(vn.chat.user.bus.ChatBUS bus,long actor,java.util.function.Supplier<Long> conversation,
                     java.util.function.BiConsumer<com.google.gson.JsonObject,java.util.function.Consumer<Throwable>> jump){this.bus=bus;this.actor=actor;this.conversation=conversation;this.jump=jump;}
    public long version(){return generation;}
    public JPanel createPanel(Runnable onClose){
        open=true;generation++;senderGeneration++;nextCursor=null;senderCursor=null;
        JPanel dock=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);dock.setPreferredSize(new Dimension(320,0));dock.setMinimumSize(new Dimension(300,0));dock.setBorder(BorderFactory.createMatteBorder(0,1,0,0,ChatStyles.LINE));dock.setName("messageSearch");
        JPanel heading=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);heading.setPreferredSize(new Dimension(320,86));heading.setBorder(BorderFactory.createEmptyBorder(0,14,0,14));
        heading.add(ChatStyles.label("Tìm kiếm tin nhắn",16,true,ChatStyles.TEXT));JButton close=ChatStyles.iconButton("close",22,24,"Đóng tìm kiếm",ChatStyles.WHITE);close.addActionListener(e->onClose.run());heading.add(close,BorderLayout.EAST);dock.add(heading,BorderLayout.NORTH);
        JPanel body=ChatStyles.panel(new BorderLayout(0,10),ChatStyles.WHITE);body.setBorder(BorderFactory.createEmptyBorder(12,14,12,14));JPanel controls=vertical();
        keyword=new JTextField();keyword.setName("searchKeyword");keyword.putClientProperty("JTextField.placeholderText","Từ khóa (phân biệt dấu)");controls.add(fixed(keyword,34));controls.add(Box.createVerticalStrut(8));
        scope=new JComboBox<>(new String[]{"Hội thoại này","Mọi chat plaintext (server)","Mọi nhóm E2EE đã giải mã (máy này)"});scope.setName("searchScope");if(conversation==null||conversation.get()==null)scope.setSelectedIndex(1);controls.add(fixed(scope,32));
        controls.add(Box.createVerticalStrut(8));controls.add(ChatStyles.label("Người gửi",11,false,ChatStyles.MUTED));
        sender=new JComboBox<>();sender.setName("searchSender");sender.addItem(new Sender(null,"Tất cả người gửi"));controls.add(fixed(sender,32));
        moreSenders=ChatStyles.link("Tải thêm người gửi");moreSenders.setName("searchMoreSenders");moreSenders.setVisible(false);moreSenders.addActionListener(e->loadSenders(false));controls.add(fixed(moreSenders,22));
        controls.add(ChatStyles.label("Ngày gửi · yyyy-MM-dd",11,false,ChatStyles.MUTED));JPanel dates=ChatStyles.panel(new GridLayout(1,2,6,0),ChatStyles.WHITE);
        fromDate=new JTextField();toDate=new JTextField();fromDate.setName("searchFrom");toDate.setName("searchTo");fromDate.putClientProperty("JTextField.placeholderText","Từ ngày");toDate.putClientProperty("JTextField.placeholderText","Đến ngày");dates.add(fromDate);dates.add(toDate);controls.add(fixed(dates,32));
        JButton find=ChatStyles.button("Tìm",true);find.setName("searchSubmit");find.addActionListener(e->submit(false));controls.add(Box.createVerticalStrut(8));controls.add(fixed(find,32));
        resultCount=ChatStyles.label("",12,true,ChatStyles.TEXT);controls.add(fixed(resultCount,24));notice=ChatStyles.text("Nhập từ khóa hoặc chọn bộ lọc. Không tìm nội dung nhóm E2EE trên server.",ChatStyles.MUTED);notice.setRows(3);controls.add(fixed(notice,58));body.add(controls,BorderLayout.NORTH);
        results=vertical();JScrollPane scroll=new JScrollPane(results);scroll.setBorder(null);scroll.getVerticalScrollBar().setUnitIncrement(20);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);body.add(scroll,BorderLayout.CENTER);
        more=ChatStyles.button("Tải thêm kết quả",false);more.setName("searchMore");more.setVisible(false);more.addActionListener(e->search(false));body.add(more,BorderLayout.SOUTH);dock.add(body);
        javax.swing.event.DocumentListener changed=new javax.swing.event.DocumentListener(){public void insertUpdate(javax.swing.event.DocumentEvent e){changed();}public void removeUpdate(javax.swing.event.DocumentEvent e){changed();}public void changedUpdate(javax.swing.event.DocumentEvent e){changed();}};
        for(JTextField field:new JTextField[]{keyword,fromDate,toDate}){field.getDocument().addDocumentListener(changed);field.addActionListener(e->submit(false));}
        sender.addActionListener(e->{if(!controlsLoading)changed();});scope.addActionListener(e->{changed();loadSenders(true);});
        loadSenders(true);return dock;
    }
    private void changed(){if(!open||results==null)return;generation++;senderGeneration++;senderCursor=null;moreSenders.setVisible(false);nextCursor=null;more.setVisible(false);results.removeAll();boolean empty=keyword.getText().isBlank()&&fromDate.getText().isBlank()&&toDate.getText().isBlank()&&(!(sender.getSelectedItem() instanceof Sender person)||person.id()==null);resultCount.setText(empty?"Nhập từ khóa hoặc chọn bộ lọc.":"Nhấn Tìm để áp dụng bộ lọc.");results.revalidate();results.repaint();}
    private com.google.gson.JsonObject criteria(boolean facet){
        var p=new com.google.gson.JsonObject();if(scope.getSelectedIndex()==0){Long id=conversation.get();if(id==null)throw new IllegalArgumentException("Chọn hội thoại hoặc tìm mọi cuộc trò chuyện.");p.addProperty("conversationId",id);}
        if(scope.getSelectedIndex()==2)p.addProperty("localE2ee",true);
        p.addProperty("keyword",keyword.getText().trim());
        if(!fromDate.getText().isBlank())p.addProperty("fromDate",fromDate.getText().trim());if(!toDate.getText().isBlank())p.addProperty("toDate",toDate.getText().trim());
        Sender selected=(Sender)sender.getSelectedItem();if(!facet&&selected!=null&&selected.id()!=null)p.addProperty("senderId",selected.id());p.addProperty("limit",20);return p;
    }
    public void refresh(){if(open)submit(true);}
    /** A background context reload can discover a stale hit before its click callback returns. */
    public void refreshUnavailable(){if(open){notice.setText("Tin không còn hiển thị hoặc quyền đã đổi. Đã làm mới kết quả.");submit(true);}}
    private void submit(boolean keepNotice){
        if(!open)return;if(!keepNotice)notice.setText("Không tìm nội dung nhóm E2EE trên server.");
        try{activeCriteria=criteria(false);activeCommand=scope.getSelectedIndex()==0?"MESSAGE_SEARCH":"MESSAGE_SEARCH_ALL";
            boolean any=!keyword.getText().isBlank()||activeCriteria.has("senderId")||activeCriteria.has("fromDate")||activeCriteria.has("toDate");
            if(!any){changed();resultCount.setText("Nhập từ khóa hoặc chọn bộ lọc.");loadSenders(true);return;}
            search(true);loadSenders(true);
        }catch(RuntimeException error){notice.setText(error.getMessage());}
    }
    private void search(boolean first){
        if(!open||activeCriteria==null)return;long request=++generation;var p=activeCriteria.deepCopy();String command=activeCommand;
        if(first){nextCursor=null;results.removeAll();}else if(nextCursor==null)return;
        if(!first)p.addProperty("cursor",nextCursor);more.setEnabled(false);resultCount.setText("Đang tìm…");
        if(bus==null||!bus.isRemote()){notice.setText("Tìm kiếm cần kết nối server V2.");return;}
        ChatTasks.run(()->bus.searchPage(command,actor,p),page->{
            if(!open||request!=generation)return;
            for(var e:page.getAsJsonArray("messages")){var hit=e.getAsJsonObject();long id=hit.get("id").getAsLong();JButton row=new JButton();row.setName("searchResult_"+id);row.setHorizontalAlignment(SwingConstants.LEFT);
                String text=hit.get("content").getAsString();if(text.length()>180)text=text.substring(0,180)+"…";
                row.setText("<html><b>"+html(hit.get("senderName").getAsString())+"</b><br>"+html(hit.get("conversationTitle").getAsString())+"<br>"+html(text)+"</html>");row.setPreferredSize(new Dimension(270,112));row.setMaximumSize(new Dimension(Integer.MAX_VALUE,112));
                row.addActionListener(event->{if(jump!=null)jump.accept(hit,error->{if(!open)return;notice.setText("Tin không còn hiển thị hoặc quyền đã đổi. Đã làm mới kết quả.");submit(true);});});results.add(row);results.add(Box.createVerticalStrut(6));
            }
            nextCursor=token(page,"nextCursor");more.setVisible(nextCursor!=null);more.setEnabled(true);resultCount.setText("Đã tải "+(results.getComponentCount()/2)+" tin");results.revalidate();results.repaint();
            if(page.has("localE2ee"))notice.setText("Tìm tại máy: chỉ lịch sử đã giải mã. Từ khóa không được gửi tới server; nhảy tới tin sẽ kiểm tra lại khả năng hiển thị.");
        },error->{if(open&&request==generation){notice.setText(ChatTasks.message(error));resultCount.setText("Không tải được kết quả");more.setEnabled(true);}});
    }
    private void loadSenders(boolean first){
        if(!open||bus==null||!bus.isRemote())return;com.google.gson.JsonObject p;try{p=criteria(true);}catch(RuntimeException e){return;}
        String key=p.toString();if(!first&&senderCursor==null)return;if(!first)p.addProperty("cursor",senderCursor);long version=++senderGeneration;moreSenders.setEnabled(false);
        ChatTasks.run(()->bus.searchPage("MESSAGE_SEARCH_SENDERS",actor,p),page->{
            if(!open||version!=senderGeneration)return;try{if(!criteria(true).toString().equals(key))return;}catch(RuntimeException e){return;}
            Sender oldSelection=(Sender)sender.getSelectedItem();Long selected=oldSelection==null?null:oldSelection.id();controlsLoading=true;
            if(first){sender.removeAllItems();sender.addItem(new Sender(null,"Tất cả người gửi"));}
            for(var e:page.getAsJsonArray("senders")){var person=e.getAsJsonObject();long id=person.get("id").getAsLong();boolean exists=false;for(int i=0;i<sender.getItemCount();i++)if(java.util.Objects.equals(sender.getItemAt(i).id(),id)){exists=true;break;}if(!exists)sender.addItem(new Sender(id,"@"+person.get("username").getAsString()+" · "+person.get("name").getAsString()));}
            boolean found=false;for(int i=0;i<sender.getItemCount();i++)if(java.util.Objects.equals(sender.getItemAt(i).id(),selected)){sender.setSelectedIndex(i);found=true;}
            if(!found&&selected!=null){sender.addItem(oldSelection);sender.setSelectedItem(oldSelection);}
            controlsLoading=false;senderCursor=token(page,"nextCursor");moreSenders.setVisible(senderCursor!=null);moreSenders.setEnabled(true);
        },error->{if(open&&version==senderGeneration){moreSenders.setEnabled(true);notice.setText(ChatTasks.message(error));}});
    }
    private static String token(com.google.gson.JsonObject p,String field){var v=p.get(field);return v==null||v.isJsonNull()?null:v.getAsString();}
    private static String html(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\n","<br>");}
    public void showEmptyPresentation(boolean empty){if(resultCount!=null)resultCount.setText("Nhập từ khóa hoặc chọn bộ lọc.");}
    public void showDialog(JFrame parent){JDialog d=new JDialog(parent,"Tìm kiếm",true);d.setContentPane(createPanel(d::dispose));d.setSize(336,740);d.setLocationRelativeTo(parent);d.setVisible(true);closePopover();}
    public void closePopover(){open=false;generation++;senderGeneration++;}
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
        } else actions.add(ChatStyles.label("Chỉ thu hồi được tin do bạn gửi.", 11, false, ChatStyles.MUTED));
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
