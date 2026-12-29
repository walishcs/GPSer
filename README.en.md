<div align="center">
  <img src="docs/icon.svg" width="96" height="96" alt="GPSer Icon" />
  <h1>GPSer</h1>
  <p><strong>No-Root Android Realistic Continuous Mock Location Simulator</strong></p>
  <p>Google Maps-Style Full-Screen Map · Apple Grayscale Minimalism · Material 3 Expressive · Floating Joystick</p>

  <p>
    <a href="https://github.com/walishcs/GPSer/releases/latest">
      <img src="https://img.shields.io/badge/Release-26.12.7-1C1C1E?style=for-the-badge" alt="Release 26.12.7" />
    </a>
    <img src="https://img.shields.io/badge/Android-10%2B%20(API%2029)-3A3A3C?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
    <img src="https://img.shields.io/badge/Material%203-1.5.0%20Expressive-6E6E73?style=for-the-badge" alt="Material 3 1.5.0 Expressive" />
    <img src="https://img.shields.io/badge/Kotlin-2.2-1C1C1E?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  </p>

  <p>
    <a href="README.md">繁體中文</a> · <strong>English</strong>
  </p>

  <p>
    <a href="https://github.com/walishcs/GPSer/releases/latest">Download Latest APK</a> ·
    <a href="#screenshots">Screenshots</a> ·
    <a href="#quick-start">Quick Start</a> ·
    <a href="#background-battery-optimization">Battery Optimization</a> ·
    <a href="#build--development">Build</a>
  </p>
</div>

---

## Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/02-home-map.png" width="220" alt="Full-Screen Map Home" />
        <br />
        <sub><strong>Full-Screen Interactive Map</strong><br />Floating search bar, quick chips, and single anchor bar</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/03-route-slider.png" width="220" alt="Point-to-Point Route & 5-Tier Speed Slider" />
        <br />
        <sub><strong>Point-to-Point &amp; 5-Tier Speed Slider</strong><br />Walk, Bike, Scooter, Car, and 150 km/h Turbo</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/05-navigating.png" width="220" alt="Active Navigation" />
        <br />
        <sub><strong>Continuous Realistic Movement</strong><br />Expressive wavy progress bar, live speed, and Stop Here</sub>
      </td>
    </tr>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/04-jump-confirm.png" width="220" alt="Direct Jump Confirmation" />
        <br />
        <sub><strong>Two-Step Jump Confirmation</strong><br />Shows straight-line distance to prevent accidental teleports</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/06-floating-joystick.png" width="220" alt="Cross-App Floating Joystick" />
        <br />
        <sub><strong>Cross-App Floating Joystick</strong><br />360° analog control, 5-tier speed toggle, and haptic detents</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/01-setup.png" width="220" alt="System Permissions Setup" />
        <br />
        <sub><strong>One-Stop Permission Setup</strong><br />Mock app, precise location, overlay, and battery checks</sub>
      </td>
    </tr>
  </table>
</div>

---

## Key Features

- **Natural Continuous Movement**: When point-to-point navigation, custom routes, random walk, or joystick movement ends, GPSer anchors the fixed location right where you stopped. Your next trip starts seamlessly from there without snapping back to the old origin.
- **5-Tier Speed Slider & Material Android Haptics**: Switch between 5 speed tiers—even mid-navigation by pulling up the active route card—with discrete tactile detents (`SEGMENT_TICK`), toggle feedback (`TOGGLE_ON` / `TOGGLE_OFF`), crisp button taps (`CONTEXT_CLICK`), and confirmation haptics (`CONFIRM`), while strictly honoring system haptic settings:

| Tier | Average Speed | Simulated Range | Best For |
| --- | :---: | :---: | --- |
| **Walk** | ~`6 km/h` | `4.7 – 7.2 km/h` | Casual walking, short distances |
| **Bike** | ~`20 km/h` | `16 – 24 km/h` | Cycling commutes, nearby areas |
| **Scooter** | ~`50 km/h` | `41 – 59 km/h` | City riding, mid-range travel |
| **Car** | ~`80 km/h` | `65 – 95 km/h` | Expressways, cross-district trips |
| **Turbo** | ~`150 km/h` | `130 – 169 km/h` | Fast long-distance intercity travel |

> [!NOTE]
> Rumor has it that refusing to settle at the far edge of the speed slider awakens something well beyond conventional limits…

