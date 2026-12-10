#requires -Version 5.1
<#
Crity Guard for Windows - independent, offline, on-demand file scanner.
Scans only folders the user selects. It does not call Microsoft Defender or any other AV.
#>
param([switch]$SelfTestOnly)

$ErrorActionPreference = 'Stop'

try {
    Add-Type -AssemblyName System.Windows.Forms
    Add-Type -AssemblyName System.Drawing
    Add-Type -AssemblyName System.IO.Compression
} catch {
    Write-Error 'Crity Guard requires Windows PowerShell 5.1 with Windows Forms and .NET Framework 4.5 or later.'
    exit 1
}

[System.Windows.Forms.Application]::EnableVisualStyles()

$script:folderPath = ''
$script:cancelRequested = $false
$script:isScanning = $false
$script:scanStats = $null
$script:maximumFiles = 100000
$script:maximumDepth = 80
$script:maximumFileBytes = 536870912
$script:maximumArchiveEntryBytes = 134217728
$script:maximumArchiveBytes = 536870912
$script:maximumArchiveEntries = 4000
    $script:maximumTextSampleBytes = 1048576
$script:bufferSize = 65536
$script:reportLimit = 100

# EICAR is a harmless industry-standard anti-malware test string, not malware.
# Split it so scanning this source file does not match its own signature.
$eicarText = 'X5O!P%@AP[4\PZX54(P^)7CC)7}$' + 'EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*'
$script:signatures = [System.Collections.Generic.List[byte[]]]::new()
$script:signatures.Add([System.Text.Encoding]::ASCII.GetBytes($eicarText))
$script:signatures.Add([System.Text.Encoding]::Unicode.GetBytes($eicarText))
$script:signatures.Add([System.Text.Encoding]::BigEndianUnicode.GetBytes($eicarText))
$script:maxSignatureLength = 0
foreach ($signature in $script:signatures) {
    if ($signature.Length -gt $script:maxSignatureLength) { $script:maxSignatureLength = $signature.Length }
}

$ink = [System.Drawing.Color]::FromArgb(20, 37, 43)
$muted = [System.Drawing.Color]::FromArgb(98, 114, 113)
$paper = [System.Drawing.Color]::FromArgb(243, 245, 239)
$lime = [System.Drawing.Color]::FromArgb(217, 247, 123)
$line = [System.Drawing.Color]::FromArgb(222, 229, 220)
$script:ink = $ink
$script:muted = $muted
$script:paper = $paper
$script:lime = $lime
$script:line = $line

$form = New-Object System.Windows.Forms.Form
$script:form = $form
$form.Text = 'Crity Guard - Local File Scanner'
$form.StartPosition = 'CenterScreen'
$form.ClientSize = New-Object System.Drawing.Size(760, 700)
$form.MinimumSize = New-Object System.Drawing.Size(720, 640)
$form.BackColor = $paper
$form.ForeColor = $ink
$form.Font = [System.Drawing.Font]::new('Segoe UI', [single]10)
$form.AutoScaleMode = [System.Windows.Forms.AutoScaleMode]::Dpi

function New-Label {
    param(
        [string]$Text,
        [int]$X,
        [int]$Y,
        [int]$Width,
        [int]$Height,
        [int]$Size = 10,
        [System.Drawing.Color]$Color = $script:ink,
        [bool]$Bold = $false
    )
    $label = New-Object System.Windows.Forms.Label
    $label.Text = $Text
    $label.Location = New-Object System.Drawing.Point($X, $Y)
    $label.Size = New-Object System.Drawing.Size($Width, $Height)
    $label.ForeColor = $Color
    $fontStyle = if ($Bold) { [System.Drawing.FontStyle]::Bold } else { [System.Drawing.FontStyle]::Regular }
    $label.Font = [System.Drawing.Font]::new('Segoe UI', [single]$Size, $fontStyle)
    $label.TextAlign = [System.Drawing.ContentAlignment]::MiddleLeft
    return $label
}

