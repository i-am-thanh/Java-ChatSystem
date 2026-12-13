package vn.chat.user.gui.chat;

import javax.swing.*;
import java.awt.*;
import java.awt.event.HierarchyEvent;

/** Lightweight placeholder; its animation runs only while visible on screen. */
final class LoadingSkeleton extends JPanel {
    enum Kind { LIST, MESSAGES, LINE }
    private final Kind kind;
    private final int count;
    private final Timer pulse;
    private float phase;
    LoadingSkeleton(Kind kind,int count){
        this.kind=kind;this.count=count;setName("loadingSkeleton");setOpaque(false);setAlignmentX(LEFT_ALIGNMENT);
        int height=kind==Kind.LINE?24:count*(kind==Kind.LIST?74:88);
        setMinimumSize(new Dimension(0,height));setPreferredSize(new Dimension(kind==Kind.LINE?82:270,height));setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        getAccessibleContext().setAccessibleName("Đang tải dữ liệu");
        pulse=new Timer(70,e->{phase=(phase+.07f)%(float)(Math.PI*2);repaint();});
        addHierarchyListener(e->{if((e.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0){if(isShowing())pulse.start();else pulse.stop();}});
    }
    @Override public void removeNotify(){pulse.stop();super.removeNotify();}
    @Override protected void paintComponent(Graphics graphics){
        Graphics2D g=(Graphics2D)graphics.create();
        try{
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int shade=233+(int)(5*Math.sin(phase));g.setColor(new Color(shade,Math.max(0,shade-3),Math.max(0,shade-5)));
            int width=getWidth();
            if(kind==Kind.LINE){bar(g,0,7,Math.min(82,width),10);return;}
            for(int i=0;i<count;i++){
                int y=i*(kind==Kind.LIST?74:88)+12;
                if(kind==Kind.LIST){g.fillOval(0,y,34,34);bar(g,48,y+3,Math.max(25,(width-60)*3/4),11);bar(g,48,y+24,Math.max(20,(width-60)/2),8);}
                else{int bubble=Math.max(40,Math.min(330,width*2/3));int x=i%2==0?16:Math.max(16,width-bubble-16);bar(g,x,y,bubble,46);bar(g,x,y+54,42,7);}
            }
        }finally{g.dispose();}
    }
    private static void bar(Graphics2D g,int x,int y,int width,int height){g.fillRoundRect(x,y,Math.max(0,width),height,9,9);}
}
