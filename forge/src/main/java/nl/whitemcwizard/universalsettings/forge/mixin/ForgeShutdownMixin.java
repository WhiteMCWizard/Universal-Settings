package nl.whitemcwizard.universalsettings.forge.mixin;

// Stands in for GameShuttingDownEvent, which Forge added in 1.19. The build leaves
// the matching mixin config out of newer jars.
//? if <1.19 {
/*import net.minecraft.client.Minecraft;
import nl.whitemcwizard.universalsettings.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class ForgeShutdownMixin {

    @Inject(method = "destroy", at = @At("HEAD"))
    private void universalsettings$onDestroy(CallbackInfo ci) {
        ClientHooks.onClientStopping();
    }
}
*///?}