function New-ActionButton {
    param([string]$Text, [int]$X, [int]$Y, [int]$Width, [bool]$Primary = $false)
    $button = New-Object System.Windows.Forms.Button
    $button.Text = $Text
    $button.Location = New-Object System.Drawing.Point($X, $Y)
    $button.Size = New-Object System.Drawing.Size($Width, 42)
    $button.FlatStyle = [System.Windows.Forms.FlatStyle]::Flat
    $button.FlatAppearance.BorderSize = 1
    $button.FlatAppearance.BorderColor = if ($Primary) { $script:lime } else { $script:line }
    $button.BackColor = if ($Primary) { $script:lime } else { [System.Drawing.Color]::White }
    $button.ForeColor = $script:ink
    $button.Font = [System.Drawing.Font]::new('Segoe UI', [single]10, [System.Drawing.FontStyle]::Bold)
    $button.Cursor = [System.Windows.Forms.Cursors]::Hand
    return $button
}

$brand = New-Label -Text 'CRITY GUARD  /  WINDOWS' -X 28 -Y 20 -Width 620 -Height 22 -Size 9 -Color ([System.Drawing.Color]::FromArgb(85, 111, 55)) -Bold $true
$title = New-Label -Text 'Scan the files you choose.' -X 28 -Y 50 -Width 690 -Height 40 -Size 22 -Color $ink -Bold $true
$description = New-Label -Text 'Crity uses its own offline file scanner. It does not start or depend on Defender or another antivirus. Select a folder below; scanning never changes or deletes your files.' -X 30 -Y 94 -Width 690 -Height 45 -Size 10 -Color $muted
$description.AutoSize = $false

$folderCard = New-Object System.Windows.Forms.Panel
$folderCard.Location = New-Object System.Drawing.Point(28, 150)
$folderCard.Size = New-Object System.Drawing.Size(704, 130)
$folderCard.BackColor = [System.Drawing.Color]::White
$folderCard.BorderStyle = [System.Windows.Forms.BorderStyle]::FixedSingle
$folderTitle = New-Label -Text 'SCAN SCOPE' -X 16 -Y 10 -Width 660 -Height 20 -Size 9 -Color $muted -Bold $true
$script:folderLabel = New-Label -Text 'No folder selected. Choose a folder to scan.' -X 16 -Y 37 -Width 660 -Height 28 -Size 10 -Color $ink
$script:folderLabel.AutoEllipsis = $true
$script:chooseButton = New-ActionButton -Text 'Choose folder' -X 16 -Y 75 -Width 150
$script:scanButton = New-ActionButton -Text 'Start local scan' -X 178 -Y 75 -Width 175 -Primary $true
$script:scanButton.Enabled = $false
$script:scanButton.BackColor = [System.Drawing.Color]::FromArgb(230, 235, 226)
$script:cancelButton = New-ActionButton -Text 'Cancel scan' -X 365 -Y 75 -Width 140
$script:cancelButton.Enabled = $false
$script:cancelButton.BackColor = [System.Drawing.Color]::FromArgb(245, 245, 245)
$folderCard.Controls.AddRange(@($folderTitle, $script:folderLabel, $script:chooseButton, $script:scanButton, $script:cancelButton))

$statusTitle = New-Label -Text 'SCAN STATUS' -X 30 -Y 298 -Width 680 -Height 20 -Size 9 -Color $muted -Bold $true
$script:statusLabel = New-Label -Text 'Ready. Select a folder, or run the in-memory scanner self-test.' -X 30 -Y 321 -Width 680 -Height 38 -Size 10 -Color $muted
$script:statusLabel.AutoSize = $false
$script:progressBar = New-Object System.Windows.Forms.ProgressBar
$script:progressBar.Location = New-Object System.Drawing.Point(30, 362)
$script:progressBar.Size = New-Object System.Drawing.Size(680, 9)
$script:progressBar.Style = [System.Windows.Forms.ProgressBarStyle]::Marquee
$script:progressBar.MarqueeAnimationSpeed = 25
$script:progressBar.Visible = $false

