package dev.frost.spotify;

import dev.frost.util.Json;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Turns Spotify Web API JSON into plain objects. Tolerant of missing fields; never throws. */
public final class SpotifyParser {
    private SpotifyParser() {}

    /** Body of GET /v1/me/player/currently-playing. Ads and unknown item types give empty. */
    public static Optional<NowPlaying> parseCurrentlyPlaying(String json, long fetchedAt) {
        try {
            Map<String, Object> root = Json.obj(Json.parse(json));
            Map<String, Object> item = Json.obj(root, "item");
            if (root == null || item == null) return Optional.empty();
            String type = Json.str(root, "currently_playing_type");
            if (type != null && !type.equals("track") && !type.equals("episode")) return Optional.empty();
            String title = Json.str(item, "name");
            if (title == null) return Optional.empty();

            String artist = "", album = ""; List<Object> images = null;
            Map<String, Object> albumObj = Json.obj(item, "album");
            if (albumObj != null) { album = nz(Json.str(albumObj, "name")); images = Json.list(albumObj, "images"); }
            List<Object> artists = Json.list(item, "artists");
            if (artists != null) {
                StringBuilder b = new StringBuilder();
                for (Object a : artists) { String n = Json.str(Json.obj(a), "name"); if (n != null) { if (b.length() > 0) b.append(", "); b.append(n); } }
                artist = b.toString();
            }
            Map<String, Object> show = Json.obj(item, "show");                      // podcast episode
            if (show != null) { artist = nz(Json.str(show, "name")); if (images == null) images = Json.list(item, "images"); }

            return Optional.of(new NowPlaying(nz(Json.str(item, "id")), title, artist, album, pickCover(images),
                Json.num(item, "duration_ms", 0), Json.num(root, "progress_ms", 0), Json.bool(root, "is_playing", false), fetchedAt));
        } catch (RuntimeException e) { return Optional.empty(); }
    }

    /** Smallest image that is at least 64px wide (cheap to download), else the largest available. */
    static String pickCover(List<Object> images) {
        if (images == null) return null;
        String best = null; long bestW = Long.MAX_VALUE, biggest = -1; String biggestUrl = null;
        for (Object o : images) {
            Map<String, Object> im = Json.obj(o);
            String url = Json.str(im, "url"); long w = Json.num(im, "width", 0);
            if (url == null) continue;
            if (w >= 64 && w < bestW) { bestW = w; best = url; }
            if (w > biggest) { biggest = w; biggestUrl = url; }
        }
        return best != null ? best : biggestUrl;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    // ---------------------------------------------------------------- token endpoint
    public record Token(String access, String refresh, long expiresAtMillis) {}

    /** Body of POST accounts.spotify.com/api/token. {@code refresh} is null when Spotify did not send a new one. */
    public static Optional<Token> parseToken(String json, long now) {
        try {
            Map<String, Object> m = Json.obj(Json.parse(json));
            String access = Json.str(m, "access_token");
            if (access == null || access.isEmpty()) return Optional.empty();
            return Optional.of(new Token(access, Json.str(m, "refresh_token"), now + Json.num(m, "expires_in", 3600) * 1000L));
        } catch (RuntimeException e) { return Optional.empty(); }
    }

    /** Spotify error bodies look like {"error":{"status":401,"message":"..."}} or {"error":"invalid_grant","error_description":"..."}. */
    public static String parseError(String json) {
        try {
            Map<String, Object> m = Json.obj(Json.parse(json));
            Map<String, Object> e = Json.obj(m, "error");
            if (e != null) return Json.str(e, "message");
            String d = Json.str(m, "error_description");
            return d != null ? d : Json.str(m, "error");
        } catch (RuntimeException ex) { return null; }
    }
}
