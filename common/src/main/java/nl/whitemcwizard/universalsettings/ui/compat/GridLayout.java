package nl.whitemcwizard.universalsettings.ui.compat;

//? if <1.19.4 {
/*import net.minecraft.client.gui.components.AbstractWidget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// The slice of vanilla's 1.19.4 GridLayout our screens use, filled row by row.
public class GridLayout extends Layout {

    private final List<Object> children = new ArrayList<>();
    private final Settings settings = new Settings();
    private int columns = 1;
    private int rowSpacing;
    private int columnSpacing;

    public GridLayout rowSpacing(int spacing) {
        this.rowSpacing = spacing;
        return this;
    }

    public GridLayout columnSpacing(int spacing) {
        this.columnSpacing = spacing;
        return this;
    }

    public Settings defaultCellSetting() {
        return settings;
    }

    public RowHelper createRowHelper(int columns) {
        this.columns = columns;
        return new RowHelper();
    }

    @Override
    public void arrangeElements() {
        for (Object child : children) {
            if (child instanceof Layout layout) {
                layout.arrangeElements();
            }
        }
        width = sum(columnWidths(), columnSpacing);
        height = sum(rowHeights(), rowSpacing);
    }

    @Override
    void moveTo(int left, int top) {
        int[] widths = columnWidths();
        int[] heights = rowHeights();
        int y = top;
        for (int row = 0; row < heights.length; row++) {
            int x = left;
            for (int col = 0; col < columns && row * columns + col < children.size(); col++) {
                Object child = children.get(row * columns + col);
                move(child, settings.centered ? x + (widths[col] - widthOf(child)) / 2 : x, y);
                x += widths[col] + columnSpacing;
            }
            y += heights[row] + rowSpacing;
        }
    }

    @Override
    public void visitWidgets(Consumer<AbstractWidget> visitor) {
        children.forEach(child -> visit(child, visitor));
    }

    private int[] columnWidths() {
        int[] widths = new int[columns];
        for (int i = 0; i < children.size(); i++) {
            widths[i % columns] = Math.max(widths[i % columns], widthOf(children.get(i)));
        }
        return widths;
    }

    private int[] rowHeights() {
        int[] heights = new int[(children.size() + columns - 1) / columns];
        for (int i = 0; i < children.size(); i++) {
            heights[i / columns] = Math.max(heights[i / columns], heightOf(children.get(i)));
        }
        return heights;
    }

    private static int sum(int[] sizes, int spacing) {
        int total = Math.max(0, sizes.length - 1) * spacing;
        for (int size : sizes) {
            total += size;
        }
        return total;
    }

    public class RowHelper {

        public <T> T addChild(T child) {
            children.add(child);
            return child;
        }

        public Settings defaultCellSetting() {
            return settings;
        }
    }

    public static class Settings {

        private boolean centered;

        public void alignHorizontallyCenter() {
            centered = true;
        }
    }
}
*///?}
