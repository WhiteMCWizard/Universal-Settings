package nl.whitemcwizard.universalsettings.ui.compat;

//? if <1.19.4 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

// Text that sits in a layout like any widget, but can't be clicked or focused.
abstract class TextWidget extends AbstractWidget {

    TextWidget(int width, int height, Component text) {
        super(0, 0, width, height, text);
        this.active = false;
    }

    abstract void draw(PoseStack pose, int x, int y);

    @Override
    public void renderButton(PoseStack pose, int mouseX, int mouseY, float a) {
        //? if >=1.19.3 {
        draw(pose, getX(), getY());
        //?} else {
        /^draw(pose, x, y);
        ^///?}
    }

    //? if >=1.19.3 {
    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
    }
    //?} else {
    /^@Override
    public void updateNarration(NarrationElementOutput output) {
    }
    ^///?}
}
*///?}
