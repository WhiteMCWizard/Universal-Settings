package nl.whitemcwizard.universalsettings.ui.compat;

// Stand-in for the vanilla widget of the same name, which arrived in 1.19.4.
//? if <1.19.4 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

public class StringWidget extends TextWidget {

    private final Font font;

    public StringWidget(Component text, Font font) {
        this(font.width(text), 9, text, font);
    }

    public StringWidget(int width, int height, Component text, Font font) {
        super(width, height, text);
        this.font = font;
    }

    @Override
    void draw(PoseStack pose, int x, int y) {
        drawCenteredString(pose, font, getMessage(), x + getWidth() / 2, y + (getHeight() - 9) / 2, 0xFFFFFF);
    }
}
*///?}
