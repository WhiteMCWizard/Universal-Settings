package nl.whitemcwizard.universalsettings.ui;

//? if >=1.20 <1.20.2
/*import net.minecraft.client.gui.GuiGraphics;*/
//? if <1.20
/*import com.mojang.blaze3d.vertex.PoseStack;*/
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Fills in what older versions leave to each screen: the background, and before 1.19.3 tooltips. */
abstract class BaseScreen extends Screen {

    protected BaseScreen(Component title) {
        super(title);
    }

    //? if >=1.20 <1.20.2 {
    /*@Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float a) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, a);
    }
    *///?}

    //? if >=1.19.3 <1.20 {
    /*@Override
    public void render(PoseStack pose, int mouseX, int mouseY, float a) {
        this.renderBackground(pose);
        super.render(pose, mouseX, mouseY, a);
    }
    *///?}

    //? if <1.19.3 {
    /*private static Component queuedTooltip;

    static void queueTooltip(Component tooltip) {
        queuedTooltip = tooltip;
    }

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float a) {
        queuedTooltip = null;
        this.renderBackground(pose);
        super.render(pose, mouseX, mouseY, a);
        if (queuedTooltip != null) {
            this.renderTooltip(pose, this.font.split(queuedTooltip, 170), mouseX, mouseY);
        }
    }
    *///?}
}
