# Crity Guard for Android

Crity Guard is an independent, offline, on-demand file scanner. Choose a folder with Android's system document picker or select one or more files, then start a scan. The app reads only the user-granted items; it does not call Play Protect or another scanner and does not upload file contents, hashes, or reports. If you select a cloud-backed document provider, that provider may fetch the selected data using its own service.

Android's app sandbox prevents ordinary apps from reading other apps' private data. Crity therefore cannot scan all installed apps, app-private directories, or the whole device. Its scan scope is limited to files and folders you explicitly select.

## Detection and safety

- Exact EICAR standard anti-malware test signature in ASCII, UTF-16LE, or UTF-16BE. This is a harmless test string, not a virus.
- Limited combinations of script indicators in common script files. These are heuristic review signals and can be false positives.
- ZIP-based containers (ZIP, JAR, APK, Office Open XML, OpenDocument) are read entry-by-entry without extraction. Nested archives are not inspected. Limits on file size, archive entries, and folder depth may result in a skipped item.
- No automatic deletion or quarantine. Crity reports findings and leaves files unchanged.

The app has no network permission and declares no broad storage or installed-app permissions. Android's picker grants access only to the selected items. A result of **Not detected** is not proof that the file or device is safe. This is not a full antivirus product.

## Install the preview APK

Download the [debug/test APK](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Android-debug.apk) from the [preview release](https://github.com/ShivyNimy/Crity/releases/tag/v0.2.2-preview). The APK is debug-signed, not a Play Store release. Android may ask you to allow installation from the browser or file manager. If a previous preview cannot be upgraded because its signing key differs, uninstall it first.

## Build from source

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9. The project has no third-party Android library dependencies.

```sh
cd apps/android
gradle --no-daemon assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions builds the Android APK and a self-contained Windows x64 executable, uploads both as short-lived artifacts, and can publish a prerelease containing both downloads.

## Use and verify

1. Open Crity Guard and choose a folder or selected files.
2. Tap **Start local scan** and review matches, heuristics, errors, and skipped items.
3. Tap **Test the local signature engine** to run the harmless EICAR string in memory. It creates no file and uses no external scanner.
