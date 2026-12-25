package nl.whitemcwizard.universalsettings.options;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import nl.whitemcwizard.universalsettings.config.ModConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads and writes options.txt as an ordered key-value map. Values may themselves
 * contain {@code :}, so lines are split on the first colon only.
 */
public final class OptionsFileCodec {

    // Vanilla writes the pack lists with a plain Gson, so this matches its encoding.
    private static final Gson GSON = new Gson();
    private static final List<String> PACK_LIST_KEYS = List.of("resourcePacks", "incompatibleResourcePacks");

    private OptionsFileCodec() {
    }

    /**
     * Puts packs from the synced lists back into {@code local}'s lists when this
     * install doesn't have them. Vanilla drops a selected pack that doesn't exist
     * from options.txt on load, which must not read as "the player turned it off"
     * and wipe it from every other install. A pack that is installed here but not
     * selected was turned off, so it stays out. Restored packs keep their position
     * relative to the pack before them in the synced order.
     */
    public static void keepUninstalledPacks(Map<String, String> local, Map<String, String> synced,
                                            Collection<String> installed) {
        for (String key : PACK_LIST_KEYS) {
            List<String> localPacks = readPackList(local.get(key));
            List<String> syncedPacks = readPackList(synced.get(key));
            if (localPacks == null || syncedPacks == null) {
                continue;
            }
            List<String> merged = new ArrayList<>(localPacks);
            for (int i = 0; i < syncedPacks.size(); i++) {
                String pack = syncedPacks.get(i);
                if (merged.contains(pack) || installed.contains(pack)) {
                    continue;
                }
                int position = 0;
                for (int j = i - 1; j >= 0; j--) {
                    int previous = merged.indexOf(syncedPacks.get(j));
                    if (previous >= 0) {
                        position = previous + 1;
                        break;
                    }
                }
                merged.add(position, pack);
            }
            if (!merged.equals(localPacks)) {
                local.put(key, GSON.toJson(merged));
            }
        }
    }

    private static List<String> readPackList(String value) {
        if (value == null) {
            return null;
        }
        try {
            return GSON.fromJson(value, new TypeToken<List<String>>() {
            }.getType());
        } catch (Exception e) {
            return null;
        }
    }

    public static LinkedHashMap<String, String> parse(Path file) throws IOException {
        LinkedHashMap<String, String> entries = new LinkedHashMap<>();
        if (!Files.exists(file)) {
            return entries;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            int sep = line.indexOf(':');
            if (sep < 0) {
                continue;
            }
            entries.put(line.substring(0, sep), line.substring(sep + 1));
        }
        return entries;
    }

    public static void write(Path file, Map<String, String> entries) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            sb.append(entry.getKey()).append(':').append(entry.getValue()).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    /**
     * Drops only the force-excluded keys, ignoring the player's exclusion lists.
     * For profile content that must be complete regardless of what the current
     * profile/instance happens to ignore.
     */
    public static LinkedHashMap<String, String> withoutForcedExclusions(Map<String, String> entries) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>(entries);
        result.keySet().removeIf(ModConfig::isForceExcluded);
        return result;
    }

    public static LinkedHashMap<String, String> filterSyncable(Map<String, String> entries) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        ModConfig config = ModConfig.get();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!config.isExcluded(entry.getKey())) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    /**
     * Canonical hash of the synced state, used to decide whether anything actually
     * changed since the last push/pull.
     */
    public static String syncHash(Map<String, String> syncableEntries, byte[] serversDat) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Map.Entry<String, String> entry : new TreeMap<>(syncableEntries).entrySet()) {
                digest.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) ':');
                digest.update(entry.getValue().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
            if (serversDat != null) {
                digest.update(serversDat);
            }
            // HexFormat would be nicer, but 1.17 still runs on Java 16
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest.digest()) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
