# Travel Log (Android)

A photo-forward, offline-first Android travel journal combining practical trip expense tracking, Google Calendar sync, and Camera photo & video routes.

## Installing the APK
1. Copy `dist/TravelLog-v1.4.0.apk` to your Android phone (Android 8.0 / API 26 or newer), or download it from the **Latest** GitHub Release.
2. Tap the APK file on your phone and allow **"Install unknown apps"** when prompted.

## Key Features
- **Trips & Destinations**: Enter trip name, select 1 to 10 countries/regions from a searchable 246-country/region catalog, set dates, and automatically push an all-day event to your phone's **Google Calendar**.
- **Year-Grouped Home Screen**: Collapsible year sections group trips by every year they span (cross-year trips appear under both years), showing only years that have trips, with a toggle back to **Upcoming / Past**.
- **Timezone-Immune Expense Logging**: Instant expense entry during active trips, auto-matched local currency (or a dropdown of the trip's countries/regions' currencies), optional category chips, and frozen destination wall-clock date/time that never shifts across time zones.
- **Updatable Currency & Exchange Rates**: Refresh authoritative country/region-to-currency mappings and USD cross-rates directly inside **Settings & Sync** without updating the app.
- **Encrypted Backup & Restore**: Export and import an AES-256-GCM encrypted `.tlog` backup (trips, expenses, diaries, linked docs, settings, imported media, and optional linked Camera photos) in **Settings & Sync** with **Merge** or **Replace** restore modes. Works directly with Google Drive, OneDrive, or local storage via Android's file picker.
- **Zero-Setup Diary, `.docx` Export & Cloud Drive Linking**: Write daily diary entries inside **Day View**, export any single day or full trip to a formatted `.docx` Word document (with trip title, dates, locations, diary text, and expense summary table) directly via Android's Storage Access Framework, and link `.docx`/`.pdf`/`.txt`/`.md`/Google Docs files or paste Google Drive/OneDrive share URLs with zero backend or paid cloud APIs.
- **Day View (Expenses + Diary + Photos & Videos + Route)**:
  - **Custom Day Thumbnails**: Tap any day's thumbnail in the trip itinerary to choose another photo from that day (or set it from the full-screen photo viewer).
  - **Photos & Videos**: Automatically displays `DCIM/Camera` photos and videos from that day (with an `All Albums` toggle), supports manual photo/video import via Android's file picker with EXIF timestamp & GPS auto-sorting into trip days, full-screen zoom & video playback, and **Open in Gallery**.
  - **Text-Based Routes**: Displays reverse-geocoded photo routes chronologically as words with arrows (e.g. `Sha Tin → Tuen Mun → Central`) on both **Day View** and **Trip View**.

## Rebuilding the APK Locally (Windows)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:LOCALAPPDATA\Android\gradle-8.10.2\bin\gradle.bat" testDebugUnitTest assembleRelease --no-daemon
```
