package nl.whitemcwizard.universalsettings.ui;

import net.minecraft.client.gui.components.Button;
//? if >=1.19.3
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Button builder that works on every version: vanilla's own builder and widget
 * tooltips only showed up in 1.19.3.
 */
public final class Buttons {

    private Buttons() {
    }

    public static Builder builder(Component message, Button.OnPress onPress) {
        return new Builder(message, onPress);
    }

    /** Moves a button that's laid out by hand (list rows). */
    public static void place(Button button, int x, int y) {
        //? if >=1.19.3 {
        button.setX(x);
        button.setY(y);
        //?} else {
        /*button.x = x;
        button.y = y;
        *///?}
    }

    public static final class Builder {

        private final Component message;
        private final Button.OnPress onPress;
        private Component tooltip;
        private int x;
        private int y;
        private int width = 150;
        private int height = 20;

        private Builder(Component message, Button.OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder width(int width) {
            this.width = width;
            return this;
        }

        public Builder bounds(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder tooltip(Component tooltip) {
            this.tooltip = tooltip;
            return this;
        }

        public Button build() {
            //? if >=1.19.3 {
            Button button = Button.builder(message, onPress).bounds(x, y, width, height).build();
            if (tooltip != null) {
                button.setTooltip(Tooltip.create(tooltip));
            }
            return button;
            //?} else {
            /*if (tooltip == null) {
                return new Button(x, y, width, height, message, onPress);
            }
            Component text = tooltip;
            // drawn by BaseScreen once everything else is, or the next row paints over it
            return new Button(x, y, width, height, message, onPress,
                    (button, pose, mouseX, mouseY) -> BaseScreen.queueTooltip(text));
            *///?}
        }
    }
}
