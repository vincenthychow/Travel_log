# Travel Log (Android)

A photo-forward, offline-first Android travel journal combining practical trip expense tracking, Google Calendar sync, and Camera photo & video route maps.

## Installing the APK
1. Copy `dist/TravelLog-v1.1.0.apk` to your Android phone (Android 8.0 / API 26 or newer), or download it from the **Latest** GitHub Release.
2. Tap the APK file on your phone and allow **"Install unknown apps"** when prompted.

## Key Features
- **Trips & Destinations**: Enter trip name, select 1 to 10 countries from a searchable 246-country catalog, set dates, and automatically push an all-day event to your phone's **Google Calendar**.
- **Timezone-Immune Expense Logging**: Instant expense entry during active trips, auto-matched local currency (or a dropdown of the trip's countries' currencies), optional category chips, and frozen destination wall-clock date/time that never shifts across time zones.
- **Updatable Currency & Exchange Rates**: Refresh authoritative country-to-currency mappings and USD cross-rates directly inside **Settings & Sync** without updating the app.
- **Day View (Expenses + Photos & Videos + Maps)**:
  - **Photos & Videos**: Automatically displays `DCIM/Camera` photos and videos from that day (with an `All Albums` toggle), full-screen zoom & video playback, and **Open in Gallery**.
  - **Interactive Route Maps**: Plots geotagged photos/videos chronologically on both the **Day Map** and **Trip Map**, with one-tap deep links to **Open in Google Maps**.

## Rebuilding the APK Locally (Windows)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:LOCALAPPDATA\Android\gradle-8.10.2\bin\gradle.bat" testDebugUnitTest assembleRelease --no-daemon
```
