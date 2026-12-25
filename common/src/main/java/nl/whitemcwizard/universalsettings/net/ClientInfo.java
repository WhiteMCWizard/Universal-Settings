package nl.whitemcwizard.universalsettings.net;

import net.minecraft.SharedConstants;
import net.minecraft.client.User;
import nl.whitemcwizard.universalsettings.Constants;
import nl.whitemcwizard.universalsettings.platform.Services;

import java.util.Locale;
import java.util.UUID;

/** Who's calling: what the server's logs and stats know this install by. */
public final class ClientInfo {

    private static String userAgent;

    private ClientInfo() {
    }

    public static String gameVersion() {
        // WorldVersion became a record with name() in the 1.21.6 version-info rework.
        //? if >=1.21.6 {
        return SharedConstants.getCurrentVersion().name();
        //?} else {
        /*return SharedConstants.getCurrentVersion().getName();
        *///?}
    }

    /** The player's UUID; older versions only have it inside the game profile. */
    public static UUID playerId(User user) {
        //? if >=1.20.2 {
        return user.getProfileId();
        //?} else {
        /*return user.getGameProfile().getId();
        *///?}
    }

    /**
     * {@code UniversalSettings/0.2.0 (fabric; 26.4)}. The server parses exactly this
     * shape (server/src/logging.ts), so keep the two in step.
     */
    public static synchronized String userAgent() {
        if (userAgent == null) {
            userAgent = Constants.MOD_NAME + "/" + Services.PLATFORM.getModVersion()
                    + " (" + Services.PLATFORM.getPlatformName().toLowerCase(Locale.ROOT) + "; " + gameVersion() + ")";
        }
        return userAgent;
    }
}