- **Full-Screen Zoomable OpenStreetMap**: Edge-to-edge map supporting pinch-to-zoom, panning, tap-to-pin, and right-side `+` / `−` zoom controls. Search supports place names (Nominatim / Photon), direct `lat, lng` coordinates, `geo:` share links, search history, and saved favorites.
- **Cross-App Floating Joystick**: Overlay a 360° analog joystick on top of any app with 5-tier speed cycling, free repositioning, mini-puck collapse mode, tactile rim/release feedback, and automatic anchoring upon release.
- **System Step Sync (Health Connect)**: Optionally converts simulated movement at speeds `≤ 10 km/h` (walking routes, random walk, and slow joystick movement) into realistic steps, periodically batch-writes them to Android Health Connect in the background, and displays today's system step total alongside session writes.
- **Safety Guardrails**: Set an initial starting point directly before simulation starts; once active, direct teleports always require a two-step confirmation showing straight-line distance. "Stop Here" (anchor) and "Stop Simulation" (restore real GPS) are clearly separated.
- **Location Diagnostics**: Inspect `GPS_PROVIDER`, `NETWORK_PROVIDER`, and Google Play services `FusedLocationProviderClient` status, fixed-point stability score, and copyable diagnostic reports.
- **Multilingual (i18n)**: Supports English, Taiwanese, Traditional Chinese, Simplified Chinese, Japanese, Korean, Filipino, Indonesian, and Malay, with system-follow and instant in-app switching.

---

## Quick Start

### Step 1: Install & Grant Required Permissions
1. Download and install the latest `GPSer-xx.xx.x.apk` from [Releases](https://github.com/walishcs/GPSer/releases/latest) (Android 10+ required).
2. Open **Developer Options → Select mock location app → GPSer**.
3. Turn on system Location services and grant GPSer **Precise location** permission.

> [!TIP]
> **Can’t enable “Display over other apps” for the Floating Joystick on Android 13+?**
> Android restricts sensitive permissions for sideloaded APKs via Restricted Settings:
> 1. Tap **Overlay Permission** once in GPSer to trigger the system prompt.
> 2. Go to **Settings → Apps → GPSer**, tap the top-right **`⋮` → Allow restricted settings**, and authenticate.
> 3. Return to GPSer and enable the Floating Joystick normally.

### Step 2: Pick a Point & Move
1. On first launch, tap the map or search for a starting spot and press **Fix Here**.
2. Tap anywhere on the map, search, or select from Favorites / Recent searches to preview a route from your current anchor.
3. Slide to choose **Walk / Bike / Scooter / Car / Turbo** and press **Start Navigation**. Pause anytime or tap **Stop Here** to anchor at your current coordinates.
4. To restore real system GPS completely, tap **Stop Simulation** on the anchor bar or in the top-right menu.

---

## Background Battery Optimization

GPSer uses multi-layered power tuning to stay stable in the background while minimizing wakeups:

| Mechanism | Design | Impact |
| --- | --- | --- |
| **Adaptive Injection Cadence** | `150ms` × 12 burst on start/jump; `900ms` while moving; **drops to `2500ms` while stationary** | Cuts background location IPC by over 75% when anchored |
| **Overwrite Self-Recovery** | Samples system `LastKnownLocation` every 3rd steady tick; triggers short burst only if real GPS overwrites | Balances low battery draw with overwrite resilience |
| **Bounded WakeLock** | Acquires bounded `PARTIAL_WAKE_LOCK` only during active movement; releases immediately when stationary | Allows device deep sleep while anchored |
| **Throttled Notifications** | Updates foreground notification only on state changes or every 15 seconds | Reduces SystemUI redraws and CPU wakeups |

---

## Architecture

```text
Jetpack Compose + Material 3 1.5.0 (Expressive) + Full-Screen osmdroid
  └── GpserViewModel (Unified State · Room · DataStore · OSRM · Nominatim/Photon)
        ├── MockLocationService (Foreground Service · Adaptive Power Cadence)
        │     ├── LocationSimulationEngine  -> Unified LocationSample (Drift / Speed / Bearing / Accuracy)
        │     └── CompositeLocationInjector
        │           ├── AndroidLocationInjector (GPS_PROVIDER + NETWORK_PROVIDER)
        │           └── FusedLocationInjector   (FusedLocationProviderClient)
        └── FloatingJoystickService (SYSTEM_ALERT_WINDOW Overlay -> JoystickInputBridge)
```

---

## Build & Development

- **Application ID**: `com.gpser`
- **Versioning**: `YY.MM.N` (2-digit year `.` month `.` Nth release of the month, e.g. `26.12.7`)
- **Toolchain**: Gradle `9.3.1` · AGP `9.1.1` · Kotlin `2.2.21` · Compose BOM `2026.12.00` · Material 3 `1.5.0`
- **Android SDK**: `minSdk 29` · `targetSdk 35` · `compileSdk 37`

```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug
```

---

## Disclaimer

GPSer relies exclusively on standard Android mock location APIs (`LocationManager` Test Providers and `FusedLocationProviderClient.setMockLocation`). It requires no root, performs no hooking, and does not attempt to hide system `isMock` flags or bypass third-party anti-cheat checks. Intended strictly for development, testing, and educational use.
