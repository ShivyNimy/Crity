# Crity Guard

**A privacy-first security helper for Windows, Android, and the web.** It hands real scan requests to the platform's built-in security product instead of pretending a web page can scan a whole device.

> **Important:** Crity Guard is not a standalone antivirus engine. Windows scans are performed by Microsoft Defender. On Android, Google Play Protect performs the device scan; Android does not let an ordinary app inspect every other installed app. The web app only checks browser-visible signals and cannot prove a device is malware-free.

## Preview downloads

- [Windows Defender launcher (`.ps1`)](https://github.com/ShivyNimy/Crity/releases/download/v0.1.0-preview/CrityGuard.ps1)
- [Android Play Protect companion (`.apk`, debug/test build)](https://github.com/ShivyNimy/Crity/releases/download/v0.1.0-preview/app-debug.apk)

The Android APK is a preview build and is not a Play Store release. It opens Google Play so Play Protect can scan; it does not scan installed apps itself.

## Platform apps

### Windows 10/11 — Microsoft Defender front end

[Download the PowerShell app](https://raw.githubusercontent.com/ShivyNimy/Crity/arena/5e7584db-crity/apps/windows/CrityGuard.ps1) or open [`apps/windows/CrityGuard.ps1`](apps/windows/CrityGuard.ps1). It requests Defender Quick Scan and Full Scan, displays Defender's reported status, and directs users to Windows Security for results. It does not install an antivirus engine or elevate itself.

Requires Windows PowerShell 5.1 and Microsoft Defender. If Windows denies a scan request, open Windows Security or run PowerShell as Administrator. See [Windows setup and limitations](apps/windows/README.md).

### Android — Google Play Protect companion

The native Android app opens Google Play and guides users to **profile picture → Play Protect → Scan**. Play Protect, not Crity Guard, scans the device. The app requests no file, accessibility, device-admin, or broad installed-app permissions.

The Android project is in [`apps/android`](apps/android/). A GitHub Actions workflow builds a **debug/test APK** and publishes it as a short-lived workflow artifact after a successful run: [Android build runs](https://github.com/ShivyNimy/Crity/actions/workflows/android-debug.yml). It is not a Play Store release; production distribution needs a stable signing key and review. See [Android build instructions](apps/android/README.md).

### Web companion

The responsive PWA checks whether its page is in a secure browser context, checks this site's permissions when supported, and links to official security tools. It cannot read files, scan installed apps, or inspect OS antivirus status. Run locally with:

```sh
python3 -m http.server 8080
```

Then open <http://localhost:8080>. HTTPS is needed for installation and service workers in production; localhost is treated as secure by modern browsers.

## Official protection links

Use built-in protection where available and download only from the official publisher. There is no single scanner that can scan every device.

- **Windows:** [Microsoft Safety Scanner — official download page](https://learn.microsoft.com/en-us/defender-endpoint/safety-scanner-download); Microsoft Defender is built into Windows.
- **Android:** [Google Play Protect help](https://support.google.com/googleplay/answer/2812853?hl=en); Play Protect is built into Google Play, not a separate APK download.
- **iPhone/iPad:** [Apple Platform Security guide](https://support.apple.com/guide/security/welcome/web).
- **macOS:** [Apple malware protection guidance](https://support.apple.com/en-us/102445).
- **Linux:** [ClamAV official downloads](https://www.clamav.net/downloads).
- **Optional third-party tools:** [Malwarebytes official downloads](https://www.malwarebytes.com/mwb-download). Check OS compatibility before downloading.

Crity Guard is independent and does not endorse, bundle, or distribute these products. Product availability varies by platform and region.

## Compatibility and privacy

The web app adapts from phone screens to desktops. The native Windows and Android components use platform-native APIs and do not upload scan reports. The Android companion has no broad device permissions. No web app can be literally compatible with every device or replace platform-native malware scanning.
