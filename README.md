# Focus

A strict, timer-based focus lockdown for Android. Two modes:

1. **Full phone lockdown** — the whole phone goes dead for the chosen timer:
   touch, keys, apps, notifications, everything. Only numbers from your
   emergency whitelist (minimum 1) can call in, and there is no stop button.
   When the timer reaches zero the phone releases itself.
2. **App block** — selected apps (Instagram, YouTube, Facebook, …) and
   FocusLock itself are hidden for the timer. Opening one of them bounces
   straight back to the home screen; their notifications are silenced. On
   expiry everything comes back.

All data stays on the device. No internet permission, no analytics, no
accounts.

## Features

- Two big 3D buttons on the front page: **Phone Lock** (full lockdown) and
  **App Lock** (hide selected apps + FocusLock itself), with preset/custom
  timers (hours/minutes/seconds — any duration up to 7 days).
- New **Deep Orbit** design system (v1.30): obsidian navy surfaces,
  electric cyan/violet accents, glass gradient cards, premium buttons with
  press animations, gloss and glow; the session countdown lives in the
  ongoing notification, never as a floating overlay.
- **Polling watchdog + cover screen**: a blocked app that reaches the
  foreground (icon tap, recents, split-screen, deep link) is covered and
  bounced home within ~200 ms.
- **Own-icon hiding**: FocusLock's own drawer entry really disappears during a
  session and for the 5-minute window after a full lockdown — the launcher
  alias is declared `android:enabled="false"` in the manifest, which disables
  Android 10+'s synthetic "hidden app → App info" entry; visible = explicit
  runtime `ENABLED`, hidden = default/`DISABLED`. Verified against the
  resolved launcher list on every write.
- Reboot-safe, clock-tamper-resistant timers (exact alarm + monotonic clock).
- On-device error log + diagnostics (Settings → Permissions) — no logcat needed.

## UI redesign (v1.30)

The whole UI was rebuilt around one centralized design system:

- `ui/theme/FocusTheme.kt` — "Deep Orbit" palette (obsidian navy surfaces,
  cyan/indigo/violet/magenta accents, crisp ice-white type) and
  `FocusLockTheme` (dark ColorScheme, custom typography/shapes).
- `ui/FocusComponents.kt` — shared premium primitives:
  - `NebulaBackground` (aurora glows + engineering grid + starfield),
  - `FocusCard` (gradient border, glass gradient, accent glow),
  - `PremiumButton` / `PremiumPillButton` / `PremiumIconButton`
    (gradient fills, glossy top, luminous rim, glow, press-scale),
  - `FocusDialog` (custom dialog with icon header and action row replaces
    every stock `AlertDialog`),
  - `FocusTextField` (styled outlined fields),
  - `TimerHud` (tick-ring HUD with progress arc + auto-scaled digits),
    `ActiveCountdownHud` (live countdown for a running session),
  - glyphs (`LockGlyph`, `AppsBlockGlyph`, `GearGlyph`, `BackGlyph`,
    `ChevronGlyph`, `CheckGlyph`, `ClockGlyph`, `StatusBadge`).
- Front page: new circular HUD timer (ticks + progress arc), wrapping
  preset chips (15m/30m/1h/2h/4h/Custom) in a `FlowRow` so every chip stays
  visible, and two premium orb buttons (Phone Lock / App Lock) with
  press-squash, pulse glow and active "LOCKED" state.
- Custom timer dialog: live total preview + quick chips + premium fields.
- All settings pages (Permissions, Numbers, Apps, Options, History, About,
  Language) use `FocusCard`, status badges instead of ✅/❌, premium pill
  actions and the shared dialog.
- App icon redone: adaptive `ic_launcher_bg` (deep navy + aurora + grid),
  `ic_launcher_fg` (hex core + neon padlock + orbital arcs), matching
  `ic_launcher_mono`, new `ic_focus` for the QS tile, and a new
  `ic_brand_mark` used in-app.

## Build

```bash
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # minified, resource-shrunk (~2.4 MB), installable
```

minSdk 31 (Android 12), targetSdk 36, Kotlin + Jetpack Compose (Material 3).

