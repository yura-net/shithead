package net.yura.shithead.uicomponents;

import net.yura.mobile.gui.components.Component;
import net.yura.mobile.gui.components.Frame;
import net.yura.mobile.gui.components.Menu;

/**
 * a centered dialog that is never bigger than the screen, use with scrollable="true"
 */
public class FitScreenFrame extends Frame {

    /**
     * SwingME also calls this for centered windows when the screen is rotated
     * @see net.yura.mobile.gui.DesktopPane#sizeChanged(int, int)
     */
    @Override
    public void setLocationRelativeTo(Component comp) {
        Menu.setupSize(this);
        super.setLocationRelativeTo(comp);
    }
}
