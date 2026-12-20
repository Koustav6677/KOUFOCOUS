# Stillwater

**Back to what you meant to do.**

Stillwater is a 100% local, personal-use Android digital-wellbeing app built with Kotlin, Jetpack Compose, and Material 3 in the calm **Sentinel** dark-green design system. It blocks short-video feeds (YouTube Shorts, Instagram Reels & Explore, Facebook Reels & Video tab, Facebook Lite Reels, TikTok whole feed) using an on-device `AccessibilityService`, alongside 15 free, unlimited focus and protection tools.

## Hard Principles
- **100% Local**: Zero Firebase, zero accounts/login, zero phone verification, zero backend, zero telemetry/analytics, zero ads, zero paywalls or Pro/Plus locks.
- **Optional Wren Coach**: Makes zero network requests unless you paste your own Gemini API key in **You → Settings**. Without a key, Wren Coach shows `"Add a key to enable the coach"`.
- **Honest Limits**: Protection is strong for everyday impulses, but Android by design cannot stop Safe Mode, ADB (`adb uninstall`), factory reset, or aggressive OEM task killers from interrupting background services.

---

## Features (15 Protection Tools + Study, Insights, You)
1. **Feed Guard**: Blocks YouTube Shorts, Instagram Reels & Explore, Facebook Reels & Video tab, Facebook Lite Reels, and TikTok whole feed using a two-check confirmation matcher while keeping normal videos, search, and messages accessible. Includes a **Daily Break Allowance** (default 30 min/day, configurable 0–180m, Wall-clock or Only-while-watching, optional Borrow from tomorrow, optional 10s breath + reason check-in) and an **Escalating Turn-Off** countdown (5 → 10 → 15 → 20 → 25 → 30 min, decaying after 7 clean days) that resets if you leave the app.
2. **5 Second Pause**: Breathing delay before opening chosen apps with a customizable reminder sentence, repeat-open escalation (+2s per reopen, up to 30s), and a 60-second `"Take a 1-Minute Breath"` dialog before turning off.
3. **Scroll Limit**: Tracks active scrolling only per app (idle resets after 60s) and enforces a non-skippable 30s rest break when your scroll limit (3m / 5m / 10m) is reached.
4. **App Block**: Instant timed blocks on distracting apps.
5. **App Limits**: Per-app daily usage caps with 80% warnings and 6-step setup wizard.
6. **Schedule Blocker**: Visual 24-hour timeline with `Once` and `Repeat` schedules + ready-made presets (Sleep, Morning, Work, Study).
7. **Lock My Phone**: Slide-to-lock full phone lock (15m to 12h) keeping dialer/emergency accessible.
8. **Monk Mode**: Minimal distraction-free allow-list mode with timed presets.
9. **Lockdown**: Uncancellable guard lock — exit only via a trusted **Keyholder** 6-digit offline HMAC code (valid 10 min) or a 10-minute wait + 120-character phrase.
10. **Make a Commit**: Lock chosen protections on for 1–90 days.
11. **Notification Blocker**: Mutes notifications from selected apps via `NotificationListenerService`.
12. **Study Mode & To-do**: Timed subject sessions with live ring, daily focus goal ruler, and task list.
13. **Clean Net + Urge SOS**: 4-layer adult/distraction content guard (Private DNS guide, custom domains, browser keyword matcher, Tamper Guard) plus a 2-minute Urge SOS breathing flow & instant phone lock.
14. **Website Blocker**: Standalone domain/URL blocker across Chrome, Brave, Firefox, Edge, Samsung Internet, Opera, DuckDuckGo, and Kiwi.
15. **Tamper Guard**: Protects Settings / Accessibility / App Info during active Commits & Lockdowns and pairs with Device Admin for an uninstall speed-bump.

---

## Build & Install (Sideloaded APK)

### Build locally
```bash
./gradlew assembleRelease
```
The release build uses the configured signing config (including debug-signing fallback) so the generated APK installs directly without manual keystore setup.
- Release APK: `app/build/outputs/apk/release/app-release.apk`
- Debug APK: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`

### Build via GitHub Actions
Push to `main` (or trigger **Workflow Dispatch** on `.github/workflows/build-apk.yml`) to download the signed sideloadable APK artifact.

### Sideloading on Android 13 / 14 / 15+ (Restricted Settings)
Because Stillwater is sideloaded directly as an APK rather than from a store, Android 13+ initially greys out Accessibility and Notification Access under **Restricted settings**:
1. Install `app-release.apk` and open Stillwater.
2. Open Android **Settings → Apps → See all apps → Stillwater**.
3. Tap the **⋮ (three dots)** menu in the top-right corner → **Allow restricted settings** (confirm with PIN/biometric).
4. Return to Stillwater → **Permissions** (or **You → Quick Fix**) and enable:
   - **Accessibility service** (`Stillwater Feed Guard`) — required for Feed Guard, 5 Second Pause, Scroll Limit, Website Blocker, Clean Net, and Tamper Guard.
   - **Usage access** — required for App Limits, phone-free stats, and Insights.
   - **Display over other apps** — displays the floating break countdown pill and fast block overlay.
   - **Notification access** — powers Notification Blocker.
   - **Device admin** — adds a calm warning before uninstall during active Commits/Lockdowns.
   - **Ignore battery optimisation** — prevents OEM task killers from pausing timers.
   - **Post notifications** — cap warnings and break expiry reminders.

---

## Verifying & Updating `detection_rules.json`

Apps like YouTube, Instagram, Facebook, and TikTok occasionally rename view resource IDs. Stillwater loads its detection rules from `app/src/main/assets/detection_rules.json` and lets you edit or reset them live inside **Protection → Feed Guard → Advanced** without rebuilding the APK.

### How to inspect live view IDs on your device
1. Connect your phone via USB with USB debugging enabled.
2. Open the short-video feed you want to verify (e.g., YouTube Shorts or Instagram Reels).
3. Dump the active accessibility hierarchy:
   ```bash
   adb shell uiautomator dump /sdcard/window_dump.xml
   adb pull /sdcard/window_dump.xml .
   ```
4. Search the XML for `resource-id` or `content-desc` values that uniquely identify the short-video player (e.g., `reel_recycler`, `clips_viewer`, `shorts`):
   ```bash
   grep -oE 'resource-id="[^"]+"|content-desc="[^"]+"' window_dump.xml | sort -u
   ```
5. Open Stillwater → **Protection → Feed Guard → Advanced**, add the new `view_id` or `selected_tab_desc` entry to the JSON, and tap **Save JSON**.
6. Check the **Last 20 detection events** log right below the JSON editor to confirm the matcher fired with two consecutive checks.

### Running Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```