## Permission flow (first launch)

Open the app → **Permissions** card → grant in this order:

| Permission | Why it is needed |
|---|---|
| Emergency contacts (READ_CONTACTS) | pick the 5–10 whitelist numbers |
| Shield (Accessibility service) | eats every touch in full lockdown, bounces blocked apps home, swallows Back/Home/Recents keys |
| Call detection (READ_PHONE_STATE) | lets the touch overlay step aside so an allowed emergency call can be answered |
| Call screening role | the system binds `CallScreeningServiceImpl` to reject non-whitelist calls |
| Notification access | cancels notifications from blocked apps while a session runs |
| Notifications permission | shows the session countdown |
| Battery optimization exemption | keeps the timer alive in Doze |
| Device admin | locks the screen the moment a full lockdown starts |

The **Start** button stays disabled until the whitelist has at least 1 number
and the Shield is running.

## Tier 1 vs Tier 2 (honest limitations)

**Tier 1 — normal install (what you get by default).**
Without Device Owner privileges Android does not let a third-party app
physically remove another app's launcher icon or block its own uninstall.
FocusLock therefore hides apps the real ways it can:

- blocked apps are closed the instant they appear in the foreground
  (accessibility service), from any launch route — icon, search, recent, link;
- FocusLock itself does the same to itself during an app block;
- FocusLock's own launcher icon is genuinely removed during a session
  (its `<activity-alias>` drawer entry is runtime-disabled, and the alias is
  manifest-default-disabled so Android 10+ does **not** inject its synthetic
  "hidden app" icon; the activity itself stays enabled so the notification,
  the accessibility jump and the in-app uninstall gate keep working; the
  launcher's icon cache is nudged so the drawer drops it immediately).
  Re-enabled explicitly when the timer ends;
- notifications from blocked apps are cancelled on arrival;
- Back / Home / Recents keys are swallowed during a full lockdown.

A determined user with physical access could uninstall the app (Settings →
Apps), which also removes the lockdown. That is a platform limit, not a
design choice.

**Tier 2 — Device Owner (true kiosk).** One ADB command (device must have no
other accounts, or be set up via a fresh provisioning flow):

```bash
adb shell dpm set-device-owner com.focuslock.app/.admin.FocusLockAdmin
```

With Device Owner held, FocusLock additionally uses
`DevicePolicyManager.setApplicationHidden()` (icons physically gone),
`setUninstallBlocked()` (cannot be uninstalled mid-session) and stronger
keyguard control. The Settings card shows whether you are in this tier.

## Call filtering details

- Incoming: blocked unless the number matches the whitelist (last-10-digit
  comparison, so +91/0 variants match). Short emergency codes (112, 100, 108 …)
  always pass. Outside a session every call passes untouched.
- Outgoing: enforced by the screening response when the "block outgoing"
  toggle is on. Stock Android ignores screening responses for *outgoing*
  calls, so on most phones the real guarantee during a full lockdown is that
  you cannot reach the dialer at all (touch + key filter).
- The app deliberately does **not** take the default-dialer role — that would
  replace your phone app's in-call UI, which FocusLock does not ship.

## Session safety

- The end time is an absolute timestamp plus an exact alarm
  (`setExactAndAllowWhileIdle`), with an inexact-alarm fallback; the
  foreground service ticker double-checks the clock every second.
- Reboot mid-session: `BootReceiver` re-arms the alarm for the original end
  time and re-engages the lockdown with only the remaining time left.
- Clock tampering: while the device has not rebooted, remaining time is
  computed from `elapsedRealtime()` (monotonic), so moving the system clock
  forward cannot end a session early; after a reboot the wall-clock end time
  is used.
- Process killed mid-session: state is in SharedPreferences and every
  component re-engages idempotently from it.
- **App Lock khatam** → icon **turant** wapas, tap par app khulti hai (App info
  page nahi). Koi 5-minute window app block par nahi khulti.
- **Full phone lock khatam** → icon **turant hide** ho jata hai aur poore
  **5 minute** chhupa rehta hai (frustration window, taaki gusse me app delete
  na ho), phir khud wapas aa jata hai. Window reboot ke paar bhi chalti hai aur
  teen independent triggers se khatam hoti hai.

### Own-icon hiding across brands (v1.29)

**Why v1.28 failed on modern Android (root cause).** Since Android 10,
`LauncherAppsService.getLauncherActivities()` injects a **synthetic hidden-app
entry** whenever a package has no runtime-enabled `MAIN/LAUNCHER` component but
still declares a manifest-default-enabled one and requests any permission. The
entry is drawn with the app's own icon/label and opens App info when tapped
(`hasDefaultEnableLauncherActivity()` reads `ActivityInfo.enabled`, which comes
from the manifest's `android:enabled`, **not** from
`setComponentEnabledSetting()`). v1.28 declared the alias
`android:enabled="true"`, so runtime-disabling it just swapped the real icon
for the synthetic one: the FocusLock icon stayed visible for the whole session
on ColorOS/MIUI/One UI/Pixel and tapping it opened App info.

**The fix (v1.29).** The alias is now declared `android:enabled="false"` in
the manifest, so `hasDefaultEnableLauncherActivity()` is false and **no
synthetic entry is ever generated**. From then on runtime state genuinely
controls the icon: "visible" is an explicit `COMPONENT_ENABLED_STATE_ENABLED`
(also when the state is still `DEFAULT`, which now means hidden), "hidden" is
`DISABLED`/`DISABLED_USER`.

- the `<activity-alias>` (`com.focuslock.app.ui.LauncherAlias`) carries the
  only `MAIN/LAUNCHER` filter; `MainActivity` is filter-less and always
  re-enabled, so notification taps, the accessibility jump and the in-app
  uninstall gate work while the icon is gone (repairs installs ≤ v1.25 that
  disabled the activity itself);
- hiding disables the alias and verifies the write (`DISABLED`, then
  `DISABLED_USER`, then read-back); the *resolved* launcher list
  (`queryIntentActivities`) is the source of truth, not the state we wrote;
- after a real change the current HOME app's background process is nudged
  (`KILL_BACKGROUND_PROCESSES`, normal permission) so MIUI/HyperOS, One UI,
  ColorOS/realme UI, OxygenOS, Funtouch and Pixel Launcher rebuild the drawer
  at once — the HOME app is enumerated, none is hard-coded;
- pinned home-screen shortcuts are disabled through `ShortcutManager` (the one
  home icon an app is allowed to touch itself) and re-enabled on release;
- the state converges within 5 s while something must stay hidden, and is
  force-written once a minute (accessibility heartbeat + foreground ticker);
- release writes explicit `ENABLED` for the alias (plus repairs MainActivity)
  and re-nudges the launcher even when the state already looks right;
- `MY_PACKAGE_REPLACED` (`PackageReplacedReceiver`) re-asserts the icon and
  re-arms the timers right after an app update, because updates cancel
  alarms/jobs and an old install's `DEFAULT` alias state becomes disabled with
  the new manifest;
- the 5-minute window ends via **three independent triggers** — the exact
  alarm, a persisted `JobScheduler` backstop (survives process death and needs
  no exact-alarm permission) and the accessibility heartbeat (every 5 s) — so
  a dropped MIUI/HyperOS or ColorOS alarm, or a frozen shield service, cannot
  leave the icon hidden forever. Every trigger runs the same idempotent
  handler and re-arms itself if it fires early;
- the window deadline is clamped to 5 minutes on write and on read, so a
  corrupt preference or a wall-clock jump cannot keep the app invisible for
  hours;
- Settings → Permissions → Diagnostics shows the icon state, the remaining
  window, a "hide for 4 s" test button and a **"restore icon now"** escape
  hatch for an OEM that misbehaves.

**Fresh-install note.** Because the manifest declares no default-enabled
launcher entry (that is exactly what defeats the synthetic icon), a brand-new
install has no drawer icon until the app process runs once. Start it once via
Settings → Accessibility (enable FocusLock Shield), the Quick Settings tile,
or a reboot — the process then writes explicit `ENABLED` and the icon appears.
Installs updated from v1.28 get this automatically via
`PackageReplacedReceiver`. From then on show/hide works normally.

### APK size (v1.27)

The debug build is large by design (Compose tooling, no shrinking). The
shipping variant is R8-minified with resource shrinking:

```bash
./gradlew assembleRelease   # APK: app/build/outputs/apk/release/app-release.apk
```

| Variant | Size |
|---|---|
| `debug` | ~30 MB |
| `release` (R8 + shrink) | **~2.4 MB** |


## Brand compatibility

Focus is built only on standard Android APIs (no OEM SDKs), so core
behavior — lockdown screens, accessibility shield, alarms, call
screening, shortcuts/tile — is identical on every brand. The places
where brands differ are handled per-brand with safe fallbacks:

- **Autostart / background managers** (Settings → Permissions → Autostart
  row): Xiaomi/Redmi/POCO, OPPO/Realme/OnePlus, Vivo/iQOO, Huawei, Honor
  and Samsung screens are deep-linked when present; anything missing
  falls back to App info. Samsung sideload installs also need
  "Allow restricted settings" (noted in-app) before Accessibility /
  notification access can be granted.
- **Launcher icon cache** (some launchers keep showing a disabled app's
  icon until restart): the app hides a manifest-default-disabled
  `<activity-alias>` (which also suppresses Android 10+'s synthetic
  "hidden app" entry), verifies the resolved launcher list, and nudges the
  current HOME app's background process so the drawer rebuilds. Settings →
  Permissions → Diagnostics shows the real state plus a 4-second hide test,
  so the behavior can be checked on any brand without starting a lock.
- **Exact alarms / battery killers**: exact-timing row + battery
  exemption guidance; every timer is triple-backed (exact alarm,
  foreground-service ticker, boot re-engagement).
- **Device Owner tier** (true icon hiding + uninstall block) is
  brand-independent where provisioning is allowed.

Physically verified on Xiaomi; other brands use the fallback paths
above, and the in-app Diagnostics + error log exist so any
brand-specific failure is diagnosable from a screenshot.

## Continue on another device

This repo is the shared workspace — any phone/computer with GitHub
access can pick up the work.

**Easiest path — AntiGem app on the second phone (recommended):**
open AntiGem there and clone this repo in its terminal:

```bash
git clone https://github.com/kingkhan115/FocusLock.git
cd FocusLock
```

AntiGem's built-in Linux environment already runs the full build —
no Termux, no musl loader, no dpkg fights. Ask that phone's agent to
set up the build (JDK 17 + Android SDK Platform 37, see
`app/build.gradle.kts`: compileSdk 37, AGP 9.5.1, Gradle wrapper
included) and run `./gradlew assembleDebug`.

**Termux path (fixing a broken OpenCode install):**
if `opencode` fails with `ld-musl-aarch64.so.1: No such file or
directory`, the musl loader never downloaded (usually after an
interrupted `dpkg` left python3 missing too). This repo ships a
one-shot fixer that repairs dpkg, installs python3/curl/tar/git,
fetches the loader from Alpine's official minirootfs, and verifies
the binary:

```bash
curl -fsSL https://raw.githubusercontent.com/kingkhan115/FocusLock/main/scripts/fix-termux-opencode.sh | bash
```

Then re-run your OpenCode installer, after which `opencode` starts
normally (logs at `~/.opencode/serve.log` if not).

**No-install path:** on GitHub open the repo → **Code → Codespaces →
Create codespace** — a full VS Code + JDK environment in the browser,
works from a phone.

After changes: `git add -A && git commit -m "..." && git push` — the
other device syncs with a plain `git pull`.

## Project layout

```
app/src/main/java/com/focuslock/app/
  ui/          MainActivity, HomeScreen (timer + 3D buttons), AppBlockScreen,
               SettingsScreen, TimerPicker, LockActivity (lockdown screen)
  lockdown/    Store (all persisted state), SessionManager (state machine)
  service/     ShieldAccessibilityService, LockdownService (foreground ticker),
               CallScreeningServiceImpl, NotificationListenerImpl
  receiver/    ReleaseReceiver (exact alarm), BootReceiver,
               PackageReplacedReceiver (self-heal after app update)
  admin/       FocusLockAdmin (device admin)
```
