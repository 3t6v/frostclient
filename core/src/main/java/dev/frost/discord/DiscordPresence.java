package dev.frost.discord;

import dev.frost.core.PlayerState;
import dev.frost.core.Settings;
import dev.frost.spotify.NowPlaying;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builds the Discord "activity" from settings and what the game reports. Pure, so it is easy to test. */
public final class DiscordPresence {
    private DiscordPresence() {}

    public static String status(Settings s, PlayerState p) {
        if (!p.inWorld) return "In the main menu";
        if (!p.multiplayer) return "Playing singleplayer";
        return s.discordShowServer && p.server != null && !p.server.isBlank() ? "Playing on " + p.server : "Playing multiplayer";
    }

    static String fill(String template, Map<String, String> vars) {
        String t = template == null ? "" : template;
        for (Map.Entry<String, String> e : vars.entrySet()) t = t.replace("{" + e.getKey() + "}", e.getValue());
        t = t.replaceAll("\\{[a-z]+}", "").replaceAll("\\s+", " ").trim();
        return t.length() > 128 ? t.substring(0, 128) : t;
    }

    /** @return the activity map, never null (Discord needs at least one text field; falls back to "Playing Minecraft"). */
    public static Map<String, Object> build(Settings s, PlayerState p, NowPlaying song, long startEpochSeconds) {
        String mode = p.gameMode == null || p.gameMode.isEmpty() ? "" : p.gameMode.substring(0, 1).toUpperCase() + p.gameMode.substring(1).toLowerCase();
        String songText = s.discordShowSong && song != null && song.playing() ? song.title() + " - " + song.artist() : "";
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("status", status(s, p)); vars.put("mode", mode); vars.put("song", songText);
        String details = fill(s.discordDetails, vars), state = fill(s.discordState, vars);
        Map<String, Object> a = new LinkedHashMap<>();
        if (details.length() >= 2) a.put("details", details);
        if (state.length() >= 2) a.put("state", state);
        if (!a.containsKey("details") && !a.containsKey("state")) a.put("details", "Playing Minecraft");
        Map<String, Object> ts = new LinkedHashMap<>(); ts.put("start", startEpochSeconds); a.put("timestamps", ts);
        String img = s.discordImage == null ? "" : s.discordImage.trim();
        if (!img.isEmpty()) {
            Map<String, Object> assets = new LinkedHashMap<>();
            assets.put("large_image", img); assets.put("large_text", "Frost Client");
            a.put("assets", assets);
        }
        return a;
    }
}