$resultsTitle = New-Label -Text 'RESULTS' -X 30 -Y 386 -Width 680 -Height 20 -Size 9 -Color $muted -Bold $true
$script:resultsBox = New-Object System.Windows.Forms.TextBox
$script:resultsBox.Location = New-Object System.Drawing.Point(30, 410)
$script:resultsBox.Size = New-Object System.Drawing.Size(680, 200)
$script:resultsBox.Multiline = $true
$script:resultsBox.ReadOnly = $true
$script:resultsBox.WordWrap = $false
$script:resultsBox.ScrollBars = [System.Windows.Forms.ScrollBars]::Both
$script:resultsBox.BackColor = [System.Drawing.Color]::White
$script:resultsBox.Font = [System.Drawing.Font]::new('Consolas', [single]9)
$script:resultsBox.Text = 'No scan has run yet. A file reported as not detected is not proof that it is safe.'

$script:selfTestButton = New-ActionButton -Text 'Test local scanner' -X 30 -Y 625 -Width 170
$testNote = New-Label -Text 'Uses the harmless EICAR test string in memory only; it creates no file.' -X 215 -Y 625 -Width 490 -Height 38 -Size 9 -Color $muted
$footer = New-Label -Text 'Built-in coverage: exact EICAR test signature plus limited script heuristics. No cloud lookups, no external AV calls, and no automatic quarantine. Not a full antivirus.' -X 30 -Y 662 -Width 690 -Height 28 -Size 8 -Color $muted
$footer.AutoSize = $false
$form.Controls.AddRange(@($brand, $title, $description, $folderCard, $statusTitle, $script:statusLabel, $script:progressBar, $resultsTitle, $script:resultsBox, $script:selfTestButton, $testNote, $footer))

function Set-ScanStatus {
    param([string]$Message)
    if ($script:statusLabel -and -not $script:statusLabel.IsDisposed) {
        $script:statusLabel.Text = $Message
        [System.Windows.Forms.Application]::DoEvents()
    }
}

function Test-BytePattern {
    param([byte[]]$Data, [byte[]]$Pattern, [int]$DataLength)
    if ($null -eq $Data -or $null -eq $Pattern -or $Pattern.Length -eq 0 -or $DataLength -lt $Pattern.Length) {
        return $false
    }
    $lastStart = $DataLength - $Pattern.Length
    for ($start = 0; $start -le $lastStart; $start++) {
        if ($Data[$start] -ne $Pattern[0]) { continue }
        $matched = $true
        for ($offset = 1; $offset -lt $Pattern.Length; $offset++) {
            if ($Data[$start + $offset] -ne $Pattern[$offset]) {
                $matched = $false
                break
            }
        }
        if ($matched) { return $true }
    }
    return $false
}

