package vn.chat.user.gui.chat;

import javax.swing.*;
import java.awt.*;

/** Search rows always use the viewport width, including long names and error messages. */
final class SearchResultRows extends JPanel implements Scrollable {
    SearchResultRows(){setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setBackground(ChatStyles.WHITE);}
    public Dimension getPreferredScrollableViewportSize(){return new Dimension(270,350);}
    public int getScrollableUnitIncrement(Rectangle r,int orientation,int direction){return 20;}
    public int getScrollableBlockIncrement(Rectangle r,int orientation,int direction){return Math.max(20,r.height-20);}
    public boolean getScrollableTracksViewportWidth(){return true;}
    public boolean getScrollableTracksViewportHeight(){return false;}
}
