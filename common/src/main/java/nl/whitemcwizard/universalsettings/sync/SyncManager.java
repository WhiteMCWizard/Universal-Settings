package nl.whitemcwizard.universalsettings.sync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import nl.whitemcwizard.universalsettings.Constants;
import nl.whitemcwizard.universalsettings.auth.TransientAuthException;
import nl.whitemcwizard.universalsettings.config.ModConfig;
import nl.whitemcwizard.universalsettings.net.ApiClient;
import nl.whitemcwizard.universalsettings.net.ClientInfo;
import nl.whitemcwizard.universalsettings.net.ServerInfo;
import nl.whitemcwizard.universalsettings.options.DefaultOptionsDetector;
import nl.whitemcwizard.universalsettings.options.OptionsFileCodec;
import nl.whitemcwizard.universalsettings.profile.AccountServers;
import nl.whitemcwizard.universalsettings.profile.ProfileCache;
import nl.whitemcwizard.universalsettings.profile.ProfileData;
import nl.whitemcwizard.universalsettings.profile.ProfileSummary;
import nl.whitemcwizard.universalsettings.ui.FirstRunScreen;
import nl.whitemcwizard.universalsettings.ui.Screens;
import nl.whitemcwizard.universalsettings.ui.Toasts;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Orchestrates the sync lifecycle: startup pull (or first-run flow), debounced
 * pushes on change, and a final flush on quit. All network work runs on a single
 * background daemon thread; anything touching game state hops to the render thread.
 */
public class SyncManager {

    // How often a running game checks whether another instance changed the
    // active profile, so two open instances don't keep overriding each other.
    private static final long LIVE_PULL_MINUTES = 5;