function Get-ScriptHeuristic {
    param([string]$Text, [string]$Name)
    $extension = [System.IO.Path]::GetExtension($Name).ToLowerInvariant()
    $scriptExtensions = @('.ps1', '.bat', '.cmd', '.vbs', '.vbe', '.js', '.jse', '.wsf', '.hta', '.py', '.sh')
    if ($scriptExtensions -notcontains $extension) { return $null }

    # Assemble indicators from fragments to avoid flagging this scanner's own source text.
    $networkA = 'down' + 'loadstring'
    $networkB = 'url' + 'downloadtofile'
    $executeA = 'invoke-' + 'expression'
    $executeB = 'wscript.' + 'shell'
    $obfuscateA = 'from' + 'base64string'
    $obfuscateB = '-encoded' + 'command'
    $persistA = 'currentversion' + '\run'
    $persistB = 'schtasks' + ' /create'

    $groups = New-Object 'System.Collections.Generic.List[string]'
    if ($Text.IndexOf($networkA, [System.StringComparison]::OrdinalIgnoreCase) -ge 0 -or
        $Text.IndexOf($networkB, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
        $groups.Add('network transfer')
    }
    if ($Text.IndexOf($executeA, [System.StringComparison]::OrdinalIgnoreCase) -ge 0 -or
        $Text.IndexOf($executeB, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
        $groups.Add('dynamic execution')
    }
    if ($Text.IndexOf($obfuscateA, [System.StringComparison]::OrdinalIgnoreCase) -ge 0 -or
        $Text.IndexOf($obfuscateB, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
        $groups.Add('obfuscation')
    }
    if ($Text.IndexOf($persistA, [System.StringComparison]::OrdinalIgnoreCase) -ge 0 -or
        $Text.IndexOf($persistB, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
        $groups.Add('persistence')
    }
    if ($groups.Count -lt 2) { return $null }
    return ('multiple script indicators were found (' + ($groups -join ' + ') + '); heuristic only, not a malware verdict')
}

function Get-StreamScanResult {
    param(
        [System.IO.Stream]$Stream,
        [string]$Name,
        [long]$MaxBytes = $script:maximumFileBytes
    )

    $buffer = [byte[]]::new($script:bufferSize)
    $carry = [byte[]]::new([Math]::Max(0, $script:maxSignatureLength - 1))
    $window = [byte[]]::new($script:bufferSize + $carry.Length)
    $carryLength = 0
    $sample = New-Object System.Text.StringBuilder
    $extension = [System.IO.Path]::GetExtension($Name).ToLowerInvariant()
    $scriptExtensions = @('.ps1', '.bat', '.cmd', '.vbs', '.vbe', '.js', '.jse', '.wsf', '.hta', '.py', '.sh')
    $collectText = $scriptExtensions -contains $extension
    [long]$total = 0
    [long]$lastProgress = 0

    try {
        while (-not $script:cancelRequested) {
            $read = $Stream.Read($buffer, 0, $buffer.Length)
            if ($read -le 0) { break }
            $total += $read
            if ($total -gt $MaxBytes) {
                return [pscustomobject]@{ Verdict = 'Skipped'; Reason = ('item exceeds the ' + [Math]::Floor($MaxBytes / 1048576) + ' MiB safety limit'); BytesRead = $total }
            }

            $windowLength = $carryLength + $read
            if ($carryLength -gt 0) { [System.Array]::Copy($carry, 0, $window, 0, $carryLength) }
            [System.Array]::Copy($buffer, 0, $window, $carryLength, $read)
            foreach ($signature in $script:signatures) {
                if (Test-BytePattern -Data $window -Pattern $signature -DataLength $windowLength) {
                    return [pscustomobject]@{ Verdict = 'Signature'; Reason = 'EICAR standard anti-malware test signature (harmless test pattern)'; BytesRead = $total }
                }
            }

            $carryLength = [Math]::Min($carry.Length, $windowLength)
            if ($carryLength -gt 0) {
                [System.Array]::Copy($window, $windowLength - $carryLength, $carry, 0, $carryLength)
            }
            if ($collectText -and $sample.Length -lt $script:maximumTextSampleBytes) {
                $take = [Math]::Min($read, $script:maximumTextSampleBytes - $sample.Length)
                for ($index = 0; $index -lt $take; $index++) {
                    $value = [int]$buffer[$index]
                    if (($value -ge 32 -and $value -le 126) -or $value -eq 9 -or $value -eq 10 -or $value -eq 13) {
                        [void]$sample.Append([char]$value)
                    }
                }
            }
            if ($total - $lastProgress -ge 8388608) {
                Set-ScanStatus ('Scanning ' + $Name + ' (' + [Math]::Floor($total / 1048576) + ' MiB read)')
                $lastProgress = $total
            }
        }
    } catch {
        return [pscustomobject]@{ Verdict = 'Error'; Reason = $_.Exception.Message; BytesRead = $total }
    }

    if ($script:cancelRequested) {
        return [pscustomobject]@{ Verdict = 'Skipped'; Reason = 'scan cancelled'; BytesRead = $total }
    }
    $reason = if ($collectText) { Get-ScriptHeuristic -Text $sample.ToString() -Name $Name } else { $null }
    if ($reason) {
        return [pscustomobject]@{ Verdict = 'Suspicious'; Reason = $reason; BytesRead = $total }
    }
    return [pscustomobject]@{ Verdict = 'Clean'; Reason = 'no built-in Crity signature or supported heuristic matched'; BytesRead = $total }
}

function Add-ScanResult {
    param([string]$Name, [pscustomobject]$Result)
    switch ($Result.Verdict) {
        'Clean' { $script:scanStats.NotDetected++ }
        'Signature' {
            $script:scanStats.SignatureFindings++
            if ($script:scanStats.Report.Count -lt $script:reportLimit) { $script:scanStats.Report.Add(('SIGNATURE MATCH - ' + $Name + ' - ' + $Result.Reason)) }
        }
        'Suspicious' {
            $script:scanStats.SuspiciousFindings++
            if ($script:scanStats.Report.Count -lt $script:reportLimit) { $script:scanStats.Report.Add(('REVIEW - ' + $Name + ' - ' + $Result.Reason)) }
        }
        'Error' {
            $script:scanStats.Errors++
            if ($script:scanStats.Report.Count -lt $script:reportLimit) { $script:scanStats.Report.Add(('UNREADABLE - ' + $Name + ' - ' + $Result.Reason)) }
        }
        'Skipped' {
            $script:scanStats.Skipped++
            if ($script:scanStats.Report.Count -lt $script:reportLimit) { $script:scanStats.Report.Add(('NOT FULLY SCANNED - ' + $Name + ' - ' + $Result.Reason)) }
        }
    }
    $script:scanStats.Processed++
    if (($script:scanStats.Processed % 10) -eq 0) {
        Set-ScanStatus ('Items checked: ' + $script:scanStats.Processed + ' | signature matches: ' + $script:scanStats.SignatureFindings + ' | review: ' + $script:scanStats.SuspiciousFindings)
    }
}

function Scan-ZipFile {
    param([string]$Path)
    $stream = $null
    $archive = $null
    [long]$expandedBytes = 0
    $entryCount = 0
    $hadFile = $false
    $stopReason = $null
    try {
        $share = [System.IO.FileShare]::ReadWrite -bor [System.IO.FileShare]::Delete
        $stream = [System.IO.File]::Open($Path, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, $share)
        $archive = [System.IO.Compression.ZipArchive]::new($stream, [System.IO.Compression.ZipArchiveMode]::Read, $true)
        foreach ($entry in $archive.Entries) {
            if ($script:cancelRequested) { break }
            if ([string]::IsNullOrEmpty($entry.Name)) { continue }
            $hadFile = $true
            $entryCount++
            $entryPath = $Path + '!' + $entry.FullName
            if ($entryCount -gt $script:maximumArchiveEntries) {
                $stopReason = 'archive entry safety limit exceeded'
                break
            }
            if ($entry.Length -gt $script:maximumArchiveEntryBytes -or
                ($expandedBytes + $entry.Length) -gt $script:maximumArchiveBytes) {
                $stopReason = 'archive uncompressed-size safety limit exceeded'
                break
            }
            Set-ScanStatus ('Scanning ' + $entryPath)
            $entryStream = $null
            try {
                $entryStream = $entry.Open()
                $result = Get-StreamScanResult -Stream $entryStream -Name $entry.FullName -MaxBytes $script:maximumArchiveEntryBytes
                Add-ScanResult -Name $entryPath -Result $result
                $expandedBytes += $result.BytesRead
                if ($result.Verdict -in @('Signature', 'Skipped', 'Error')) {
                    $stopReason = 'archive scan stopped early; remaining entries were not checked'
                    break
                }
            } finally {
                if ($entryStream) { $entryStream.Dispose() }
            }
        }
        if ($script:cancelRequested -and $hadFile) {
            $stopReason = 'archive scan cancelled before remaining entries were checked'
        }
        if ($stopReason) {
            Add-ScanResult -Name $Path -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = $stopReason; BytesRead = $expandedBytes })
        }
        if (-not $hadFile -and -not $script:cancelRequested) {
            Add-ScanResult -Name $Path -Result ([pscustomobject]@{ Verdict = 'Clean'; Reason = 'archive contains no files'; BytesRead = 0 })
        }
    } catch {
        Add-ScanResult -Name $Path -Result ([pscustomobject]@{ Verdict = 'Error'; Reason = $_.Exception.Message; BytesRead = $expandedBytes })
    } finally {
        if ($archive) { $archive.Dispose() }
        if ($stream) { $stream.Dispose() }
    }
}

function Scan-FilePath {
    param([string]$Path)
    if ($script:cancelRequested) { return }
    try {
        $extension = [System.IO.Path]::GetExtension($Path).ToLowerInvariant()
        $zipExtensions = @('.zip', '.jar', '.apk', '.docx', '.xlsx', '.pptx', '.odt', '.ods', '.odp')
        $unsupportedArchives = @('.7z', '.rar', '.gz', '.tgz', '.bz2', '.xz', '.tar')
        if ($zipExtensions -contains $extension) {
            Scan-ZipFile -Path $Path
            return
        }
        if ($unsupportedArchives -contains $extension) {
            Add-ScanResult -Name $Path -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'this compressed archive format is not expanded by Crity'; BytesRead = 0 })
            return
        }
        $share = [System.IO.FileShare]::ReadWrite -bor [System.IO.FileShare]::Delete
        $stream = [System.IO.File]::Open($Path, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, $share)
        try {
            $result = Get-StreamScanResult -Stream $stream -Name $Path -MaxBytes $script:maximumFileBytes
            Add-ScanResult -Name $Path -Result $result
        } finally {
            $stream.Dispose()
        }
    } catch {
        Add-ScanResult -Name $Path -Result ([pscustomobject]@{ Verdict = 'Error'; Reason = $_.Exception.Message; BytesRead = 0 })
    }
}

