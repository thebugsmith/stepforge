# StepForge

<img src="docs/logo.svg" width="96" height="96" alt="StepForge icon" align="right">

StepForge is a small Android debugging tool that writes synthetic walking data into **Health Connect**: paired `StepsRecord` and `DistanceRecord` entries in 30-second buckets, generated from a walking speed you pick. It is useful for testing fitness dashboards, Health Connect integrations and syncing pipelines without having to walk around.

No account, no network permission, no ads. Everything stays on the device.

![StepForge dark mode](docs/screenshot.png)

## Features

- Writes **steps and distance** together with a consistent cadence and pace (see [How it works](#how-it-works))
- **Live drip** mode: a foreground service writes one 30-second bucket every 30 seconds until the target distance is reached, so data arrives in real time
- **Burst** write: backdates a window ending now, in one shot
- Reads back 24-hour totals and clears the app's own records (useful between tests)
- System-aware **dark mode** with a one-tap toggle in the header
- Records are written with `Metadata.autoRecorded(...)` and a phone `Device`, so they are not flagged as manual entries
- Zero third-party runtime dependencies other than AndroidX Health Connect / AppCompat

## How it works

At a chosen speed `v` (4.0 to 10.5 km/h):

- steps per minute: `180 - (16000 - v * 10000 / 6) / 145`
- metres per minute: `v * 10000 / 6 / 100` (i.e. `v * 1000 / 60`)
- each 30-second bucket gets `steps * 0.5` and `metres * 0.5`, with ±3% Gaussian noise (clamped to ±10%)

Every bucket is inserted as:

- `StepsRecord(count, start, end, zoneOffsets, Metadata.autoRecorded(device))`
- `DistanceRecord(Length.meters(m), start, end, zoneOffsets, Metadata.autoRecorded(device))`

`device` is a `Device(Device.TYPE_PHONE, Build.MANUFACTURER, Build.MODEL)`. Health Connect assigns the app itself as the data origin, and the app can only read or delete records it wrote.

The **live drip** runs in a `dataSync` foreground service: it waits for each 30-second window to elapse, inserts that bucket, updates the notification and progress bar, and stops at the configured distance or when stopped.

### Timing notes

- Health Connect rejects records whose start time is in the future, so a feed can only be written up to "now".
- Readers of step history usually keep a last-sync timestamp and only read records newer than it. The live drip writes every bucket at the current time, so it is always inside that window. A backdated burst is only seen for the part of its span that is newer than the reader's last sync.
- The Google Fit app imports Health Connect records; opening it once after feeding and before the reading app syncs makes sure the data is already there.
- Keep tests within realistic limits: about 40 km per rolling 24 hours is the most that gets credited in most trackers.

## Requirements

- Android 14 or newer (Health Connect is built in; on older versions the Health Connect app is required), minSdk 28
- Health Connect read/write permissions for steps and distance, granted in-app
- Build: JDK 17+, Android SDK with platform 36 (compileSdk/targetSdk 36), Gradle 9.3.1 with Android Gradle Plugin 9.1.0

## Build

```bash
# local.properties: sdk.dir=/path/to/Android/sdk
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and run it.

## Download

Signed APKs are published on the [Releases](https://github.com/thebugsmith/stepforge/releases) page.

## Usage

1. Open the app and tap **Grant access** — Health Connect asks for read/write permission on steps and distance.
2. Set a **distance** (1 / 3 / 5 / 10 km presets or type a value), pick a **speed** on the slider and check the computed steps/min, metres/min and duration.
3. Tap **Start feeding** for the live drip. **Burst write** sits right below it and writes the whole span backdated in one shot.
4. The two half-width buttons under the card read 24-hour totals and clear the app's own records.

### Using it with Google Fit

Many fitness apps read Health Connect directly. Some still read **Google Fit** instead. In the Google Fit app (Profile → Settings → Health Connect) turn on **Sync Fit with Health Connect**; Fit then imports Health Connect data (including records from StepForge) and shares it with apps that read Fit.

## Permissions

| Permission | Why |
| --- | --- |
| `android.permission.health.WRITE_STEPS` | Insert step records |
| `android.permission.health.WRITE_DISTANCE` | Insert distance records |
| `android.permission.health.READ_STEPS` | Show 24-hour step totals |
| `android.permission.health.READ_DISTANCE` | Show 24-hour distance totals |
| `android.permission.POST_NOTIFICATIONS` | Live drip status notification |
| `android.permission.FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | Keep the live drip running while the app is in the background |

No `INTERNET` permission is requested.

## Project structure

```
app/src/main/java/dev/thebugsmith/stepforge/
  MainActivity.java               UI: status card, walk controls, test tools, theme toggle
  Feeder.java                     Record generation, Health Connect insert / clear / aggregate
  FeederService.java              Foreground service for live drip
  StepForgeApp.java               Application: applies saved theme mode
  PermissionsRationaleActivity.java  Health Connect privacy rationale screen
  Kt.java                         Small bridge for calling Kotlin suspend APIs from Java
app/src/main/res/                 Colors and themes (light + night), drawable shapes, icons
docs/                             Logo and screenshots
```
