package nl.whitemcwizard.universalsettings.ui;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Human-readable names for options.txt keys, for the Ignored Settings list.
 * Uses the game's own caption where one exists, then a name from this mod's
 * language file, and falls back to the raw key.
 */
final class SettingLabels {

    // options.txt keys whose caption isn't "options.<key>", taken from the
    // OptionInstance each key is saved from in 1.20.1, 1.21.11 and 26.2. Tried
    // in order; a version that lacks one falls through to the next candidate.
    private static final Map<String, List<String>> CAPTIONS = Map.ofEntries(
            Map.entry("autoSuggestions", List.of("options.autoSuggestCommands")),
            Map.entry("backgroundForChatOnly", List.of("options.accessibility.text_background")),
            Map.entry("bobView", List.of("options.viewBobbing")),
            Map.entry("chatColors", List.of("options.chat.color")),
            Map.entry("chatDelay", List.of("options.chat.delay_instant")),
            Map.entry("chatHeightFocused", List.of("options.chat.height.focused")),
            Map.entry("chatHeightUnfocused", List.of("options.chat.height.unfocused")),
            Map.entry("chatLineSpacing", List.of("options.chat.line_spacing")),
            Map.entry("chatLinks", List.of("options.chat.links")),
            Map.entry("chatLinksPrompt", List.of("options.chat.links.prompt")),
            Map.entry("chatOpacity", List.of("options.chat.opacity")),
            Map.entry("chatScale", List.of("options.chat.scale")),
            Map.entry("chatVisibility", List.of("options.chat.visibility")),
            Map.entry("chatWidth", List.of("options.chat.width")),
            Map.entry("chunkSectionFadeInTime", List.of("options.chunkFade")),
            Map.entry("cloudRange", List.of("options.renderCloudsDistance")),
            Map.entry("darkMojangStudiosBackground", List.of("options.darkMojangStudiosBackgroundColor")),
            Map.entry("enableVsync", List.of("options.vsync")),
            Map.entry("graphicsMode", List.of("options.graphics")),
            Map.entry("graphicsPreset", List.of("options.graphics.preset")),
            Map.entry("highContrast", List.of("options.accessibility.high_contrast")),
            Map.entry("highContrastBlockOutline", List.of("options.accessibility.high_contrast_block_outline")),
            Map.entry("invertXMouse", List.of("options.invertMouseX")),
            Map.entry("invertYMouse", List.of("options.invertMouseY", "options.invertMouse")),
            Map.entry("lang", List.of("options.language.title", "options.language")),
            Map.entry("maxAnisotropyBit", List.of("options.maxAnisotropy")),
            Map.entry("maxFps", List.of("options.framerateLimit")),
            Map.entry("menuBackgroundBlurriness", List.of("options.accessibility.menu_background_blurriness")),
            Map.entry("mouseSensitivity", List.of("options.sensitivity")),
            Map.entry("musicFrequency", List.of("options.music_frequency")),
            Map.entry("narratorHotkey", List.of("options.accessibility.narrator_hotkey")),
            Map.entry("notificationDisplayTime", List.of("options.notifications.display_time")),
            Map.entry("panoramaScrollSpeed", List.of("options.accessibility.panorama_speed")),
            Map.entry("preferredGraphicsBackend", List.of("options.graphicsApi")),
            Map.entry("saveChatDrafts", List.of("options.chat.drafts")),
            Map.entry("showAutosaveIndicator", List.of("options.autosaveIndicator")),
            Map.entry("soundDevice", List.of("options.audioDevice")),
            Map.entry("textBackgroundOpacity", List.of("options.accessibility.text_background_opacity"))
    );

    private SettingLabels() {
    }

    static String of(String key) {
        if (key.startsWith("key_")) {
            String binding = key.substring("key_".length());
            return exists(binding) ? I18n.get("universalsettings.setting.keybind", I18n.get(binding)) : key;
        }
        if (key.startsWith("soundCategory_")) {
            return firstExisting(key, "soundCategory." + key.substring("soundCategory_".length()));
        }
        if (key.startsWith("modelPart_")) {
            return firstExisting(key, "options.modelPart." + key.substring("modelPart_".length()));
        }
        // Mod names first: some vanilla captions on toggles ("Sneak") or buttons
        // ("Realms Notifications...") read wrong as a setting name.
        List<String> candidates = new ArrayList<>();
        candidates.add("universalsettings.setting." + key);
        candidates.addAll(CAPTIONS.getOrDefault(key, List.of()));
        candidates.add("options." + key);
        return firstExisting(key, candidates);
    }

    // I18n.exists is gone in 26.4; Language.has works on every supported version.
    private static boolean exists(String translationKey) {
        return Language.getInstance().has(translationKey);
    }

    private static String firstExisting(String fallback, String... translationKeys) {
        return firstExisting(fallback, List.of(translationKeys));
    }

    private static String firstExisting(String fallback, List<String> translationKeys) {
        for (String translationKey : translationKeys) {
            if (exists(translationKey)) {
                // Captions like "Language..." and "Resource Packs..." are button labels.
                return I18n.get(translationKey).replaceAll("(\\.\\.\\.|…)$", "");
            }
        }
        return fallback;
    }
}