function Format-ScanSummary {
    $summary = 'Items checked: ' + $script:scanStats.Processed + ' | Not detected: ' + $script:scanStats.NotDetected +
        ' | Signature matches: ' + $script:scanStats.SignatureFindings + ' | Review: ' + $script:scanStats.SuspiciousFindings +
        ' | Errors: ' + $script:scanStats.Errors + ' | Skipped: ' + $script:scanStats.Skipped
    $lines = New-Object 'System.Collections.Generic.List[string]'
    $lines.Add($summary)
    if ($script:cancelRequested) { $lines.Add('Scan cancelled; remaining items were not checked.') }
    $lines.Add('')
    if ($script:scanStats.Report.Count -eq 0) {
        $lines.Add('No built-in signature or supported heuristic matched. This is not a clean bill of health.')
    } else {
        foreach ($item in $script:scanStats.Report) { $lines.Add($item) }
        if ($script:scanStats.Processed -gt $script:reportLimit -and $script:scanStats.Report.Count -ge $script:reportLimit) {
            $lines.Add('Further results were not displayed.')
        }
    }
    $script:resultsBox.Text = [string]::Join([Environment]::NewLine, $lines.ToArray())
}

function Start-LocalScan {
    if ([string]::IsNullOrWhiteSpace($script:folderPath) -or -not (Test-Path -LiteralPath $script:folderPath -PathType Container)) {
        [System.Windows.Forms.MessageBox]::Show('Choose a folder that exists and that your account can read.', 'Crity Guard') | Out-Null
        return
    }
    if ($script:isScanning) { return }

    $script:isScanning = $true
    $script:cancelRequested = $false
    $script:scanStats = [pscustomobject]@{
        Processed = 0; NotDetected = 0; SignatureFindings = 0; SuspiciousFindings = 0; Errors = 0; Skipped = 0
        Report = (New-Object 'System.Collections.Generic.List[string]')
    }
    $script:chooseButton.Enabled = $false
    $script:scanButton.Enabled = $false
    $script:selfTestButton.Enabled = $false
    $script:cancelButton.Enabled = $true
    $script:progressBar.Visible = $true
    $script:resultsBox.Clear()
    Set-ScanStatus ('Starting local scan of ' + $script:folderPath)

    $stack = New-Object System.Collections.Stack
    $stack.Push([pscustomobject]@{ Path = $script:folderPath; Depth = 0 })
    $directoriesSeen = 0
    try {
        while ($stack.Count -gt 0 -and -not $script:cancelRequested) {
            $node = $stack.Pop()
            $directoriesSeen++
            if ($directoriesSeen -gt $script:maximumFiles) {
                Add-ScanResult -Name $node.Path -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'folder item safety limit exceeded'; BytesRead = 0 })
                break
            }
            if ($node.Depth -gt $script:maximumDepth) {
                Add-ScanResult -Name $node.Path -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'folder nesting safety limit exceeded'; BytesRead = 0 })
                continue
            }
            Set-ScanStatus ('Reading folder ' + $node.Path + ' | items checked: ' + $script:scanStats.Processed)
            try {
                $children = Get-ChildItem -LiteralPath $node.Path -Force -ErrorAction Stop
            } catch {
                Add-ScanResult -Name $node.Path -Result ([pscustomobject]@{ Verdict = 'Error'; Reason = $_.Exception.Message; BytesRead = 0 })
                continue
            }
            foreach ($child in $children) {
                if ($script:cancelRequested) { break }
                if ($child.Attributes -band [System.IO.FileAttributes]::ReparsePoint) {
                    if ($child.PSIsContainer) {
                        Add-ScanResult -Name $child.FullName -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'reparse-point folder not followed'; BytesRead = 0 })
                    } else {
                        Add-ScanResult -Name $child.FullName -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'reparse-point file not followed'; BytesRead = 0 })
                    }
                    continue
                }
                if ($child.PSIsContainer) {
                    if ($node.Depth -ge $script:maximumDepth) {
                        Add-ScanResult -Name $child.FullName -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'folder nesting safety limit exceeded'; BytesRead = 0 })
                    } else {
                        $stack.Push([pscustomobject]@{ Path = $child.FullName; Depth = ($node.Depth + 1) })
                    }
                } else {
                    if ($script:scanStats.Processed -ge $script:maximumFiles) {
                        Add-ScanResult -Name $child.FullName -Result ([pscustomobject]@{ Verdict = 'Skipped'; Reason = 'folder item safety limit exceeded'; BytesRead = 0 })
                        $script:cancelRequested = $true
                        break
                    }
                    Set-ScanStatus ('Scanning ' + $child.FullName)
                    Scan-FilePath -Path $child.FullName
                }
                [System.Windows.Forms.Application]::DoEvents()
            }
        }
    } finally {
        Format-ScanSummary
        $script:isScanning = $false
        $script:progressBar.Visible = $false
        $script:chooseButton.Enabled = $true
        $script:scanButton.Enabled = $true
        $script:selfTestButton.Enabled = $true
        $script:cancelButton.Enabled = $false
    }
    if ($script:cancelRequested) {
        Set-ScanStatus 'Scan stopped. Review the partial results; remaining items were not checked.'
    } else {
        Set-ScanStatus 'Local scan finished. Review signature matches, heuristics, errors, and skipped items.'
    }
}

