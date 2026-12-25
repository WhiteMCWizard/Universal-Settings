package nl.whitemcwizard.universalsettings.ui.compat;

//? if <1.19.4 {
/*import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Consumer;

// One thing centered in the header, one in the footer, like vanilla's from 1.19.4.
public class HeaderAndFooterLayout extends Layout {

    private final Screen screen;
    private final int headerHeight;
    private final int footerHeight;
    private Object header;
    private Object footer;

    public HeaderAndFooterLayout(Screen screen, int headerHeight, int footerHeight) {
        this.screen = screen;
        this.headerHeight = headerHeight;
        this.footerHeight = footerHeight;
    }

    public <T> T addToHeader(T child) {
        header = child;
        return child;
    }

    public <T> T addToFooter(T child) {
        footer = child;
        return child;
    }

    public int getHeaderHeight() {
        return headerHeight;
    }

    public int getFooterHeight() {
        return footerHeight;
    }

    @Override
    public void arrangeElements() {
        center(header, 0, headerHeight);
        center(footer, screen.height - footerHeight, footerHeight);
    }

    private void center(Object child, int top, int areaHeight) {
        if (child instanceof Layout layout) {
            layout.arrangeElements();
        }
        move(child, (screen.width - widthOf(child)) / 2, top + (areaHeight - heightOf(child)) / 2);
    }

    @Override
    void moveTo(int x, int y) {
        // always spans the whole screen
    }

    @Override
    public void visitWidgets(Consumer<AbstractWidget> visitor) {
        visit(header, visitor);
        visit(footer, visitor);
    }
}
*///?}
