# Crity Guard

**A responsive, privacy-first web companion for basic browser checks and trustworthy next steps.** It works in modern browsers on phones, tablets, laptops, and desktops, and can be installed as a small offline-capable web app on supported browsers.

> **Important:** Crity Guard is not antivirus software. A website cannot inspect your device’s files, installed apps, running processes, operating-system patch level, or antivirus status. A completed browser check does **not** prove that your device is free of malware.

## What it checks

- Whether the page is running in a secure browser context.
- Whether the current website has permission for camera, microphone, location, or notifications, when the browser exposes that information. It never requests those permissions.
- A best-effort browser and device-family hint, detected locally so the app can highlight relevant guidance.
- An explicit notice that a full-device malware scan is unavailable to a web page.

Checks run in the browser. The app does not open files, upload a scan report, use analytics, or contact third-party services. Its service worker only caches the app shell for offline use. External links are opened only when you choose one.

## Official protection and download links

Choose the link for your actual operating system. Use built-in protection where available, and download software only from its official publisher. These are platform-specific options—there is no one antivirus download that can scan every device.

- **Windows 10/11:** [Microsoft Safety Scanner — official download page](https://learn.microsoft.com/en-us/defender-endpoint/safety-scanner-download). Windows Security and Microsoft Defender are also built into Windows.
- **Android:** [Google Play Protect help](https://support.google.com/googleplay/answer/2812853?hl=en). Play Protect is built into Google Play; it is not a separate APK download.
- **iPhone/iPad:** [Apple Platform Security guide](https://support.apple.com/guide/security/welcome/web). Keep iOS/iPadOS updated and use Apple’s built-in protections.
- **macOS:** [Apple: Protect your Mac from malware](https://support.apple.com/en-us/102445). [Malwarebytes official downloads](https://www.malwarebytes.com/mwb-download) is an optional third-party option; check that the product supports your version of macOS.
- **Linux:** [ClamAV official downloads](https://www.clamav.net/downloads). Keep your distribution and software updated from trusted repositories.
- **Other supported devices:** [Malwarebytes official downloads](https://www.malwarebytes.com/mwb-download) lists the products it currently offers. Check platform compatibility before downloading.

Crity Guard is independent and does not endorse, bundle, or distribute these products. Product availability and features can vary by platform and region.

## Run locally

No build step or package installation is required. From this folder, start a static server:

```sh
python3 -m http.server 8080
```

Then open <http://localhost:8080>. The service worker and install features require HTTPS in production; localhost is treated as a secure context by modern browsers.

## Deploy

This is a static site. Deploy the repository root with Vercel (framework preset: **Other**, build command: none, output directory: `.`), or any static host that serves the files as-is. Use HTTPS for service-worker and install support.

## Compatibility

The layout adapts to narrow phone screens through desktop displays and uses standard HTML, CSS, and JavaScript with no external runtime dependencies. Install prompts are available only in browsers that support PWA installation; the site itself remains usable in a regular browser. No web app can be literally compatible with every device or replace platform-native malware scanning.
