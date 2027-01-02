# HollaHard Spades — iOS Build Handoff Spec (for MacBook Pro + Xcode)

## Goal
Build and run **HollaHard Spades** (`com.hollahard.spades`) on the user's wife's **iPhone 18** via **Xcode on MacBook Pro** (signed with a **free Apple ID** personal team — no \$99/year fee needed yet; Android Google Play & Amazon Appstore launch first).

## Current Repo State (`https://github.com/Hollahard/spades`, branch `main`)
- **`:core`** is now **100% pure Kotlin with ZERO `java.*` imports**! Contains:
  - 5 game modes: `STANDARD`, `MIRROR`, `SUICIDE`, `WHIZ`, `CUTTHROAT` (4P solo, 10 or 5 bag limit)
  - 3 Joker deck options: `NONE`, `TWO_JOKERS`, `THREE_JOKERS_DEUCE` (`2♠` > `A♠`)
  - Official Bicycle/Hardwood rules, TRAM (`TramCalculator`), trick resolver, bag meter, Blind Nil (Round 2+, `<= 0` or trailing by `100+`), First-Hand Boston, 200/300/500 goals + matching negative elimination
  - `SmartHeuristicAi`: Easy (45%), Medium (75%), Hard (100%), partner ducking, suit-cut memory, `≥6` bag + `≥85%` bid-share high non-spade discard, Nil & Blind Nil partner cover (cuts with spade if void, leads high non-spade for Blind Nil), NPC Nil/Blind Nil self-avoidance
  - Per-profile, per-mode stats (`statsByMode`) + per-mode adaptive EMA learning (`partnerModelsByMode`: 3-game warm-up gate, 200-match cap, O(1) ~200B/mode)
  - PIN-free local profiles (`createLocalProfile(username)`, one-tap switch, confirm-delete)
  - Online wire protocol (`kotlinx.serialization`): `SanitizedTableState`, `ClientWsMessage`, `ServerWsMessage`, `RoomHouseRules`, `TableStateProjector`
- **`iosApp/`** already contains:
  - `iosApp/iosApp/Audio/` — **39 native AAC `.m4a` clips** (30 expressive neural male/female voice bites + 9 SFX, `456 KB` total)
  - `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/icon-1024.png` + `Contents.json` (full-bleed `1024×1024` RGB PNG)
  - `iosApp/iosApp/welcome_splash.jpg`
  - `iosApp/iosApp/Info.plist` (portrait lock, `spades://join`, dark status bar, `CADisableMinimumFrameDurationOnPhone=true`)
  - `iosApp/iosApp/PrivacyInfo.xcprivacy` (Apple Privacy Manifest: zero tracking, UserDefaults `CA92.1`)
  - `iosApp/iosApp/iOSApp.swift`, `iosApp/iosApp/ContentView.swift`, `iosApp/README_IOS.md`
- **`server/`** is live at `https://hollahard-spades-server.onrender.com`:
  - `GET /health`
  - `GET /privacy` (HTTP 200)
  - `GET /join?code=SPD-XXXX` (invite fallback HTML page)
  - `GET /.well-known/assetlinks.json` (`com.hollahard.spades`, env `ASSET_LINKS_SHA256`)
  - `GET /.well-known/apple-app-site-association` (`com.hollahard.spades`, env `APPLE_TEAM_ID` placeholder)

## Exact Tasks to Run on the MacBook Pro
1. `git pull origin main` and verify `java -version` (JDK 21), `xcodebuild -version`, and connected **iPhone 18** (`xcrun devicectl list devices`).
2. **Choose fastest path to compile on MacBook Pro:**
   - **Recommended (KMP + Compose Multiplatform):**
     - Convert `:core` (`core/build.gradle.kts`) to `kotlin("multiplatform")` with `jvm()`, `iosArm64()`, `iosSimulatorArm64()` (keep `SERVER_ONLY=true` Render Docker build passing via `jvm()`!).
     - Create `composeApp/` module sharing all UI screens (`WelcomeScreen`, `LobbyScreen`, `SpadesTableScreen`), components (`TrickCenterView`, `DeckShuffleOverlay`, `OpponentBadgeView`, `PlayerHandView`, `BiddingBar`, `GameRulesDialog`, `GameSettingsDialog`, `ProfileStatsDialog`, `ScoreSheetModal`, `TramButton`, `TurnTimerPopup`, `VectorIcons`), `theme/Color.kt` (all 3 themes: Classic Wood, Casino Royal, Steel Lounge), and `SpadesGameViewModel`.
     - Implement iOS `actual` / bridge adapters:
       1. **Audio & Voice Bites (`AVAudioPlayer`):** Load `.m4a` clips from `iosApp/iosApp/Audio/` matching exact filenames (`bite_cut_1..5_{m,f}.m4a`, `bite_over_1..6_{m,f}.m4a`, `bite_ace_1..4_{m,f}.m4a`, `card_shuffle.m4a`, `card_slide.m4a`, `playcard1..5.m4a`, `spades_broken.m4a`, `trick_clear.m4a`). Use the 21 female names set from `VoiceBiteManager.kt` (`latoya`, `brenda`, `ruth`, `claudia`, `cynthia`, `denise`, `lucy`, `felicia`, `gloria`, `jocelyn`, `nancy`, `miranda`, `monica`, `nadine`, `rhonda`, `simone`, `teresa`, `valerie`, `vanessa`, `rosa`, `yvonne`).
       2. **Persistence:** `NSUserDefaults` for local profiles (`spades_profiles_prefs`) and saved mid-hand snapshot; **iOS Keychain** for online session JWT/refresh tokens.
       3. **Networking:** Ktor Client `Darwin` engine (HTTPS + WSS, 60s connect timeout for Render cold start, 300s WebSocket keepalive).
       4. **Platform UI hooks:** `UIActivityViewController` (Share Invite), `UIApplication.shared.open` (Privacy Policy URL), `UIImpactFeedbackGenerator` (haptics).
     - Export `MainViewControllerKt.MainViewController()` consumed by `iosApp/iosApp/ContentView.swift`.
   - **Alternative (if Compose Multiplatform plugin conflicts with AGP 9.0.1):**
     - Compile `:core` directly to `SpadesCore.xcframework` (`iosArm64` + `iosSimulatorArm64`) and build a clean native SwiftUI shell reusing every audio `.m4a`, icon, splash, and color token from `app/src/main/kotlin/com/spades/game/ui/theme/Color.kt`.
