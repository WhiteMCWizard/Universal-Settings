package nl.whitemcwizard.universalsettings.ui.compat;

//? if <1.19.4 {
/*import net.minecraft.client.gui.components.AbstractWidget;

import java.util.function.Consumer;

// Something that arranges widgets; the pre-1.19.4 take on vanilla's layouts package.
public abstract class Layout {

    int width;
    int height;

    public abstract void arrangeElements();

    public abstract void visitWidgets(Consumer<AbstractWidget> visitor);

    abstract void moveTo(int x, int y);

    // Children are either widgets or nested layouts, which share no type here.
    static int widthOf(Object child) {
        return child instanceof Layout layout ? layout.width : ((AbstractWidget) child).getWidth();
    }

    static int heightOf(Object child) {
        return child instanceof Layout layout ? layout.height : ((AbstractWidget) child).getHeight();
    }

    static void move(Object child, int x, int y) {
        if (child instanceof Layout layout) {
            layout.moveTo(x, y);
            return;
        }
        AbstractWidget widget = (AbstractWidget) child;
        //? if >=1.19.3 {
        widget.setX(x);
        widget.setY(y);
        //?} else {
        /^widget.x = x;
        widget.y = y;
        ^///?}
    }

    static void visit(Object child, Consumer<AbstractWidget> visitor) {
        if (child instanceof Layout layout) {
            layout.visitWidgets(visitor);
        } else {
            visitor.accept((AbstractWidget) child);
        }
    }
}
*///?}
