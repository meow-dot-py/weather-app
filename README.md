<p align="center">
  <img src="assets/icon.svg" width="88" alt="Weather">
</p>

<h1 align="center">Weather</h1>

<p align="center">
  <b>Minimal, true-OLED, ad-free weather for Android.</b><br>
  Powered by Open-Meteo with zero API keys, zero trackers, and zero GPS permissions.
</p>

<p align="center">
  <img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-56B4F5">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-56B4F5">
  <img alt="Kotlin and Compose" src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-Material%203-8B92A5">
  <img alt="Minified APK" src="https://img.shields.io/badge/APK-~1.5%20MB-8B92A5">
</p>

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

## Download

Grab the latest prebuilt minified APK (~1.5 MB) from [Releases](https://github.com/meow-dot-py/weather-app/releases/latest).

## Tech Stack

* **Language / UI:** Kotlin `2.1.20`, Jetpack Compose (`compose-bom:2025.05.00`, Material 3)
* **Networking:** OkHttp `4.12.0` + `kotlinx.serialization` `1.8.1`
* **Persistence:** Jetpack DataStore Preferences + atomic per-city JSON disk cache
* **Data:** [Open-Meteo](https://open-meteo.com/) Forecast, Air Quality, and Geocoding APIs (free, no API key required)
* **Targets:** Android 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`)

## Building & Testing

Requires **JDK 17** and **Android SDK Platform 36** (`ANDROID_HOME` or `local.properties`).

```bash
./gradlew :app:testDebugUnitTest   # JVM unit tests
./gradlew :app:lintDebug           # Android Lint
./gradlew :app:assembleDebug       # Debug APK
./gradlew :app:assembleRelease     # Minified R8 APK (~1.5 MB)
```

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Data Attribution

Weather, air quality, and geocoding data provided by [Open-Meteo.com](https://open-meteo.com/) under CC BY 4.0.

## License

MIT — Copyright (c) 2026 Johann 'M' Nestorida. See [LICENSE](LICENSE).
