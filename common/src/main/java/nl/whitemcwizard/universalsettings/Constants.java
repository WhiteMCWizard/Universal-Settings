package nl.whitemcwizard.universalsettings;

//? if >=1.19 {
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//?} else {
/*import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
*///?}

public class Constants {

	public static final String MOD_ID = "universalsettings";
	public static final String MOD_NAME = "UniversalSettings";
	// Forge 1.17.1 and 1.18 have slf4j's API but nothing behind it, so every line would vanish.
	//? if >=1.19 {
	public static final Logger LOG = LoggerFactory.getLogger(MOD_NAME);
	//?} else {
	/*public static final Logger LOG = LogManager.getLogger(MOD_NAME);
	*///?}

	/**
	 * Sync protocol this client speaks. Bumped when the client starts requiring a
	 * new server capability; the client warns when the server reports a lower one.
	 * 1 = 0.1.0 baseline; 2 = account server-list endpoints + /version;
	 * 3 = profiles read by name via /profiles/by-name/{name}.
	 */
	public static final int PROTOCOL_VERSION = 3;

	/** The central sync server operated by the mod author; overridable via config. */
	public static final String DEFAULT_SERVER_URL = "https://universalsettings.whitemcwizard.nl";
}