3. **Create `iosApp/iosApp.xcodeproj`**, configure **Bundle ID `com.hollahard.spades`**, enable **Automatically manage signing** with your **free Personal Team** (Apple ID), deploy to the connected **iPhone 18**, and verify:
   - Welcome splash → Lobby (PIN-free profile creation, collapsible Game Mode dropdown, `📖 Rules`, Table Theme selector, `Friends [BETA]` tab)
   - All 3 table themes with symmetric `8.dp` `Lead:` / `Book #` spacing
   - 3.7s 4-phase deck shuffle animation + buzzing cyan `PathMeasure` turn lights
   - Male/female `.m4a` voice bites on spade cuts, over-cuts, and Ace beats
   - Full Standard match through Game Over + Rematch
   - Optional Friends (Beta) invite room against Render

## Critical Constraints
- **Do NOT break Android (`:app`) or Render Docker builds (`SERVER_ONLY=true`).**
- Keep `com.hollahard.spades` as Bundle ID / `applicationId`.
- Do NOT commit any Apple signing certificates, provisioning profiles, or `keystore.properties`.
- **Keep Android `app-debug.apk` Google Drive sync intact** if touching shared Kotlin files (`./gradlew :core:jvmTest :server:test :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease` must remain green).

## Cross-Platform Multiplayer Fixes (Android + iPhone Testing, Jan 2027)
Apply these matching fixes in the iOS KMP/SwiftUI client to resolve `NSPOSIXErrorDomain Code=53`:
1. **Handle iOS background WebSocket abort (`NSPOSIXErrorDomain Code=53`):**
   - iOS kills active `NSURLSessionWebSocketTask` connections when switching apps (e.g., tapping an invite link in Safari/Messages or locking the screen).
   - Map `NSPOSIXErrorDomain Code=53` / `-1005` / `-1009` / `Software caused connection abort` to a friendly status message (never dump raw `NSError` text in the red banner).
   - Trigger `onAppForegrounded()` -> `reconnectOnlineRoom()` on `UIApplication.didBecomeActiveNotification` / `scenePhase == .active`.
2. **Stay on Friends tab after invite deep link:**
   - Do NOT key `selectedTab` on `remember(activeSession, pendingInviteCode)` (clearing `pendingInviteCode` bounces users back to `Local`). Mirror Android's `LaunchedEffect(pendingInviteCode)` and `LaunchedEffect(onlineRoom?.roomCode)` fix in `LobbyScreen.kt`.
3. **Explicit Exit & Disconnect button:**
   - Wire both booth and room-lobby **Exit & Disconnect** buttons (and `Leave Table`) to send `ClientWsMessage.LeaveRoom` and immediately close the WebSocket so server rooms aren't left hanging.
4. **Server note:** Render `RoomManager.kt` now closes rooms immediately when all humans explicitly leave/convert to bots, and sweeps disconnected rooms with 0 humans after 5 minutes (matching the keepalive window).
5. **Rejoin button, 5-min screen awake, silent re-auth, auto-dash code:**
   - Show a top-of-table **`↻ Reconnect`** button whenever `isOnlineMatch && !onlineConnected`.
   - Keep screen awake for 5 minutes after last user interaction (`UIApplication.shared.isIdleTimerDisabled = true` with a 5-minute reset `Timer`, cleared in `scenePhase != .active`).
   - On `401` / `1008` WebSocket close (after Render cold start/restart), **silently re-authenticate** with the saved `displayName` instead of kicking the user back to `"Enter Friends Booth"`.
   - Auto-insert `"-"` after the first 3 alphanumeric characters in the Join Code box (`SPD7K4Q` → `SPD-7K4Q`).
