package dev.frost.spotify;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure helpers for Spotify's Authorization Code + PKCE flow (no client secret anywhere). */
public final class SpotifyAuth {
    private SpotifyAuth() {}

    public static final String SCOPES = "user-read-playback-state user-read-currently-playing";

    public static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    public static String form(Map<String, String> p) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : p.entrySet()) { if (b.length() > 0) b.append('&'); b.append(enc(e.getKey())).append('=').append(enc(e.getValue())); }
        return b.toString();
    }

    public static String authorizeUrl(String clientId, String redirectUri, String challenge, String state) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("client_id", clientId); p.put("response_type", "code"); p.put("redirect_uri", redirectUri);
        p.put("scope", SCOPES); p.put("code_challenge_method", "S256"); p.put("code_challenge", challenge); p.put("state", state);
        return "https://accounts.spotify.com/authorize?" + form(p);
    }

    /** Result of the browser coming back to our loopback address. */
    public record Callback(String code, String error) {}

    /**
     * Parses "GET /callback?code=..&state=.. HTTP/1.1". Returns null for anything that is not the callback
     * (favicon requests etc). A wrong or missing state is reported as an error, never accepted.
     */
    public static Callback parseCallback(String requestLine, String expectedState) {
        if (requestLine == null) return null;
        String[] parts = requestLine.split(" ");
        if (parts.length < 2 || !parts[0].equals("GET")) return null;
        String target = parts[1];
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        if (!path.equals("/callback")) return null;
        Map<String, String> params = new LinkedHashMap<>();
        if (q >= 0) for (String kv : target.substring(q + 1).split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0) params.put(URLDecoder.decode(kv.substring(0, eq), StandardCharsets.UTF_8), URLDecoder.decode(kv.substring(eq + 1), StandardCharsets.UTF_8));
        }
        String state = params.get("state");
        if (state == null || !MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8), expectedState.getBytes(StandardCharsets.UTF_8)))
            return new Callback(null, "State mismatch: the login did not come from this app");
        if (params.containsKey("error")) return new Callback(null, "Spotify said: " + params.get("error"));
        String code = params.get("code");
        return code == null || code.isEmpty() ? new Callback(null, "No code in the response") : new Callback(code, null);
    }
}
