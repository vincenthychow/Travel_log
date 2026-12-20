# Travel Log (Android)

A photo-forward, offline-first Android travel journal combining practical trip expense tracking, Google Calendar sync, and Camera photo & video route maps.

## Installing the APK
1. Copy `dist/TravelLog-v1.2.0.apk` to your Android phone (Android 8.0 / API 26 or newer), or download it from the **Latest** GitHub Release.
2. Tap the APK file on your phone and allow **"Install unknown apps"** when prompted.

## Key Features
- **Trips & Destinations**: Enter trip name, select 1 to 10 countries from a searchable 246-country catalog, set dates, and automatically push an all-day event to your phone's **Google Calendar**.
- **Year-Grouped Home Screen**: Collapsible year sections group trips by every year they span (cross-year trips appear under both years), showing only years that have trips, with a toggle back to **Upcoming / Past**.
- **Timezone-Immune Expense Logging**: Instant expense entry during active trips, auto-matched local currency (or a dropdown of the trip's countries' currencies), optional category chips, and frozen destination wall-clock date/time that never shifts across time zones.
- **Updatable Currency & Exchange Rates**: Refresh authoritative country-to-currency mappings and USD cross-rates directly inside **Settings & Sync** without updating the app.
- **Encrypted Backup & Restore**: Export and import an AES-256-GCM encrypted `.tlog` backup (trips, expenses, settings, imported media, and optional linked Camera photos) in **Settings & Sync** with **Merge** or **Replace** restore modes. Works directly with Google Drive, OneDrive, or local storage via Android's file picker.
- **Day View (Expenses + Photos & Videos + Maps)**:
  - **Photos & Videos**: Automatically displays `DCIM/Camera` photos and videos from that day (with an `All Albums` toggle), supports manual photo/video import via Android's file picker with EXIF timestamp & GPS auto-sorting into trip days, full-screen zoom & video playback, and **Open in Gallery**.
  - **Interactive Route Maps**: Plots geotagged photos/videos chronologically on both the **Day Map** and **Trip Map**, with one-tap deep links to **Open in Google Maps**.

## Rebuilding the APK Locally (Windows)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:LOCALAPPDATA\Android\gradle-8.10.2\bin\gradle.bat" testDebugUnitTest assembleRelease --no-daemon
```
