# Crity Guard for Windows

A small PowerShell/Windows Forms front end that asks **Microsoft Defender Antivirus** to run a Quick Scan or Full Scan. The Defender engine performs the scan; Crity Guard is not a separate antivirus product and does not claim the device is clean.

## Requirements

- Windows 10 or 11 with Windows PowerShell 5.1.
- Microsoft Defender Antivirus enabled. If another antivirus provider is active, use that provider's own app.
- Administrator privileges may be required to start a scan. Crity Guard never elevates itself.

## Run

Open Windows PowerShell and run:

```powershell
.\CrityGuard.ps1
```

If PowerShell blocks a downloaded script, use the file's Properties > **Unblock** when available, or download it from the repository's Releases page. Do not lower the machine-wide execution policy. If scan start is denied, open Windows Security or run PowerShell as Administrator and try again.

The app submits the scan request to Defender and points you to Windows Security for progress and results. A successful request is not a guarantee that no malware exists.
