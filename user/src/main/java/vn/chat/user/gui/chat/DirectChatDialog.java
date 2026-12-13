package vn.chat.user.gui.chat;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.bus.ChatBUS.Participant;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.function.LongConsumer;

/** Styled contact picker; server operations remain off the EDT. */
final class DirectChatDialog extends JDialog {
    private final ChatBUS bus;
    private final long actor;
    private final LongConsumer opened;
    private final JTextField username=new JTextField();
    private final DefaultListModel<Participant> contacts=new DefaultListModel<>();
    private final JList<Participant> friends=new JList<>(contacts);
    private final JPanel cards=ChatStyles.panel(new CardLayout(),ChatStyles.WHITE);
    private final JLabel count=ChatStyles.label("Bạn bè",12,true,ChatStyles.TEXT);
    private final JTextArea error=ChatStyles.text("",ChatStyles.ERROR);
    private final JButton open=ChatStyles.button("Mở trò chuyện",true);
    private boolean opening;

    DirectChatDialog(Window owner,ChatBUS bus,long actor,LongConsumer opened) {
        super(owner,"Trò chuyện mới",ModalityType.APPLICATION_MODAL);
        this.bus=bus;this.actor=actor;this.opened=opened;
        setName("directChatDialog");setDefaultCloseOperation(DISPOSE_ON_CLOSE);setUndecorated(true);setBackground(new Color(0,0,0,0));
        ChatStyles.RoundedPanel root=new ChatStyles.RoundedPanel(new BorderLayout(),ChatStyles.WHITE,true,24);
        root.setBorder(BorderFactory.createEmptyBorder(1,1,1,1));setContentPane(root);
        JPanel header=ChatStyles.panel(new BorderLayout(12,0),ChatStyles.WHITE);header.setOpaque(false);
        header.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,ChatStyles.LINE),BorderFactory.createEmptyBorder(20,24,18,20)));
        JLabel title=ChatStyles.label("Trò chuyện mới",18,true,ChatStyles.TEXT);header.add(title);
        JButton close=ChatStyles.iconButton("close",18,30,"Đóng",ChatStyles.WHITE);close.setName("directClose");close.addActionListener(e->dispose());header.add(close,BorderLayout.EAST);root.add(header,BorderLayout.NORTH);

        JPanel center=ChatStyles.panel(new BorderLayout(0,14),ChatStyles.WHITE);center.setBorder(BorderFactory.createEmptyBorder(18,24,16,24));
        JPanel input=ChatStyles.panel(new BorderLayout(0,10),ChatStyles.WHITE);
        input.add(ChatStyles.label("Chọn một người bạn để bắt đầu trò chuyện",12,false,ChatStyles.MUTED),BorderLayout.NORTH);
        username.setName("directUsername");username.setFont(AppFont.regular(12));ChatStyles.styleSearchField(username);
        username.putClientProperty("JTextField.placeholderText","Nhập username hoặc chọn bạn bên dưới");username.setPreferredSize(new Dimension(0,42));
        username.getAccessibleContext().setAccessibleName("Username người muốn trò chuyện");input.add(username);center.add(input,BorderLayout.NORTH);

        friends.setName("directFriends");friends.setBackground(ChatStyles.WHITE);friends.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);friends.setFixedCellHeight(64);
        friends.setCellRenderer((list,person,index,selected,focus)->contactRow(person,selected));
        friends.addListSelectionListener(e->{if(!e.getValueIsAdjusting()&&friends.getSelectedValue()!=null)username.setText(friends.getSelectedValue().username());});
        friends.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){if(e.getClickCount()==2){int index=friends.locationToIndex(e.getPoint());if(index>=0&&friends.getCellBounds(index,index).contains(e.getPoint())&&open.isEnabled())open.doClick();}}});
        JScrollPane scroll=new JScrollPane(friends);scroll.setBorder(null);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);scroll.getViewport().setBackground(ChatStyles.WHITE);scroll.getVerticalScrollBar().setUnitIncrement(20);
        cards.add(scroll,"READY");cards.add(new LoadingSkeleton(LoadingSkeleton.Kind.LIST,3),"LOADING");
        JLabel empty=ChatStyles.label("Bạn chưa có bạn bè.",12,false,ChatStyles.MUTED);empty.setHorizontalAlignment(SwingConstants.CENTER);cards.add(empty,"EMPTY");
        JLabel failed=ChatStyles.label("Không tải được danh sách bạn bè.",12,false,ChatStyles.ERROR);failed.setHorizontalAlignment(SwingConstants.CENTER);cards.add(failed,"ERROR");
        JPanel people=ChatStyles.panel(new BorderLayout(0,8),ChatStyles.WHITE);people.add(count,BorderLayout.NORTH);people.add(cards);center.add(people);
        JTextArea hint=ChatStyles.text("Bạn cũng có thể nhập username để mở lại một cuộc trò chuyện cũ.",ChatStyles.MUTED);hint.setFont(AppFont.regular(11));center.add(hint,BorderLayout.SOUTH);root.add(center);

        JPanel footer=ChatStyles.panel(new BorderLayout(0,10),ChatStyles.WHITE);footer.setOpaque(false);footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,ChatStyles.LINE),BorderFactory.createEmptyBorder(14,24,18,24)));
        error.setName("directError");error.setFont(AppFont.regular(11));error.setVisible(false);footer.add(error,BorderLayout.NORTH);
        JPanel actions=ChatStyles.panel(new FlowLayout(FlowLayout.RIGHT,8,0),ChatStyles.WHITE);
        JButton cancel=ChatStyles.button("Hủy",false);cancel.setName("directCancel");cancel.setPreferredSize(new Dimension(88,38));cancel.addActionListener(e->dispose());
        open.setName("directOpen");open.setFont(AppFont.bold(12));open.setPreferredSize(new Dimension(144,38));open.setEnabled(false);open.addActionListener(e->openConversation());actions.add(cancel);actions.add(open);footer.add(actions);root.add(footer,BorderLayout.SOUTH);
        username.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){public void insertUpdate(javax.swing.event.DocumentEvent e){changed();}public void removeUpdate(javax.swing.event.DocumentEvent e){changed();}public void changedUpdate(javax.swing.event.DocumentEvent e){changed();}});
        getRootPane().setDefaultButton(open);getRootPane().registerKeyboardAction(e->dispose(),KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
        setSize(460,530);setLocationRelativeTo(owner);
        ((CardLayout)cards.getLayout()).show(cards,"LOADING");
        ChatTasks.run(()->bus.getDirectContacts(actor),items->{if(!isDisplayable())return;items.forEach(contacts::addElement);count.setText("Bạn bè ("+items.size()+")");((CardLayout)cards.getLayout()).show(cards,items.isEmpty()?"EMPTY":"READY");},failure->{if(isDisplayable())((CardLayout)cards.getLayout()).show(cards,"ERROR");});
        addWindowListener(new WindowAdapter(){@Override public void windowOpened(WindowEvent e){username.requestFocusInWindow();}});
    }
    private static JPanel contactRow(Participant person,boolean selected){
        ChatStyles.RoundedPanel row=new ChatStyles.RoundedPanel(new BorderLayout(12,0),selected?ChatStyles.SOFT:ChatStyles.WHITE,false,16);
        row.setBorder(BorderFactory.createEmptyBorder(10,8,10,8));row.add(new ChatStyles.Avatar(person.name(),38,false),BorderLayout.WEST);
        JPanel labels=ChatStyles.panel(new GridLayout(2,1,0,2),selected?ChatStyles.SOFT:ChatStyles.WHITE);
        labels.add(ChatStyles.label(person.name(),12,true,ChatStyles.TEXT));labels.add(ChatStyles.label("@"+person.username(),11,false,ChatStyles.MUTED));row.add(labels);
        String state=person.status()!=AccountStatus.ACTIVE?"Không khả dụng":person.online()?"Online":"Offline";
        JLabel status=ChatStyles.label(state,10,false,person.online()&&person.status()==AccountStatus.ACTIVE?ChatStyles.GREEN:ChatStyles.MUTED);row.add(status,BorderLayout.EAST);return row;
    }
    private void changed(){open.setEnabled(!opening&&!username.getText().isBlank());error.setVisible(false);revalidate();}
    private void openConversation(){
        String value=username.getText().trim();if(opening||value.isEmpty())return;
        opening=true;open.setEnabled(false);open.setText("Đang mở…");username.setEnabled(false);friends.setEnabled(false);error.setVisible(false);
        ChatTasks.run(()->bus.openDirectConversation(actor,value).getId(),id->{if(!isDisplayable())return;dispose();opened.accept(id);},failure->{
            if(!isDisplayable())return;opening=false;open.setText("Mở trò chuyện");username.setEnabled(true);friends.setEnabled(true);open.setEnabled(!username.getText().isBlank());error.setText(ChatTasks.message(failure));error.setVisible(true);getContentPane().revalidate();
        });
    }
}
