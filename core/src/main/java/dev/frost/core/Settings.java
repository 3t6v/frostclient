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
    public boolean fpsShowAverage = true;
    public boolean fpsShowOnePercentLow = true;
    public boolean fpsColorByValue = true;
    public int fpsBackground = 0x990B1B33;
    public int fpsTextColor = 0xFFE8F6FF;
}
