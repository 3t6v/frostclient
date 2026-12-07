# Frost Client

## Layout
    core/        version-independent logic, 94 self-test checks, no Minecraft dependency
    mc-1.21.11/  Fabric adapter, Yarn mappings, Java 21
    mc-26/       Fabric adapter, Mojang names, Java 25 (Minecraft 26.2 and 26.3)

## Status (honest)
| Feature | State |
|---|---|
| Payment parsing, categories (Paper/Arrow/Blackjack), dedup, local stats, leaderboard, persistence | done, tested |
| Settings persistence, HUD drag/clamp logic, FPS stats + FPS HUD, payment toasts (animation math), CPS, armor math, LRC lyrics parser, Spotify PKCE | done, tested (logic only) |
| Fabric adapters (draw calls, chat hook, HUD hook) | written, **never compiled or run** |
| Main GUI screen, HUD editor screen, keybinds, themes, emotes, Spotify network + HUD, lyrics HUD, sky, outline, PvP (freelook, zoom, viewmodel, FOV, motion blur, swing), crosshair, armor/keystrokes/CPS HUD widgets, Discord RPC, sounds | **not built yet** |
| Compiled `.jar` | **not produced** (authoring sandbox had no internet) |

## Build
    ./gradlew :core:selfTest                              # tests, no Minecraft
    ./gradlew :mc-1.21.11:build                           # JDK 21
    ./gradlew :mc-26:build                                # JDK 25, targets 26.3
    ./gradlew :mc-26:build -Pminecraft_version=26.2       # target 26.2
Needs Gradle 9.4+. Jars land in `mc-*/build/libs/`. Version numbers (Loom 1.15, Fabric API 0.141.6 / 0.161.0, loader 0.19.5) come from public changelogs, not a successful build, so confirm at https://fabricmc.net/develop.

## Launchers
| Launcher | How |
|---|---|
| Prism, Modrinth App | Create a Fabric instance for the matching Minecraft version, add Fabric API, drop the jar in `mods/`. Standard path. |
| Lunar Client | Official docs say Fabric mods load on 1.16.5+ via the Fabric add-on (profile > Mods). Third-party articles claim otherwise, so test it. Lunar bundles its own Sodium/Iris and may conflict with some mods. |
| Dawn | Could not find authoritative documentation. Lunar can import Dawn packs, but I cannot confirm Dawn loads Fabric mods natively. Treat as unverified. |

## Must verify
1. `PaymentParser.defaultPatterns()` are guesses at DonutSMP wording. Paste real lines and I will fix them.
2. Only system messages are parsed; player chat is spoofable.
3. Stats are local. "Payout ratio" is payments received per payment sent, not a true win rate.
4. Servers may restrict client mods; this mod only reads chat and draws overlays.

## Build with GitHub Actions (no local setup)
1. Create a free GitHub repo and upload this whole folder (keep the `.github` folder).
2. Open the repo's **Actions** tab and wait for "Build Frost Client" (or press Run workflow).
3. Click a finished run, then download the `frostclient-mc-...` artifacts at the bottom: one jar per Minecraft version.
4. If a job is red, open it, copy the log text around the first `error:` line, and send it to Claude.
