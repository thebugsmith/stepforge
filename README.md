# StepForge

<img src="docs/logo.svg" width="96" height="96" alt="StepForge icon" align="right">

StepForge is a small Android app that writes synthetic walking data (steps and distance) into **Health Connect**, for testing fitness dashboards and syncing pipelines without walking around. No account, no network permission, no ads.

<img src="docs/screenshot.png" width="320" alt="StepForge screenshot">

## Download

Signed APKs are on the [Releases](https://github.com/thebugsmith/stepforge/releases) page.

## Usage

1. Open the app and tap **Grant access**.
2. Set a distance and speed.
3. Tap **Start feeding** to write data in real time, or **Burst write** to fill the span backdated.
4. Use **Read 24 h totals** and **Clear records** below the card to check or remove the app's data.

For apps that read Google Fit instead of Health Connect, turn on **Sync Fit with Health Connect** in the Google Fit app (Profile → Settings → Health Connect), and open Google Fit once after feeding.

## How it works

At the speed you pick, StepForge writes paired step and distance records for 30-second buckets into Health Connect. **Start feeding** writes each bucket as its 30 seconds pass, so timestamps stay current; **Burst write** stamps the whole span backdated in one shot. The app can only read or delete records it wrote.

## Requirements

- Android 9+ (Health Connect is built in on Android 14+; older versions need the Health Connect app)
- Health Connect permissions, granted in-app
- Build: JDK 17+, Android SDK platform 36, Gradle 9.3.1 with Android Gradle Plugin 9.1.0

## Build

```bash
# local.properties: sdk.dir=/path/to/Android/sdk
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and run it.
