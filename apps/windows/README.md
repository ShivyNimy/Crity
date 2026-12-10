# Crity Guard for Windows

Crity Guard is an independent, offline, on-demand file scanner written in PowerShell. It scans a folder you select, reads files locally, and reports matches. It does **not** invoke Microsoft Defender or another antivirus, and it does not modify, delete, or quarantine files.

## Requirements

- Windows 10 or Windows 11.
- Windows PowerShell 5.1 and .NET Framework 4.5 or later (included on supported Windows versions).
- Read access to the folder you choose. Some protected files may require an elevated PowerShell window; Crity never elevates itself.

## Run

Download [`CrityGuard.ps1`](https://github.com/ShivyNimy/Crity/releases/download/v0.2.0-preview/CrityGuard.ps1), open Windows PowerShell, change to the download folder, then run:

```powershell
.\CrityGuard.ps1
```

If PowerShell blocks the downloaded script, use the file's Properties > **Unblock** when available. Do not lower the machine-wide execution policy. Select a folder and press **Start local scan**. The scanner reads recursively, skips reparse points, and displays unreadable, skipped, signature-match, and heuristic results. It never follows directory junctions or symbolic links.

You can press **Test local scanner** to verify the in-memory EICAR test-signature matcher without creating a file. The EICAR string is harmless test data, not a live virus.

## What it checks

- Exact ASCII, UTF-16LE, or UTF-16BE EICAR standard anti-malware test signature.
- Limited combinations of script indicators in `.ps1`, `.bat`, `.cmd`, `.vbs`, `.vbe`, `.js`, `.jse`, `.wsf`, `.hta`, `.py`, and `.sh` files. These are heuristic review signals and can produce false positives.
- ZIP-based containers including ZIP, JAR, APK, Office Open XML, and OpenDocument files. Entries are read without extracting. Nested archives and formats such as 7z, RAR, gzip, and tar are not inspected internally.

Safety limits include 512 MiB per ordinary file, 128 MiB per archive entry, 512 MiB expanded per archive, 4,000 entries per archive, 100,000 traversed items, and 80 directory levels. Items beyond limits are reported as skipped rather than clean.

## Important limitations

This is a small educational/local scanner, not a full antivirus. It has no real-time monitoring, kernel driver, online reputation lookup, or regularly updated malware database. Its only built-in exact signature is the harmless EICAR test pattern. A result of **Not detected** does not prove a file or device is safe. Crity reports only and does not remove threats. Do not test with real malware.
