package nl.whitemcwizard.universalsettings.ui.compat;

// Stand-in for the vanilla widget of the same name, which only got this shape in 1.19.4.
//? if <1.19.4 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.network.chat.Component;

public class MultiLineTextWidget extends TextWidget {

    private final Font font;
    private MultiLineLabel lines;

    public MultiLineTextWidget(Component text, Font font) {
        super(font.width(text), 9, text);
        this.font = font;
        this.lines = MultiLineLabel.create(font, text, Integer.MAX_VALUE);
    }

    public MultiLineTextWidget setMaxWidth(int maxWidth) {
        this.lines = MultiLineLabel.create(font, getMessage(), maxWidth);
        this.width = Math.min(font.width(getMessage()), maxWidth);
        this.height = lines.getLineCount() * 9;
        return this;
    }

    // always centered here, nothing in the mod wants it any other way
    public MultiLineTextWidget setCentered(boolean centered) {
        return this;
    }

    @Override
    void draw(PoseStack pose, int x, int y) {
        lines.renderCentered(pose, x + getWidth() / 2, y, 9, 0xFFFFFF);
    }
}
*///?}
