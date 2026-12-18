# Travel Log (Android)

An editorial, offline-first Android travel journal combining practical trip expense tracking, Google Calendar sync, Camera photo & video route maps, and rename-proof OneDrive / local folder diaries.

## Installing the APK
1. Copy `dist/TravelLog-v1.0.apk` to your Android phone (Android 8.0 / API 26 or newer).
2. Tap the APK file on your phone and allow **"Install unknown apps"** when prompted.

## Key Features
- **Trips & Destinations**: Enter trip name, select 1 to 10 countries from a searchable 246-country catalog, set dates, and automatically push an all-day event to your phone's **Google Calendar**.
- **Timezone-Immune Expense Logging**: Instant expense entry during active trips, auto-matched local currency (or a dropdown of the trip's countries' currencies), optional category chips, and frozen destination wall-clock date/time that never shifts across time zones.
- **Updatable Currency & Exchange Rates**: Refresh authoritative country-to-currency mappings and USD cross-rates directly inside **Settings & Sync** without updating the app.
- **Day Journal (Expenses + Photos & Videos + Maps + Diary)**:
  - **Photos & Videos**: Automatically displays `DCIM/Camera` photos and videos from that day (with an `All Albums` toggle), full-screen zoom & video playback, and **Open in Gallery**.
  - **Interactive Route Maps**: Plots geotagged photos/videos chronologically on both the **Day Map** and **Trip Map**, with one-tap deep links to **Open in Google Maps**.
  - **Rename-Proof Diaries**: Works with either a chosen **Local Phone Folder** (out of the box) or **Microsoft OneDrive Folder**, auto-matching dated files (`YYYY-MM-DD`, `YYYYMMDD`, `YYYY_MM_DD`), supporting in-app `.md`/`.txt` editing and external `.docx` launch, and preserving day links even after renaming files (plus **Relink** and **Unlink** controls).

## Connecting OneDrive (Optional, ~3 Minutes)
Local Phone Folder works immediately with zero setup. To browse and edit diaries directly in **Microsoft OneDrive**:
1. Go to [portal.azure.com](https://portal.azure.com) → **Microsoft Entra ID** → **App registrations** → **New registration**.
2. Choose **Personal Microsoft accounts only** (or Any Microsoft account).
3. Under **Redirect URI**, select **Public client/native (mobile & desktop)** and enter:
   `travellog://auth/onedrive`
4. Copy the **Application (client) ID**, open **Settings & Sync** inside Travel Log, paste the Client ID, and tap **Sign In to OneDrive**.

## Rebuilding the APK Locally (Windows)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:LOCALAPPDATA\Android\gradle-8.10.2\bin\gradle.bat" testDebugUnitTest assembleRelease --no-daemon
```