    private static SyncManager instance;

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "universalsettings-sync");
        thread.setDaemon(true);
        return thread;
    });
    private final ApiClient api = new ApiClient();
    private final DebouncedPusher pusher = new DebouncedPusher(executor, this::push);

    private volatile boolean started;
    private volatile boolean stopping;
    private volatile boolean applying;
    private volatile int startupAttempts;
    private volatile boolean optionsFileExisted;
    private volatile boolean authFailedToastShown;
    private volatile boolean serverTooOldToastShown;
    private volatile PendingPrompt pendingPrompt;
    private volatile boolean offline;
    private volatile boolean reconcileScheduled;
    private volatile boolean livePullScheduled;

    /** The first-run choice waiting for the title screen. */
    private record PendingPrompt(ProfileData remote, List<String> existingNames, int differingCount) {
    }

    public static synchronized SyncManager get() {
        if (instance == null) {
            instance = new SyncManager();
        }
        return instance;
    }

    public void onClientStarted(Minecraft mc) {
        if (!ModConfig.get().enabled) {
            return;
        }
        optionsFileExisted = mc.options.getFile().exists();
        // Sync state belongs to whoever launched last; another account starts over
        // with the first-run flow instead of inheriting that state.
        String uuid = playerUuid(mc).toString().replace("-", "").toLowerCase(Locale.ROOT);
        boolean switched = ModConfig.get().claimForAccount(uuid);
        ProfileCache.get().claimForAccount(uuid, switched);
        if (switched) {
            Constants.LOG.info("A different account launched this instance; starting its sync from scratch");
        }
        started = true;
        executor.execute(() -> startupSync(mc));
    }

    public void onEndTick(Minecraft mc) {
        PendingPrompt prompt = pendingPrompt;
        if (prompt != null && Screens.current(mc) instanceof TitleScreen) {
            pendingPrompt = null;
            Screens.set(mc, new FirstRunScreen(Screens.current(mc), prompt.remote(),
                    prompt.existingNames(), prompt.differingCount()));
        }
    }

    public void onClientStopping() {
        if (!started) {
            return;
        }
        stopping = true;
        pusher.cancel();
        try {
            // Get the latest in-memory options onto disk before the final push.
            Minecraft.getInstance().options.save();
        } catch (Exception e) {
            Constants.LOG.debug("Could not save options during shutdown", e);
        }
        try {
            // The hard cap keeps a dead server from hanging game exit.
            executor.submit(this::push).get(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            Constants.LOG.debug("Final sync push did not complete before shutdown");
        }
        executor.shutdown();
    }

    public void onOptionsSaved() {
        if (started && !stopping && !applying && ModConfig.get().firstRunDone) {
            pusher.schedule();
        }
    }

    public void onServersSaved() {
        if (started && !stopping && !applying && ModConfig.get().firstRunDone
                && ModConfig.get().serversSyncEnabled()) {
            pusher.schedule();
        }
    }

    public void acceptRemoteProfile(ProfileData profile) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        cacheProfileState(config, profile);
        applying = true;
        try {
            OptionsApplier.apply(mc, profile);
        } catch (IOException e) {
            Constants.LOG.error("Failed to apply synced profile", e);
            return;
        } finally {
            applying = false;
        }
        config.activeProfile = profile.name();
        config.firstRunDone = true;
        Toasts.show("universalsettings.toast.synced");
        executor.execute(() -> {
            try {
                pullAccountServers(mc, config);
            } catch (Exception e) {
                Constants.LOG.warn("Could not sync account server list: {}", e.toString());
            }
            recordSyncedState(mc, config, profile.updatedAt());
            config.save();
        });
    }

    public void keepLocalAsNewProfile(String name) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        // A brand-new profile: nothing is known about it yet, so the push sends
        // every local setting rather than a diff against some other profile.
        config.profileOptionsCache = new LinkedHashMap<>();
        config.profileExclusions = new ArrayList<>();
        config.activeProfile = name;
        config.firstRunDone = true;
        config.save();
        executor.execute(() -> {
            try {
                doPush(mc, config, name);
                Toasts.showLater(mc, "universalsettings.toast.uploaded");
            } catch (Exception e) {
                Constants.LOG.warn("Failed to upload local settings as profile '{}': {}", name, e.toString());
                if (noteAuthFailed(mc)) {
                    return;
                }
                pusher.scheduleRetry();
            }
        });
    }

    /**
     * Changes the account-wide server-list scope and propagates it. Switching to
     * ACCOUNT seeds the account list from this machine; switching to PROFILE pushes
     * the current list into the active profile; OFF just records the scope.
     */
    public void setServersMode(String mode) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        config.serversMode = mode;
        config.save();
        executor.execute(() -> {
            try {
                if (mode.equals(ModConfig.SERVERS_ACCOUNT)) {
                    byte[] local = readServersDat(mc);
                    if (api.putAccountServers(playerUuid(mc), mode, local)) {
                        config.accountServersDatCache = encodeCache(local);
                    }
                } else {
                    // Record the scope account-wide; the stored account list is kept.
                    api.putAccountServers(playerUuid(mc), mode, null);
                    if (mode.equals(ModConfig.SERVERS_PROFILE)
                            && config.firstRunDone && config.activeProfile != null) {
                        doPush(mc, config, config.activeProfile);
                    }
                }
                recordSyncedState(mc, config, config.lastSyncedAt);
                config.save();
                noteOnline(mc);
            } catch (Exception e) {
                Constants.LOG.warn("Could not update server-list scope: {}", e.toString());
                if (noteAuthFailed(mc)) {
                    return;
                }
                noteOffline(mc, e);
                pusher.scheduleRetry();
            }
        });
    }

    public void fetchProfileList(Consumer<List<ProfileSummary>> onSuccess, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        executor.execute(() -> {
            try {
                List<ProfileSummary> list = api.listProfiles(playerUuid(mc));
                noteOnline(mc);
                mc.execute(() -> onSuccess.accept(list));
                refreshProfileCache(mc, list);
            } catch (Exception e) {
                if (isConnectivityError(e) && !ProfileCache.get().isEmpty()) {
                    List<ProfileSummary> cached = ProfileCache.get().summaries();
                    noteOffline(mc, e);
                    scheduleReconcile(mc, 60);
                    mc.execute(() -> onSuccess.accept(cached));
                } else {
                    reportError(mc, e, onError);
                }
            }
        });
    }

    public void switchToProfile(String name, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        executor.execute(() -> {
            try {
                // Debounced changes belong to the profile being left; upload them
                // first or they would be silently lost.
                flushPendingChanges(mc, config);
            } catch (Exception e) {
                reportError(mc, e, onError);
                return;
            }
            try {
                Optional<ProfileData> remote = api.fetchProfile(playerUuid(mc), name, gameVersion());
                if (remote.isEmpty()) {
                    mc.execute(() -> onError.accept("profile not found"));
                    return;
                }
                noteOnline(mc);
                ProfileCache.get().update(remote.get(), null);
                cacheProfileState(config, remote.get());
                applyOnRenderThread(mc, remote.get());
                config.activeProfile = name;
                recordSyncedState(mc, config, remote.get().updatedAt());
                config.save();
                mc.execute(onDone);
            } catch (Exception e) {
                // During an outage, switch to the locally cached copy instead.
                Optional<ProfileData> cached = isConnectivityError(e)
                        ? ProfileCache.get().find(name) : Optional.empty();
                if (cached.isEmpty()) {
                    reportError(mc, e, onError);
                    return;
                }
                noteOffline(mc, e);
                scheduleReconcile(mc, 60);
                cacheProfileState(config, cached.get());
                applyOnRenderThread(mc, cached.get());
                config.activeProfile = name;
                recordSyncedState(mc, config, cached.get().updatedAt());
                config.save();
                mc.execute(onDone);
            }
        });
    }

    public void saveCurrentAsProfile(String name, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        executor.execute(() -> {
            try {
                saveOptionsToDisk(mc);
                doPush(mc, config, name);
                config.activeProfile = name;
                config.save();
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    private void flushPendingChanges(Minecraft mc, ModConfig config) throws IOException, InterruptedException {
        saveOptionsToDisk(mc);
        pusher.cancel();
        if (config.firstRunDone && config.activeProfile != null
                && !currentHash(mc, config).equals(config.lastSyncedHash)) {
            doPush(mc, config, config.activeProfile);
        }
    }

    /** Option edits live in memory until vanilla saves; force that now. */
    private void saveOptionsToDisk(Minecraft mc) {
        mc.submit(() -> {
            applying = true;
            try {
                mc.options.save();
            } finally {
                applying = false;
            }
        }).join();
    }

    public void createProfileFromDefaults(String name, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        executor.execute(() -> {
            try {
                Map<String, String> defaults = mc.submit(() -> {
                    try {
                        return DefaultOptionsDetector.fullVanillaDefaults(mc);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }).join();
                // Exclusions of the currently active profile must not leak into a new one.
                api.putProfile(playerUuid(mc), name,
                        OptionsFileCodec.withoutForcedExclusions(defaults), null, gameVersion());
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    public void duplicateProfile(String sourceName, String newName, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        executor.execute(() -> {
            try {
                Optional<ProfileData> source = api.fetchProfile(playerUuid(mc), sourceName, gameVersion());
                if (source.isEmpty()) {
                    mc.execute(() -> onError.accept("profile not found"));
                    return;
                }
                api.putProfile(playerUuid(mc), newName,
                        source.get().options(), source.get().serversDat(), source.get().gameVersion(),
                        source.get().excludedKeys());
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    public void renameProfile(String name, String newName, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        executor.execute(() -> {
            try {
                api.renameProfile(playerUuid(mc), name, newName);
                if (name.equals(config.activeProfile)) {
                    config.activeProfile = newName;
                    config.save();
                }
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    public void setDefaultProfile(String name, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        executor.execute(() -> {
            try {
                api.setDefaultProfile(playerUuid(mc), name);
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    /**
     * Deleting the default profile recreates it with vanilla default settings, so
     * there is always a default. If it was also active, the fresh defaults are
     * applied locally too — otherwise normal sync would immediately push the
     * current settings back over them.
     */
    public void deleteProfile(String name, boolean wasDefault, Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        executor.execute(() -> {
            try {
                boolean wasActive = name.equals(config.activeProfile);
                if (wasActive) {
                    pusher.cancel();
                }
                api.deleteProfile(playerUuid(mc), name);
                if (wasDefault) {
                    Map<String, String> defaults = mc.submit(() -> {
                        try {
                            return OptionsFileCodec.withoutForcedExclusions(DefaultOptionsDetector.fullVanillaDefaults(mc));
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    }).join();
                    // With no default left, this PUT auto-becomes the default server-side.
                    long updatedAt = api.putProfile(playerUuid(mc), name,
                            defaults, null, gameVersion());
                    if (wasActive) {
                        ProfileData fresh = new ProfileData(name, defaults, null,
                                gameVersion(), updatedAt, List.of());
                        cacheProfileState(config, fresh);
                        applyOnRenderThread(mc, fresh);
                        recordSyncedState(mc, config, updatedAt);
                        config.save();
                    }
                }
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    /**
     * Persists exclusion changes: the instance list is local, the profile and
     * account-wide lists go to the server when dirty.
     */
    public void applyExclusionChanges(List<String> instanceList,
                                      List<String> profileList, boolean profileDirty,
                                      List<String> globalList, boolean globalDirty,
                                      Runnable onDone, Consumer<String> onError) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        executor.execute(() -> {
            config.excludedKeys = new java.util.ArrayList<>(instanceList);
            config.save();
            try {
                if (profileDirty && config.activeProfile != null) {
                    api.putProfileExclusions(playerUuid(mc), config.activeProfile, profileList);
                    config.profileExclusions = new java.util.ArrayList<>(profileList);
                }
                if (globalDirty) {
                    api.putGlobalExclusions(playerUuid(mc), globalList);
                    config.globalExclusions = new java.util.ArrayList<>(globalList);
                }
                config.save();
                pusher.schedule();
                mc.execute(onDone);
            } catch (Exception e) {
                reportError(mc, e, onError);
            }
        });
    }

    /**
     * Records what the server holds for this profile. The content cache remembers
     * keys this game version doesn't understand and would otherwise lose when
     * vanilla rewrites options.txt.
     */
    private static void cacheProfileState(ModConfig config, ProfileData profile) {
        config.profileExclusions = new java.util.ArrayList<>(profile.excludedKeys());
        config.profileOptionsCache = OptionsFileCodec.withoutForcedExclusions(profile.options());
    }

    /**
     * Warns once per session when the sync server's protocol is older than this
     * client's, so missing features (e.g. account server lists on a stale server)
     * are explained rather than silently dropped. A soft check: sync continues
     * regardless, and connectivity failures are left to the main sync path.
     */
    private void checkServerVersion(Minecraft mc) {
        try {
            ServerInfo info = api.fetchServerInfo();
            if (info.protocol() < Constants.PROTOCOL_VERSION && !serverTooOldToastShown) {
                serverTooOldToastShown = true;
                Toasts.showLater(mc, "universalsettings.toast.serverTooOld");
                Constants.LOG.warn("Sync server protocol {} is older than client {}; some features may not work",
                        info.protocol(), Constants.PROTOCOL_VERSION);
            }
        } catch (Exception e) {
            Constants.LOG.debug("Could not read server version: {}", e.toString());
        }
    }

    private void startupSync(Minecraft mc) {
        ModConfig config = ModConfig.get();
        checkServerVersion(mc);
        try {
            config.globalExclusions = new java.util.ArrayList<>(
                    api.fetchGlobalExclusions(playerUuid(mc)));
        } catch (Exception e) {
            Constants.LOG.debug("Could not refresh account-wide exclusions, using cached copy");
        }
        try {
            if (!config.firstRunDone) {
                firstRun(mc, config);
            } else {
                pullAndApply(mc, config);
            }
            noteOnline(mc);
            refreshProfileCache(mc, null);
            scheduleLivePull(mc);
        } catch (Exception e) {
            // Outages can outlast any fixed retry budget; keep retrying with a
            // backoff capped at five minutes until the server comes back.
            if (stopping) {
                return;
            }
            if (noteAuthFailed(mc)) {
                // The handshake failure latches for the session, so retrying is
                // pointless; the next launch authenticates again.
                Constants.LOG.warn("Not authenticated with the sync server, sync is disabled this session");
                return;
            }
            startupAttempts++;
            long delaySeconds = Math.min(300, 60L << Math.min(startupAttempts - 1, 2));
            Constants.LOG.warn(isConnectivityError(e) ? "Sync server unreachable, retrying in {}s: {}"
                    : "Sync failed, retrying in {}s: {}", delaySeconds, e.toString());
            noteOffline(mc, e);
            scheduleReconcile(mc, delaySeconds);
        }
    }

    /** Network-level failures mean "server outage"; HTTP 4xx/5xx replies do not. */
    private static boolean isConnectivityError(Exception e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.net.ConnectException
                    || t instanceof TransientAuthException
                    || t instanceof java.net.UnknownHostException
                    || t instanceof java.net.SocketException
                    || t instanceof java.io.EOFException
                    || t instanceof java.net.http.HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private void noteOffline(Minecraft mc, Exception e) {
        if (!isConnectivityError(e) || stopping) {
            return;
        }
        if (!offline) {
            offline = true;
            Toasts.showLater(mc, "universalsettings.toast.offline");
        }
    }

    private void noteOnline(Minecraft mc) {
        if (offline) {
            offline = false;
            startupAttempts = 0;
            Toasts.showLater(mc, "universalsettings.toast.reconnected");
        }
    }

    /**
     * Schedules one re-run of the startup sync — the recovery path that ends an
     * outage. No-op when one is already waiting, so retry chains don't stack.
     */
    private void scheduleReconcile(Minecraft mc, long delaySeconds) {
        if (stopping || reconcileScheduled) {
            return;
        }
        reconcileScheduled = true;
        try {
            executor.schedule(() -> {
                reconcileScheduled = false;
                startupSync(mc);
            }, delaySeconds, TimeUnit.SECONDS);
        } catch (RejectedExecutionException ignored) {
            // Executor already shut down; the next launch syncs instead.
            reconcileScheduled = false;
        }
    }

    private void reportError(Minecraft mc, Exception e, Consumer<String> onError) {
        noteAuthFailed(mc);
        noteOffline(mc, e);
        if (isConnectivityError(e)) {
            scheduleReconcile(mc, 60);
        }
        mc.execute(() -> onError.accept(describeError(e)));
    }

    /**
     * Shows the auth-failure toast once per session. Returns whether the session
     * is in the failed-auth state, which latches until the next launch.
     */
    private boolean noteAuthFailed(Minecraft mc) {
        if (!api.auth().isAuthFailed()) {
            return false;
        }
        if (!authFailedToastShown) {
            authFailedToastShown = true;
            Toasts.showLater(mc, "universalsettings.toast.authFailed");
        }
        return true;
    }

    /** Mirrors every profile into the local cache so it keeps working during an outage. */
    private void refreshProfileCache(Minecraft mc, List<ProfileSummary> knownList) {
        try {
            List<ProfileSummary> list = knownList != null ? knownList : api.listProfiles(playerUuid(mc));
            List<ProfileCache.Entry> entries = new ArrayList<>(list.size());
            for (ProfileSummary summary : list) {
                try {
                    api.fetchProfile(playerUuid(mc), summary.name(), gameVersion())
                            .ifPresent(data -> entries.add(ProfileCache.Entry.of(data, summary.isDefault())));
                } catch (IOException e) {
                    // One unreadable profile (an old server can't serve one named
                    // "default" that isn't the default) shouldn't cost the others,
                    // nor its own last good copy.
                    if (isConnectivityError(e)) {
                        throw e;
                    }
                    Constants.LOG.debug("Keeping the cached copy of profile '{}': {}", summary.name(), e.getMessage());
                    ProfileCache.get().find(summary.name())
                            .ifPresent(cached -> entries.add(ProfileCache.Entry.of(cached, summary.isDefault())));
                }
            }
            ProfileCache.get().replaceAll(entries);
        } catch (Exception e) {
            Constants.LOG.debug("Could not refresh the local profile cache: {}", e.toString());
        }
    }

    private void firstRun(Minecraft mc, ModConfig config) throws IOException, InterruptedException {
        Optional<ProfileData> remote = api.fetchProfile(playerUuid(mc), null, gameVersion());
        if (remote.isEmpty()) {
            // Nothing on the sync server yet: silently seed it with the local settings.
            // An auth failure throws before this, so firstRunDone stays unset and the
            // first-run flow retries next launch.
            doPush(mc, config, "default");
            config.activeProfile = "default";
            config.firstRunDone = true;
            config.save();
            Toasts.showLater(mc, "universalsettings.toast.uploaded");
            return;
        }
        ProfileCache.get().update(remote.get(), true);
        boolean localIsDefault = mc.submit(
                () -> DefaultOptionsDetector.isLocalVanillaDefault(mc, optionsFileExisted)).join();
        if (localIsDefault) {
            cacheProfileState(config, remote.get());
            pullAccountServers(mc, config);
            applyOnRenderThread(mc, remote.get());
            config.activeProfile = remote.get().name();
            config.firstRunDone = true;
            recordSyncedState(mc, config, remote.get().updatedAt());
            config.save();
            Toasts.showLater(mc, "universalsettings.toast.synced");
        } else {
            // Local settings differ from vanilla defaults: let the player choose
            // once the title screen is up (see onEndTick).
            List<String> names = new ArrayList<>();
            try {
                api.listProfiles(playerUuid(mc)).forEach(summary -> names.add(summary.name()));
            } catch (Exception e) {
                Constants.LOG.debug("Could not list profiles for the first-run prompt: {}", e.toString());
                names.add(remote.get().name());
            }
            pendingPrompt = new PendingPrompt(remote.get(), names, countDiffering(mc, remote.get()));
        }
    }

    /** How many synced settings applying {@code remote} would change here; logs which. */
    private int countDiffering(Minecraft mc, ProfileData remote) {
        try {
            Map<String, String> local = localSyncable(mc, remote.options());
            List<String> differing = new ArrayList<>();
            remote.options().forEach((key, value) -> {
                // The profile's own ignore list isn't installed until it's accepted.
                if (local.containsKey(key) && !local.get(key).equals(value)
                        && !remote.excludedKeys().contains(key)) {
                    differing.add(key);
                }
            });
            Constants.LOG.info("First-run: profile '{}' differs from local settings in {}",
                    remote.name(), differing);
            return differing.size();
        } catch (IOException e) {
            Constants.LOG.debug("Could not compare local settings with the synced profile", e);
            return 0;
        }
    }

    /**
     * Every few minutes, applies changes another instance made to the active
     * profile while this one runs. Skipped while local edits are waiting to be
     * pushed (the push reconciles those) and while a screen other than the title
     * screen is open, since an options screen would keep showing stale values.
     */
    private void scheduleLivePull(Minecraft mc) {
        if (livePullScheduled || stopping) {
            return;
        }
        livePullScheduled = true;
        try {
            executor.scheduleWithFixedDelay(() -> {
                try {
                    livePull(mc);
                } catch (Exception e) {
                    // A throw would cancel the schedule; the next tick tries again.
                    Constants.LOG.debug("Live sync check failed: {}", e.toString());
                }
            }, LIVE_PULL_MINUTES, LIVE_PULL_MINUTES, TimeUnit.MINUTES);
        } catch (RejectedExecutionException ignored) {
            livePullScheduled = false;
        }
    }

    private void livePull(Minecraft mc) throws IOException, InterruptedException {
        ModConfig config = ModConfig.get();
        if (stopping || offline || reconcileScheduled || !config.enabled || !config.firstRunDone
                || config.activeProfile == null || api.auth().isAuthFailed()) {
            return;
        }
        var screen = Screens.current(mc);
        if (screen != null && !(screen instanceof TitleScreen)) {
            return;
        }
        if (!currentHash(mc, config).equals(config.lastSyncedHash)) {
            return;
        }
        String active = config.activeProfile;
        Optional<ProfileSummary> remote = api.listProfiles(playerUuid(mc)).stream()
                .filter(summary -> summary.name().equals(active))
                .findFirst();
        // A deleted active profile is left for the next launch to re-seed.
        if (remote.isEmpty() || remote.get().updatedAt() == config.lastSyncedAt) {
            return;
        }
        Constants.LOG.info("Profile '{}' changed on another instance, pulling it", active);
        pullAndApply(mc, config);
    }

    private void pullAndApply(Minecraft mc, ModConfig config) throws IOException, InterruptedException {
        Optional<ProfileData> remote = api.fetchProfile(playerUuid(mc), config.activeProfile, gameVersion());
        if (remote.isEmpty()) {
            // Nothing on the sync server (e.g. all profiles were deleted): re-seed
            // from the current settings, like first run does.
            String name = config.activeProfile != null ? config.activeProfile : "default";
            // The profile is gone, so the cached copy says nothing about the server:
            // upload every setting, not a diff against what used to be there.
            config.profileOptionsCache = new LinkedHashMap<>();
            doPush(mc, config, name);
            config.activeProfile = name;
            config.save();
            Toasts.showLater(mc, "universalsettings.toast.uploaded");
            return;
        }
        ProfileData profile = remote.get();
        if (config.activeProfile == null) {
            config.activeProfile = profile.name();
        }
        String previousSyncedHash = config.lastSyncedHash;
        cacheProfileState(config, profile);
        ProfileCache.get().update(profile, null);
        // Adopt the account-wide scope and list first: it may flip serversMode,
        // which decides whether the per-profile list belongs in the hash below.
        pullAccountServers(mc, config);
        String remoteHash = OptionsFileCodec.syncHash(
                OptionsFileCodec.withoutForcedExclusions(profile.options()),
                config.serversMode.equals(ModConfig.SERVERS_PROFILE) ? profile.serversDat() : null);
        if (remoteHash.equals(currentHash(mc, config))) {
            recordSyncedState(mc, config, profile.updatedAt());
            config.save();
            return;
        }
        if (remoteHash.equals(previousSyncedHash)) {
            // The server still holds exactly what we last synced, so the difference
            // is local-only (e.g. edits made during an outage). Push instead of
            // reverting them with the stale remote copy.
            doPush(mc, config, config.activeProfile);
            return;
        }
        applyOnRenderThread(mc, profile);
        recordSyncedState(mc, config, profile.updatedAt());
        config.save();
        if (!remoteHash.equals(config.lastSyncedHash)) {
            // Local-only keys (a newer game version's settings, other mods' entries)
            // aren't in the remote profile yet; upload the merge.
            doPush(mc, config, config.activeProfile);
        }
    }

    private void push() {
        Minecraft mc = Minecraft.getInstance();
        ModConfig config = ModConfig.get();
        if (!config.enabled || !config.firstRunDone || config.activeProfile == null) {
            return;
        }
        try {
            // The account server list is hashed separately, so a list-only edit in
            // ACCOUNT mode won't move the profile hash — check it explicitly.
            if (currentHash(mc, config).equals(config.lastSyncedHash)
                    && !accountServersChanged(mc, config)) {
                return;
            }
            doPush(mc, config, config.activeProfile);
        } catch (Exception e) {
            if (noteAuthFailed(mc)) {
                // Auth failures latch for the session; retrying cannot succeed.
                return;
            }
            Constants.LOG.warn("Sync push failed, will retry: {}", e.toString());
            noteOffline(mc, e);
            pusher.scheduleRetry();
        }
    }

    /**
     * Uploads the local syncable options to {@code profileName}. The server merges
     * them per-key into the stored profile, so keys only other game versions know
     * about survive the push. The local cache and hash are set to the predicted
     * merge result; if another device pushed in the meantime the next pull reconciles.
     */
    private void doPush(Minecraft mc, ModConfig config, String profileName)
            throws IOException, InterruptedException {
        // A push to a non-active profile (save-as flows) merges into content the
        // local cache doesn't track; fetch it as the merge base instead.
        LinkedHashMap<String, String> base;
        if (profileName.equals(config.activeProfile)) {
            base = OptionsFileCodec.withoutForcedExclusions(config.profileOptionsCache);
        } else {
            base = api.fetchProfile(playerUuid(mc), profileName, gameVersion())
                    .map(p -> OptionsFileCodec.withoutForcedExclusions(p.options()))
                    .orElseGet(LinkedHashMap::new);
        }
        Map<String, String> syncable = localSyncable(mc, base);
        // Only send what differs from the profile as this instance last saw it.
        // Re-sending unchanged keys would roll back whatever another instance
        // changed since, because the server merges per key and the last write wins.
        Map<String, String> changed = new LinkedHashMap<>();
        syncable.forEach((key, value) -> {
            if (!Objects.equals(base.get(key), value)) {
                changed.put(key, value);
            }
        });
        // Only PROFILE mode stores the list with the profile; ACCOUNT/OFF handle it
        // through the account-level slot below.
        byte[] serversDat = profileHashServers(mc, config);
        long updatedAt = api.putProfile(
                playerUuid(mc), profileName, changed, serversDat, gameVersion());
        base.putAll(syncable);
        // Every caller makes profileName the active profile, so the cache tracks
        // the profile just written.
        config.profileOptionsCache = base;
        config.lastSyncedHash = OptionsFileCodec.syncHash(base, serversDat);
        // lastSyncedAt stays at the last version actually read: the server merged
        // this diff into whatever it held, which may include another instance's
        // changes this cache doesn't have, so the next live pull must fetch it.
        config.save();
        ProfileCache.get().update(new ProfileData(profileName, base, serversDat,
                gameVersion(), updatedAt, List.of()), null);
        pushAccountServers(mc, config);
        noteOnline(mc);
    }

    /** Turns request failures into something readable on a GUI status line. */
    private static String describeError(Exception e) {
        Constants.LOG.warn("Profile operation failed", e);
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.net.ConnectException
                    || t instanceof java.net.http.HttpConnectTimeoutException
                    || t instanceof java.net.UnknownHostException) {
                return "Can't reach the sync server";
            }
            if (t instanceof java.net.http.HttpTimeoutException) {
                return "The sync server took too long to respond";
            }
        }
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    private void applyOnRenderThread(Minecraft mc, ProfileData profile) {
        mc.submit(() -> {
            applying = true;
            try {
                OptionsApplier.apply(mc, profile);
            } catch (IOException e) {
                Constants.LOG.error("Failed to apply remote profile", e);
            } finally {
                applying = false;
            }
        }).join();
    }

    /**
     * Hash of what the active profile would contain after pushing the current disk
     * state. Using the cached profile content as the base keeps keys from other
     * game versions in the comparison even though vanilla drops them from disk.
     */
    private String currentHash(Minecraft mc, ModConfig config) throws IOException {
        LinkedHashMap<String, String> union = OptionsFileCodec.withoutForcedExclusions(config.profileOptionsCache);
        union.putAll(localSyncable(mc, union));
        return OptionsFileCodec.syncHash(union, profileHashServers(mc, config));
    }

    /**
     * The syncable options on disk, with packs from {@code synced} that this
     * install doesn't have put back into the pack lists (see
     * {@link OptionsFileCodec#keepUninstalledPacks}).
     */
    private static LinkedHashMap<String, String> localSyncable(Minecraft mc, Map<String, String> synced)
            throws IOException {
        LinkedHashMap<String, String> local = OptionsFileCodec.filterSyncable(
                OptionsFileCodec.parse(mc.options.getFile().toPath()));
        OptionsFileCodec.keepUninstalledPacks(local, synced, installedPacks(mc));
        return local;
    }

    /**
     * Ids of the packs this install has. Read off-thread without a render-thread
     * hop, since the quit-time push runs while the render thread waits on it; the
     * repository swaps in a new immutable map on reload, so the read is safe.
     */
    private static Collection<String> installedPacks(Minecraft mc) {
        try {
            return Set.copyOf(mc.getResourcePackRepository().getAvailableIds());
        } catch (Exception e) {
            // Unknown means "assume none installed", which keeps every synced pack.
            return Set.of();
        }
    }

    private void recordSyncedState(Minecraft mc, ModConfig config, long updatedAt) {
        try {
            config.lastSyncedHash = currentHash(mc, config);
            config.lastSyncedAt = updatedAt;
        } catch (IOException e) {
            Constants.LOG.warn("Could not record synced state", e);
        }
    }

    private static byte[] readServersDat(Minecraft mc) throws IOException {
        Path file = mc.gameDirectory.toPath().resolve("servers.dat");
        return Files.exists(file) ? Files.readAllBytes(file) : null;
    }

    /**
     * The server list that participates in the per-profile hash: only in PROFILE
     * mode does the list travel with the profile. In ACCOUNT/OFF mode it's synced
     * (or not) through the account-level slot, so it must stay out of the profile
     * hash or account-only edits would thrash profile pushes.
     */
    private static byte[] profileHashServers(Minecraft mc, ModConfig config) throws IOException {
        return config.serversMode.equals(ModConfig.SERVERS_PROFILE) ? readServersDat(mc) : null;
    }

    private static byte[] decodeCache(String base64) {
        return base64 == null ? null : Base64.getDecoder().decode(base64);
    }

    private static String encodeCache(byte[] bytes) {
        return bytes == null ? null : Base64.getEncoder().encodeToString(bytes);
    }

    /** True when the local server list diverges from the synced account-level copy. */
    private boolean accountServersChanged(Minecraft mc, ModConfig config) throws IOException {
        return config.serversAccountScoped()
                && !Arrays.equals(readServersDat(mc), decodeCache(config.accountServersDatCache));
    }

    /**
     * Pushes the local server list to the account-wide slot when it changed. No-op
     * unless in ACCOUNT mode, or when the server predates the account endpoint.
     */
    private void pushAccountServers(Minecraft mc, ModConfig config)
            throws IOException, InterruptedException {
        if (!accountServersChanged(mc, config)) {
            return;
        }
        byte[] local = readServersDat(mc);
        if (api.putAccountServers(playerUuid(mc), ModConfig.SERVERS_ACCOUNT, local)) {
            config.accountServersDatCache = encodeCache(local);
            config.save();
        }
    }

    /**
     * Pulls the account-wide server list and scope. The scope is the account-wide
     * source of truth, so it's adopted into the local mode. In ACCOUNT mode the
     * account list is written to disk (or seeded from this machine when the slot is
     * still empty). No-op when the server predates the account endpoint.
     */
    private void pullAccountServers(Minecraft mc, ModConfig config)
            throws IOException, InterruptedException {
        Optional<AccountServers> remote = api.fetchAccountServers(playerUuid(mc));
        if (remote.isEmpty()) {
            return;
        }
        AccountServers account = remote.get();
        if (account.scope() != null) {
            config.serversMode = account.scope();
        }
        if (config.serversAccountScoped()) {
            if (account.serversDat() != null) {
                OptionsApplier.applyServersDat(mc, account.serversDat());
                config.accountServersDatCache = encodeCache(account.serversDat());
            } else {
                // The account slot is empty (e.g. just enabled): seed it from here.
                byte[] local = readServersDat(mc);
                if (local != null
                        && api.putAccountServers(playerUuid(mc), ModConfig.SERVERS_ACCOUNT, local)) {
                    config.accountServersDatCache = encodeCache(local);
                }
            }
        }
        config.save();
    }

    private static UUID playerUuid(Minecraft mc) {
        return ClientInfo.playerId(mc.getUser());
    }

    private static String gameVersion() {
        return ClientInfo.gameVersion();
    }

    public static String deviceProfileName() {
        String name = "device";
        try {
            name = InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {
        }
        name = name.replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (name.isEmpty()) {
            name = "device";
        }
        return name.length() > 32 ? name.substring(0, 32) : name;
    }
}
