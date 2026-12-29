# HollaHard Spades — iPhone (iOS) Build & Test Guide

This folder contains the iOS app shell, all **39 native AAC `.m4a` audio files** (30 expressive neural voice bites + 9 SFX, `456 KB` total), the **`1024×1024` App Store icon**, **`PrivacyInfo.xcprivacy`**, and **`Info.plist`** (portrait-locked, `spades://join` deep link, dark status bar).

## Testing on Your Wife's iPhone 18 (FREE — No \$99 Apple Fee Needed)

### 1. Prerequisites on Your Mac
- **macOS** with the latest **Xcode** installed (free from Mac App Store)
- **JDK 21** (`brew install openjdk@21`)
- Clone/pull this repo on your Mac:
  ```bash
  git clone https://github.com/Hollahard/spades.git
  cd spades
  ```

### 2. Build the Shared Kotlin/Compose Framework
Run inside Xcode's Build Phase (or manually once):
```bash
./gradlew :composeApp:embedAndSignAppleFrameworkForXcode
```
*(Or open the repo in Fleet / Android Studio with the Kotlin Multiplatform plugin — it wires the Xcode run target automatically.)*

### 3. Open in Xcode & Install on Her iPhone
1. Create or open `iosApp.xcodeproj` in Xcode (bundle ID: `com.hollahard.spades`).
2. Add the files in `iosApp/iosApp/` (`iOSApp.swift`, `ContentView.swift`, `Info.plist`, `PrivacyInfo.xcprivacy`, `Assets.xcassets`, `Audio/` folder with `.m4a` clips).
3. In **Signing & Capabilities**:
   - Check **Automatically manage signing**
   - Pick your **free Personal Team** (any regular Apple ID works!)
4. Plug her **iPhone 18** into the Mac via USB-C cable → tap **Trust This Computer**.
5. Select her iPhone as the run destination in Xcode and press **▶ Run**.
6. On her iPhone: **Settings → General → VPN & Device Management → Developer App → Trust** your Apple ID.

> **Heads up (Free Apple ID limit):** Builds signed with a free Apple ID work for **7 days** before needing a 10-second re-run from Xcode. Once you're ready for the Apple App Store & TestFlight (no 7-day limit), enroll in the **Apple Developer Program (\$99/yr)** and add your `APPLE_TEAM_ID` environment variable on Render so `/.well-known/apple-app-site-association` activates Universal Links automatically.

## Re-Running Checks After Android Updates
All shared game rules, AI, themes, shuffle animation, and voice lines stay in sync across Android and iOS:
- Privacy Policy URL (already live): `https://hollahard-spades-server.onrender.com/privacy`
- Universal Links endpoint (already live): `https://hollahard-spades-server.onrender.com/.well-known/apple-app-site-association`
- App Icon: `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/icon-1024.png`
- Audio clips: `iosApp/iosApp/Audio/*.m4a`
