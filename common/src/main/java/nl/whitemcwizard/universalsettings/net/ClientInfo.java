package nl.whitemcwizard.universalsettings.net;

import net.minecraft.SharedConstants;
import nl.whitemcwizard.universalsettings.Constants;
import nl.whitemcwizard.universalsettings.platform.Services;

import java.util.Locale;

/** Who's calling: what the server's logs and stats know this install by. */
public final class ClientInfo {

    private static String userAgent;

    private ClientInfo() {
    }

    public static String gameVersion() {
        // WorldVersion became a record with name() in the 1.21.9 version-info rework.
        //? if >=1.21.9 {
        return SharedConstants.getCurrentVersion().name();
        //?} else {
        /*return SharedConstants.getCurrentVersion().getName();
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
