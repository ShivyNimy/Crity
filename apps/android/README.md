# Crity Guard for Android

This native Android companion **does not scan other installed apps itself**. Android's app sandbox prevents an ordinary third-party app from inspecting every other app. Instead, it guides the user to run the system-provided **Google Play Protect** scan in the Play Store.

The app requests no file, accessibility, device-admin, or broad installed-app permissions. It does not upload data. On devices without Google Play, use the device maker's official security app.

## Build a debug APK

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9.

```sh
cd apps/android
gradle --no-daemon assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A GitHub Actions workflow also builds and uploads a **debug/test APK** as an artifact on pushes to the Crity Guard branch. It is not a Play Store release; production distribution requires a stable signing key and review.

## Use

Open the app, tap **Open Google Play Store**, then tap your profile picture → **Play Protect** → **Scan**. Crity Guard only launches the Play Store and displays these steps; Play Protect performs the device scan.