function Run-ScannerSelfTest {
    if ($script:isScanning) { return }
    $script:selfTestButton.Enabled = $false
    $script:chooseButton.Enabled = $false
    $script:scanButton.Enabled = $false
    $script:cancelButton.Enabled = $false
    $script:progressBar.Visible = $true
    Set-ScanStatus 'Running the harmless in-memory scanner self-test...'
    try {
        $bytes = $script:signatures[0]
        $prefixLength = $script:bufferSize - 20
        $boundaryBytes = [byte[]]::new($prefixLength + $bytes.Length)
        for ($index = 0; $index -lt $prefixLength; $index++) { $boundaryBytes[$index] = 65 }
        [System.Array]::Copy($bytes, 0, $boundaryBytes, $prefixLength, $bytes.Length)
        $memory = [System.IO.MemoryStream]::new($boundaryBytes, $false)
        try {
            $script:cancelRequested = $false
            $result = Get-StreamScanResult -Stream $memory -Name 'self-test.com' -MaxBytes ($boundaryBytes.Length + 16)
        } finally {
            $memory.Dispose()
        }
        $utf16Bytes = [System.Text.Encoding]::Unicode.GetBytes($eicarText)
        $utf16Stream = [System.IO.MemoryStream]::new($utf16Bytes, $false)
        try {
            $utf16Result = Get-StreamScanResult -Stream $utf16Stream -Name 'self-test.txt' -MaxBytes ($utf16Bytes.Length + 16)
        } finally {
            $utf16Stream.Dispose()
        }
        if ($result.Verdict -eq 'Signature' -and $utf16Result.Verdict -eq 'Signature') {
            $script:resultsBox.Text = 'Engine self-test: PASS' + [Environment]::NewLine + 'Crity recognized the harmless EICAR test string across a read boundary and in UTF-16, entirely in memory. No file was created.'
            Set-ScanStatus 'Self-test passed: Crity local signature engine recognized its safe test sample.'
        } else {
            $script:resultsBox.Text = 'Engine self-test: FAIL - ' + $result.Verdict + ' - ' + $result.Reason
            Set-ScanStatus 'Self-test failed. The built-in signature did not match its test sample.'
        }
    } finally {
        $script:progressBar.Visible = $false
        $script:selfTestButton.Enabled = $true
        $script:chooseButton.Enabled = $true
        $script:scanButton.Enabled = -not [string]::IsNullOrWhiteSpace($script:folderPath)
    }
}

