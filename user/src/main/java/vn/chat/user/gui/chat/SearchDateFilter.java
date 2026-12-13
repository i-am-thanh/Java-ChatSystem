package vn.chat.user.gui.chat;

import vn.chat.common.ui.AppFont;
import javax.swing.*;
import java.awt.*;
import java.time.*;

/** Local date drafts only; the owning search commits them when Apply is pressed. */
final class SearchDateFilter extends JPanel {
    private final JTextField from, to;
    private final Runnable apply;
    private final int width;
    private YearMonth month;
    private LocalDate picked;
    private final JLabel error = ChatStyles.label("",10,false,ChatStyles.ERROR);

    SearchDateFilter(JTextField from,JTextField to,int width,Runnable apply) {
        super(new BorderLayout(0,10));this.from=from;this.to=to;this.width=width;this.apply=apply;
        setBackground(ChatStyles.WHITE);range();
    }
    private JPanel column(){JPanel p=new JPanel(){
        @Override protected void addImpl(Component child,Object constraints,int index){
            if(child instanceof JComponent component)component.setAlignmentX(LEFT_ALIGNMENT);
            super.addImpl(child,constraints,index);
        }
    };p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));p.setBackground(ChatStyles.WHITE);return p;}
    private JButton button(String text,String name,Runnable action){
        JButton b=ChatStyles.button(text,false);b.setName(name);b.setFont(AppFont.regular(11));
        b.putClientProperty("chat.flat",true);b.setAlignmentX(LEFT_ALIGNMENT);b.setMaximumSize(new Dimension(Integer.MAX_VALUE,36));
        b.addActionListener(e->action.run());return b;
    }
    private void showView(JComponent body){removeAll();add(body);setPreferredSize(new Dimension(width,body.getPreferredSize().height));revalidate();repaint();
        if(getParent() instanceof JPopupMenu popup&&popup.isVisible())popup.pack();}
    private void range(){
        JPanel body=column();JButton suggestions=button("Gợi ý thời gian   →","searchDateSuggestions",this::suggestions);suggestions.setHorizontalAlignment(SwingConstants.LEFT);body.add(suggestions);
        body.add(new JSeparator());body.add(Box.createVerticalStrut(12));body.add(ChatStyles.label("Chọn khoảng thời gian",11,true,ChatStyles.TEXT));body.add(Box.createVerticalStrut(10));
        JPanel fields=new JPanel(new GridLayout(1,2,8,0));fields.setOpaque(false);fields.setMaximumSize(new Dimension(Integer.MAX_VALUE,36));
        fields.add(dateField(from,"Từ ngày","searchFromCalendar"));fields.add(dateField(to,"Đến ngày","searchToCalendar"));body.add(fields);
        body.add(error);body.add(Box.createVerticalStrut(10));
        JButton commit=button("Áp dụng","searchDateApply",()->{try{LocalDate a=parse(from),b=parse(to);if(a!=null&&b!=null&&a.isAfter(b))throw new IllegalArgumentException();apply.run();}catch(RuntimeException ex){error.setText("Khoảng ngày không hợp lệ (yyyy-MM-dd).");revalidate();}});
        commit.setBackground(ChatStyles.SOFT);commit.setForeground(ChatStyles.TEXT);commit.setFont(AppFont.bold(11));body.add(commit);
        JButton reset=button("Xóa ngày đã chọn","searchDateClear",()->{from.setText("");to.setText("");apply.run();});reset.setForeground(ChatStyles.ACCENT);body.add(reset);showView(body);
    }
    private JPanel dateField(JTextField field,String hint,String name){
        JPanel p=new JPanel(new BorderLayout());p.setBackground(ChatStyles.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ChatStyles.LINE,1,true),BorderFactory.createEmptyBorder(0,5,0,2)));
        field.setBorder(BorderFactory.createEmptyBorder());field.setFont(AppFont.regular(10));field.putClientProperty("JTextField.placeholderText",hint);field.setColumns(7);p.add(field);
        JButton calendar=button("",name,()->{try{picked=parse(field);}catch(RuntimeException ignored){picked=null;}month=YearMonth.from(picked==null?today():picked);calendar(field);});calendar.setIcon(MessageSearchDeletePanel.calendarIcon());calendar.setBorder(BorderFactory.createEmptyBorder(2,3,2,3));calendar.getAccessibleContext().setAccessibleName("Chọn "+hint.toLowerCase(java.util.Locale.ROOT));calendar.setPreferredSize(new Dimension(24,32));calendar.setForeground(ChatStyles.ACCENT);p.add(calendar,BorderLayout.EAST);return p;
    }
    private void suggestions(){
        JPanel body=column();body.add(ChatStyles.label("Gợi ý thời gian",12,true,ChatStyles.TEXT));body.add(Box.createVerticalStrut(10));
        String[] labels={"Tất cả thời gian","Hôm nay","7 ngày qua","30 ngày qua"};int[] days={0,1,7,30};
        for(int i=0;i<labels.length;i++){final int count=days[i];JButton preset=button(labels[i],"searchDatePreset"+count,()->{from.setText(count==0?"":today().minusDays(count-1).toString());to.setText(count==0?"":today().toString());apply.run();});preset.setForeground(ChatStyles.TEXT);preset.setHorizontalAlignment(SwingConstants.LEFT);body.add(preset);}
        body.add(button("← Chọn khoảng thời gian","searchDateRange",this::range));showView(body);
    }
    private void calendar(JTextField target){
        JPanel body=column();JPanel heading=new JPanel(new BorderLayout());heading.setOpaque(false);
        heading.add(button("←","searchCalendarPrevious",()->{month=month.minusMonths(1);calendar(target);}),BorderLayout.WEST);
        JLabel title=ChatStyles.label("Tháng "+month.getMonthValue()+", "+month.getYear(),12,true,ChatStyles.TEXT);title.setHorizontalAlignment(SwingConstants.CENTER);heading.add(title);
        heading.add(button("→","searchCalendarNext",()->{month=month.plusMonths(1);calendar(target);}),BorderLayout.EAST);body.add(heading);body.add(Box.createVerticalStrut(10));
        JPanel grid=new JPanel(new GridLayout(0,7,1,3));grid.setOpaque(false);
        for(String day:new String[]{"T2","T3","T4","T5","T6","T7","CN"}){JLabel label=ChatStyles.label(day,10,true,ChatStyles.MUTED);label.setHorizontalAlignment(SwingConstants.CENTER);grid.add(label);}
        int offset=month.atDay(1).getDayOfWeek().getValue()-1;
        int cells=((offset+month.lengthOfMonth()+6)/7)*7;
        for(int i=0;i<cells;i++){int day=i-offset+1;if(day<1||day>month.lengthOfMonth()){grid.add(new JLabel());continue;}
            LocalDate date=month.atDay(day);JButton cell=button(Integer.toString(day),"searchCalendarDay_"+date,()->{picked=date;calendar(target);});cell.setBorder(BorderFactory.createEmptyBorder());cell.setFont(AppFont.regular(10));cell.setForeground(ChatStyles.TEXT);cell.setPreferredSize(new Dimension(28,28));
            if(date.equals(picked))cell.setBackground(ChatStyles.PEACH);else if(date.equals(today()))cell.setForeground(ChatStyles.ACCENT);grid.add(cell);}
        body.add(grid);body.add(Box.createVerticalStrut(8));body.add(ChatStyles.label(target==from?"Chọn ngày bắt đầu":"Chọn ngày kết thúc",10,false,ChatStyles.MUTED));body.add(Box.createVerticalStrut(8));
        JButton done=button("Xong","searchCalendarDone",()->{if(picked!=null)target.setText(picked.toString());range();});done.setBackground(ChatStyles.PEACH);done.setForeground(ChatStyles.TEXT);done.setFont(AppFont.bold(11));body.add(done);showView(body);
    }
    private static LocalDate today(){return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));}
    private static LocalDate parse(JTextField field){
        String text=field.getText().trim();if(text.isEmpty())return null;
        if(!text.matches("\\d{4}-\\d{2}-\\d{2}"))throw new IllegalArgumentException();
        return LocalDate.parse(text);
    }
}
