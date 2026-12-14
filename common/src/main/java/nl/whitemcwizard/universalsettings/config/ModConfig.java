package nl.whitemcwizard.universalsettings.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import nl.whitemcwizard.universalsettings.Constants;
import nl.whitemcwizard.universalsettings.platform.Services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ModConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "universalsettings.json";

    // Overwriting the DataFixer version marker from another game version would
    // corrupt options upgrading, so it can never be synced. startedCleanly
    // (1.21.9+) is the crash-detection marker the game flips to false in the
    // Minecraft constructor and back on load-finish; syncing it would carry one
    // machine's crash state to another, and the false-during-startup value made
    // the first-run check think a fresh instance had customized settings.
    private static final Set<String> FORCE_EXCLUDED = Set.of("version", "startedCleanly");

    // Truly machine-bound settings that stay local by default. The graphics
    // backend can crash a machine whose GPU needs the other one before the title
    // screen; exclusiveFullscreen is monitor-bound and flipped by the game itself.
    private static final List<String> DEFAULT_EXCLUDED = List.of(
            "fullscreen", "fullscreenResolution", "overrideWidth", "overrideHeight",
            "soundDevice", "preferredGraphicsBackend", "exclusiveFullscreen"
    );
    // What DEFAULT_EXCLUDED held before seededDefaultExclusions existed; configs
    // from then were seeded with exactly these.
    private static final List<String> LEGACY_DEFAULT_EXCLUDED = List.of(
            "fullscreen", "fullscreenResolution", "overrideWidth", "overrideHeight",
            "soundDevice"
    );

    private static ModConfig instance;

    public static final String SERVERS_ACCOUNT = "ACCOUNT";
    public static final String SERVERS_PROFILE = "PROFILE";
    public static final String SERVERS_OFF = "OFF";

    public String serverUrl = defaultServerUrl();
    public boolean enabled = true;
    public String activeProfile = null;
    // Legacy on/off flag, kept only to migrate older configs into serversMode.
    public boolean syncServers = true;
    // How the multiplayer server list syncs: ACCOUNT (one list shared by every
    // profile, the default), PROFILE (each profile keeps its own), or OFF. Left
    // null until normalized so a pre-existing config's syncServers choice carries
    // over. The account list and its scope are the account-wide source of truth.
    public String serversMode = null;
    // Account-level servers.dat as last seen on the server (base64), so offline
    // sessions can still apply it and change detection can compare against it.
    public String accountServersDatCache = null;
    public boolean firstRunDone = false;
    public String lastSyncedHash = "";
    // Server updatedAt of the active profile as last read from the server (not
    // as last written: a push only sends a diff, so its result isn't known here).
    public long lastSyncedAt = 0;
    public List<String> excludedKeys = new ArrayList<>(DEFAULT_EXCLUDED);
    // Default exclusions already added to excludedKeys, so a newly introduced one
    // reaches existing configs once while one the player removed stays removed.
    // No initializer: Gson keeps initializers for keys missing from the file, which
    // would make a config from before this field look already seeded.
    public List<String> seededDefaultExclusions;
    // Undashed UUID of the account this instance's sync state belongs to. Every
    // per-account field here is reset when another account launches the instance.
    public String accountUuid = null;
    // Server-side exclusion lists, cached locally so offline sessions filter the
    // same way; profileExclusions tracks the active profile.
    public List<String> profileExclusions = new ArrayList<>();
    public List<String> globalExclusions = new ArrayList<>();
    // Full content of the active profile as last seen on the server, including
    // keys this game version doesn't know about (vanilla drops unknown keys when
    // rewriting options.txt). Lets change detection see the whole profile.
    public Map<String, String> profileOptionsCache = new LinkedHashMap<>();

    public static synchronized ModConfig get() {
        if (instance == null) {
            load();
        }
        return instance;
    }

    public static synchronized void load() {
        Path path = configPath();
        if (Files.exists(path)) {
            try {
                instance = GSON.fromJson(Files.readString(path), ModConfig.class);
            } catch (Exception e) {
                Constants.LOG.error("Failed to read {}, using defaults", path, e);
            }
        }
        boolean fresh = instance == null;
        if (fresh) {
            instance = new ModConfig();
        }
        // Migrate the legacy on/off toggle into the three-way mode on first load.
        if (instance.serversMode == null) {
            instance.serversMode = instance.syncServers ? SERVERS_ACCOUNT : SERVERS_OFF;
        }
        if (instance.excludedKeys == null) {
            instance.excludedKeys = new ArrayList<>(DEFAULT_EXCLUDED);
        }
        if (instance.seededDefaultExclusions == null) {
            instance.seededDefaultExclusions = new ArrayList<>(fresh ? DEFAULT_EXCLUDED : LEGACY_DEFAULT_EXCLUDED);
        }
        for (String key : DEFAULT_EXCLUDED) {
            if (!instance.seededDefaultExclusions.contains(key)) {
                instance.seededDefaultExclusions.add(key);
                if (!instance.excludedKeys.contains(key)) {
                    instance.excludedKeys.add(key);
                }
            }
        }
        // Write defaults on first launch so users can discover and edit the file.
        instance.save();
    }

    /**
     * Points this instance's sync state at {@code uuid}. When it belonged to another
     * account, everything learned from that account is dropped so its active
     * profile, exclusions and caches can't leak into the new one, and the new
     * account goes through the first-run flow. Returns whether anything was reset.
     * A config from before this field existed is adopted as is.
     */
    public synchronized boolean claimForAccount(String uuid) {
        if (uuid.equals(accountUuid)) {
            return false;
        }
        boolean switched = accountUuid != null;
        accountUuid = uuid;
        if (switched) {
            activeProfile = null;
            firstRunDone = false;
            lastSyncedHash = "";
            lastSyncedAt = 0;
            profileExclusions = new ArrayList<>();
            globalExclusions = new ArrayList<>();
            profileOptionsCache = new LinkedHashMap<>();
            accountServersDatCache = null;
        }
        save();
        return switched;
    }

    /** Whether the multiplayer server list syncs at all (any mode but OFF). */
    public boolean serversSyncEnabled() {
        return !SERVERS_OFF.equals(serversMode);
    }

    /** Whether the server list is shared account-wide rather than per-profile. */
    public boolean serversAccountScoped() {
        return SERVERS_ACCOUNT.equals(serversMode);
    }

    public synchronized void save() {
        Path path = configPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this));
        } catch (IOException e) {
            Constants.LOG.error("Failed to write {}", path, e);
        }
    }

    /** Excluded at any level: forced, instance, active profile, or account-wide. */
    public boolean isExcluded(String key) {
        return FORCE_EXCLUDED.contains(key) || excludedKeys.contains(key)
                || profileExclusions.contains(key) || globalExclusions.contains(key);
    }

    public static boolean isForceExcluded(String key) {
        return FORCE_EXCLUDED.contains(key);
    }

    private static Path configPath() {
        return Services.PLATFORM.getConfigDir().resolve(FILE_NAME);
    }

    /** Dev run dirs talk to a local dev server, not production. */
    private static String defaultServerUrl() {
        return Services.PLATFORM.isDevelopmentEnvironment()
                ? "http://localhost:8080"
                : Constants.DEFAULT_SERVER_URL;
    }
}