if ($SelfTestOnly) {
    Run-ScannerSelfTest
    if ($script:resultsBox.Text.StartsWith('Engine self-test: PASS')) {
        Write-Output $script:resultsBox.Text
        exit 0
    }
    Write-Error ('Scanner self-test failed: ' + $script:resultsBox.Text)
    exit 1
}

$script:chooseButton.Add_Click({
    $dialog = New-Object System.Windows.Forms.FolderBrowserDialog
    $dialog.Description = 'Choose a folder for Crity Guard to scan. Only readable files in this folder are checked.'
    $dialog.ShowNewFolderButton = $false
    if ($script:folderPath -and (Test-Path -LiteralPath $script:folderPath -PathType Container)) {
        $dialog.SelectedPath = $script:folderPath
    } else {
        $dialog.SelectedPath = $env:USERPROFILE
    }
    if ($dialog.ShowDialog($script:form) -eq [System.Windows.Forms.DialogResult]::OK) {
        $script:folderPath = $dialog.SelectedPath
        $script:folderLabel.Text = $script:folderPath
        $script:scanButton.Enabled = $true
        Set-ScanStatus 'Folder selected. Start a local scan when ready.'
    }
    $dialog.Dispose()
})
$script:scanButton.Add_Click({ Start-LocalScan })
$script:cancelButton.Add_Click({
    if ($script:isScanning) {
        $script:cancelRequested = $true
        $script:cancelButton.Enabled = $false
        Set-ScanStatus 'Cancelling. The current file read will finish safely.'
    }
})
$script:selfTestButton.Add_Click({ Run-ScannerSelfTest })
$form.Add_FormClosing({
    param($sender, $eventArgs)
    if ($script:isScanning) {
        $eventArgs.Cancel = $true
        $script:cancelRequested = $true
        Set-ScanStatus 'Cancelling the scan. Close Crity Guard again after results appear.'
    }
})

[void]$form.ShowDialog()
