# Weather

A minimal, true-OLED, ad-free Android weather client written in **Kotlin + Jetpack Compose** and powered by [Open-Meteo](https://open-meteo.com/).

Zero API keys, zero trackers, zero location permissions — just fast local-first weather in a ~1.5 MB minified APK.

---

## Features

* **True OLED dark UI (`#000000`)** — edge-to-edge dark chrome, subtle hairline cards, tabular numerals, and custom vector weather icons drawn natively with Compose `Canvas`.
* **Privacy-first (no GPS required)** — uses only `INTERNET` and `ACCESS_NETWORK_STATE`. Manage up to 12 saved cities via Open-Meteo Geocoding with horizontal swipe navigation.
* **Instant cold start & offline resilience** — versioned atomic per-city JSON disk cache with stale-while-revalidate (15 min TTL) and explicit `LIVE` / `CACHED` / `OFFLINE` status indicators.
* **Complete current & forecast views:**
  * Hero summary (current temp, condition, daily min–max, feels-like) with a collapsible sticky top bar.
  * 2×3 Current Conditions grid: **AQI** (US / EU standards), **UV Index**, **Precipitation**, **Humidity**, **Wind**, and sea-level **Pressure**.
  * Deterministic on-device **Weather Today** summary (unit-reactive, zero external text APIs).
  * **24-hour forecast** strip + in-app **Extended Details** bottom sheet (sunrise/sunset, dew point, cloud cover, visibility, hourly rain mm & wind gusts).
  * **6-day forecast** with tap-to-expand daily rain, gusts, and peak UV.
* **Instant unit switching** — toggle `°C / °F`, `km/h / mph` (also converts visibility `km / mi`), and `US / EU` AQI locally with zero network refetches.
* **Timezone & DST safe** — handles half-hour timezones, DST fall-back transitions, and polar sunrise/sunset edge cases cleanly.

---

## Tech Stack

* **Language / UI:** Kotlin `2.1.20`, Jetpack Compose (`compose-bom:2025.05.00`, Material 3)
* **Networking:** OkHttp `4.12.0` + `kotlinx.serialization` `1.8.1`
* **Persistence:** Jetpack DataStore Preferences + atomic per-city JSON disk cache
* **Data:** Open-Meteo Forecast, Air Quality, and Geocoding APIs (free, no API key required)
* **Targets:** Android 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`)

---

## Download

Grab the latest prebuilt minified APK (~1.5 MB) from the [Releases](https://github.com/meow-dot-py/weather-app/releases/latest) page.

---

## Building & Running

### Prerequisites
* JDK 17
* Android SDK (API 36 platform + build tools) configured via `ANDROID_HOME` or `local.properties`

### Build & Test
```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug

# Build minified R8 release APK (~1.5 MB, debug-signed for local sideloading)
./gradlew :app:assembleRelease
```

### Install via ADB
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Data Attribution
Weather, air quality, and geocoding data provided by [Open-Meteo.com](https://open-meteo.com/) under CC BY 4.0.

## License
MIT — Copyright (c) 2026 Johann 'M' Nestorida. See [LICENSE](LICENSE).
