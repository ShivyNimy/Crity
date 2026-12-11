# Crity Guard for Windows

Crity Guard is an independent, offline, on-demand file scanner. The downloadable Windows app is a single x64 `.exe`; double-clicking it opens the scanner UI. It does not show a terminal window. Its embedded PowerShell scanner runs hidden in the background using Windows PowerShell 5.1 included with Windows 10/11. The launcher changes no machine-wide PowerShell policy and invokes no external antivirus.

## Download and run

Download the [Crity Guard Windows x64 executable](https://github.com/ShivyNimy/Crity/releases/download/v0.2.2-preview/CrityGuard-Windows-x64.exe) from the [preview release](https://github.com/ShivyNimy/Crity/releases/tag/v0.2.2-preview), then double-click `CrityGuard-Windows-x64.exe`. Choose a folder and press **Start local scan**. Crity reads accessible files, skips reparse points, and reports matches, heuristics, errors, and skipped items. It never changes or deletes scanned files.

This is an unsigned preview, so Windows SmartScreen may show a warning. Only run the executable downloaded from this repository's official release. The executable targets 64-bit Windows 10/11 and uses the Windows PowerShell 5.1 component built into those versions; no separate .NET runtime install is required.

## Scanner coverage and limits

- Exact ASCII, UTF-16LE, or UTF-16BE EICAR standard anti-malware test signature. EICAR is harmless test data, not a live virus.
- Limited combinations of script indicators in `.ps1`, `.bat`, `.cmd`, `.vbs`, `.vbe`, `.js`, `.jse`, `.wsf`, `.hta`, `.py`, and `.sh` files. These are heuristic review signals and can produce false positives.
- ZIP-based containers including ZIP, JAR, APK, Office Open XML, and OpenDocument files. Entries are read without extracting. Nested archives and unsupported formats such as 7z, RAR, gzip, and tar are not inspected internally.

Safety limits include 512 MiB per ordinary file, 128 MiB per archive entry, 512 MiB expanded per archive, 4,000 entries per archive, 100,000 traversed items, and 80 directory levels. Items beyond limits are reported as skipped rather than clean.

Press **Test local scanner** in the app to verify the in-memory signature matcher; it creates no file. The Windows CI build also launches the packaged executable in hidden self-test mode.

## Important limitations

This is a small local scanner, not a full antivirus. It has no real-time monitoring, kernel driver, online reputation lookup, or regularly updated malware database. Its only built-in exact signature is the harmless EICAR test pattern. **Not detected** does not prove a file or device is safe. Crity reports findings only; it does not quarantine or remove threats. Do not test with real malware.

## Build from source

Requirements: Windows 10/11 x64 and .NET 8 SDK.

```powershell
dotnet publish .\CrityGuard.Launcher.csproj --configuration Release --runtime win-x64 --self-contained true -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -o .\publish
```

The published `CrityGuard.exe` embeds `CrityGuard.ps1`; the launcher starts it without displaying a console. The scanner source is included in this folder.
