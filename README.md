# Crity Guard

**Crity Guard is an independent, offline, on-demand file scanner for Windows and Android.** It runs its own small local scanning engine and does not hand scans to Microsoft Defender, Google Play Protect, or another antivirus app.

> **Scope and limits:** Crity scans only the folder or files you explicitly select. Its built-in detection is intentionally limited: an exact EICAR anti-malware *test* signature, a few script-behavior heuristics, and file entries inside supported ZIP-based archives. The EICAR string is harmless test data, not a real virus. A clean result means only that these limited checks did not match. Crity is not a full antivirus, has no real-time or kernel protection, does not update its signatures from a server, and does not delete or quarantine files.

## Preview downloads

- [Windows app (`.exe`, x64)](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Windows-x64.exe)
- [Android local scanner (`.apk`, debug/test build)](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Android-debug.apk)
- [Release notes and both downloads](https://github.com/ShivyNimy/Crity/releases/tag/v0.2.2-preview)

These are preview builds. The Windows x64 executable is a self-contained, unsigned preview that embeds the scanner and opens its UI without a terminal window; Windows PowerShell runs hidden in the background. Windows SmartScreen may warn because this preview is unsigned. The Android APK is debug-signed and may require allowing installation from the browser or file manager that opened it. Uninstall an earlier preview before installing this build if Android reports a signature conflict. It is not a Play Store release.

## Windows 10/11

Download and double-click the [Windows x64 app](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Windows-x64.exe). It opens the scanner UI directly; the built-in Windows PowerShell 5.1 process runs hidden in the background, with no terminal window. Choose a folder and start a scan. It recursively reads accessible files, scans supported ZIP-based archives without extracting them, skips reparse points and unsupported archive formats, and reports signature matches, heuristics, errors, and skipped items. It never contacts or invokes Defender or another AV, and it does not modify scanned files. Source files: [`CrityGuard.ps1`](apps/windows/CrityGuard.ps1), [`Program.cs`](apps/windows/Program.cs), and [`CrityGuard.Launcher.csproj`](apps/windows/CrityGuard.Launcher.csproj).

Requirements and launch instructions: [Windows README](apps/windows/README.md).

## Android 6.0 and later

Install the [debug APK](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Android-debug.apk). Choose a folder through Android's system document picker or select files, then tap **Start local scan**. Crity reads only user-granted items and does not upload files or reports. A cloud-backed document provider may download its selected file using that provider's service. The app requests no broad storage or installed-app permissions and has no network permission.

Android's app sandbox prevents Crity from reading other apps' private files, so it cannot scan every installed app or the whole device. Supported ZIP-based archives are inspected entry-by-entry without extraction. See [Android build and use instructions](apps/android/README.md).

## Verify the scanner

Both apps include **Test local scanner** / **Test the local signature engine**. This runs the standard harmless EICAR test string in memory, confirms Crity's own signature matcher recognizes it, and creates no file. You can also create a test file in a folder you select using this exact text (for manual testing only):

```text
X5O!P%@AP[4\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*
```

The app should report **EICAR standard anti-malware test signature**. Do not use real malware to test this app.

## Detection details

- **Exact signature:** ASCII, UTF-16 little-endian, and UTF-16 big-endian forms of the EICAR test string.
- **Heuristics:** a small number of combinations of script indicators (network transfer, dynamic execution, obfuscation, and persistence) in common script file types. These are review signals, not malware verdicts; legitimate scripts may match.
- **Supported archive containers:** ZIP, JAR, APK, Office Open XML, and OpenDocument ZIP packages. Archive entries are read in place; nested archives and unsupported formats such as 7z/RAR are not inspected internally. Size, depth, and entry-count limits may cause an item to be marked skipped.
- **Privacy:** scans are local; no file content, hashes, or reports are uploaded. Crity does not call an online reputation service.
- **Remediation:** Crity reports findings but leaves files unchanged. Review a finding before taking action; do not delete a file based only on a heuristic.

## Web companion

The existing PWA checks browser-visible signals and links to security guidance; it is not a device scanner. Run it locally with:

```sh
python3 -m http.server 8080
```

Then open <http://localhost:8080>. HTTPS is needed for installation and service workers in production; localhost is treated as secure by modern browsers.

## Source and builds

Windows source and launcher project are in [`apps/windows`](apps/windows); the local scanner script is embedded in the executable and run with its console hidden. The Android Java/Gradle project is in [`apps/android`](apps/android). GitHub Actions builds and tests both platform apps; see [app build runs](https://github.com/ShivyNimy/Crity/actions/workflows/android-debug.yml).
