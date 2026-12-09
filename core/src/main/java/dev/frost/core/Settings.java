package dev.frost.core;

/** All user settings. Public primitive/String fields are saved automatically by PropsMapper. */
public final class Settings {
    // payment toasts
    public boolean notificationsEnabled = true;
    public int toastDurationMillis = 4000;
    public int toastSlideMillis = 350;
    public int toastOffsetX = 10;
    public int toastOffsetY = 10;
    public float toastScale = 1.0f;
    public int toastBackground = 0xD00B1B33;   // dark navy
    public int toastAccent = 0xFF7FD6FF;       // icy blue
    public int toastText = 0xFFFFFFFF;
    public int dedupWindowMillis = 1500;
    public boolean toastShowBackground = false;  // transparent by default: icon + name only
    public boolean toastShowDetails = true;      // second line: amount + game name, e.g. "10M - Paper"
    // FPS HUD
    public boolean fpsEnabled = true;
    public int fpsX = 6, fpsY = 6;
    public float fpsScale = 1.0f;
    public int hudBackground = 0xB0101A2C;
    // frame time pill (ms)
    public boolean frameTimeEnabled = true;
    public int frameTimeX = 6, frameTimeY = 26;
    public float frameTimeScale = 1.0f;
    // clock pill (x = -1 means top-right corner until you move it)
    public boolean clockEnabled = true;
    public int clockX = -1, clockY = 6;
    public float clockScale = 1.0f;
    public boolean clock24h = true;
    // CPS counter pill
    public boolean cpsEnabled = true;
    public int cpsX = 6, cpsY = 46;
    public float cpsScale = 1.0f;
    // coordinates pill
    public boolean coordsEnabled = false;
    public int coordsX = 6, coordsY = 66;
    public float coordsScale = 1.0f;
    // ping pill
    public boolean pingEnabled = false;
    public int pingX = 6, pingY = 86;
    public float pingScale = 1.0f;
    // keystrokes (x/y < 0 = automatic)
    public boolean keysEnabled = true;
    public int keysX = 6, keysY = 110;
    public float keysScale = 1.0f;
    public boolean keysShowCps = true;
    public boolean keysShowSpace = true;
    // armor status (x = -1 means right edge until moved)
    public boolean armorEnabled = true;
    public int armorX = -1, armorY = 30;
    public float armorScale = 1.0f;
    public boolean armorHorizontal = false;
    public boolean armorShowPercent = true;
    public int armorWarnPercent = 15;
    // Spotify now-playing card (x/y < 0 = automatic: left edge, bottom)
    public boolean spotifyEnabled = false;
    public String spotifyClientId = "";
    public int spotifyX = 6, spotifyY = -1;
    public float spotifyScale = 1.0f;
    public boolean spotifyExpanded = true;
    public int spotifySource = 0;               // 0 = automatic (reads the Spotify app on this PC), 1 = Spotify Web API login
    // synced lyrics (x/y < 0 = centered near the bottom)
    public boolean lyricsEnabled = false;
    public int lyricsX = -1, lyricsY = -1;
    public float lyricsScale = 1.0f;
    public int lyricsLines = 3;
    public int lyricsOffsetMs = 0;
    public int lyricsStyle = 0;                 // 0 = stack on screen, 1 = orbit around the player
    public int lyricsOrbitSpeed = 8;            // degrees per second
    // Discord Rich Presence (needs your own Discord application id)
    public boolean discordEnabled = false;
    public String discordClientId = "";
    public String discordDetails = "Playing Minecraft";
    public String discordState = "{status}";
    public String discordImage = "";
    public boolean discordShowServer = false;
    public boolean discordShowSong = false;
    // crosshair: style 0 cross, 1 dot, 2 ring, 3 T-shape
    public boolean crosshairEnabled = false;
    public int crosshairStyle = 0;
    public int crosshairSize = 6;
    public int crosshairThickness = 1;
    public int crosshairGap = 2;
    public boolean crosshairOutline = true;
    public boolean crosshairDot = false;
    public boolean crosshairDynamic = true;
    public boolean crosshairHitMarker = false;
    public int crosshairColor = 0xFFE8F6FF;
    public float crosshairOpacity = 0.9f;
    public boolean fpsShowAverage = true;
    public boolean fpsShowOnePercentLow = true;
    public boolean fpsColorByValue = true;
    public int fpsBackground = 0x990B1B33;
    public int fpsTextColor = 0xFFE8F6FF;
}
