package nl.whitemcwizard.universalsettings;

import net.minecraft.client.Minecraft;
//? if >=1.19 {
import net.minecraftforge.client.ConfigScreenHandler;
//?} else if >=1.18 {
/*import net.minecraftforge.client.ConfigGuiHandler;
*///?} else {
/*import net.minecraftforge.fmlclient.ConfigGuiHandler;
*///?}
import net.minecraftforge.common.MinecraftForge;
//? if >=1.19
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
//? if <1.19
/*import net.minecraftforge.fml.IExtensionPoint;*/
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import nl.whitemcwizard.universalsettings.client.ClientHooks;
import nl.whitemcwizard.universalsettings.ui.ProfilesScreen;

@Mod(Constants.MOD_ID)
public class UniversalSettingsForge {

    public UniversalSettingsForge() {
        UniversalSettings.init();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                ClientHooks.onEndTick(Minecraft.getInstance());
            }
        });
        // Older Forge has no such event, ForgeShutdownMixin covers for it.
        //? if >=1.19
        MinecraftForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> ClientHooks.onClientStopping());
        //? if >=1.19 {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new ProfilesScreen(parent)));
        //?} else {
        /*// The displayTest line in mods.toml doesn't work yet here, same thing by hand.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> "", (remote, isServer) -> true));
        ModLoadingContext.get().registerExtensionPoint(ConfigGuiHandler.ConfigGuiFactory.class,
                () -> new ConfigGuiHandler.ConfigGuiFactory((mc, parent) -> new ProfilesScreen(parent)));
        *///?}
    }
}
