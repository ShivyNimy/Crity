#requires -Version 5.1
<#
Crity Guard for Windows
A small Windows Forms front end for Microsoft Defender's built-in scans.
It is not a separate antivirus engine and never claims a device is clean.
#>

$ErrorActionPreference = 'Stop'

try {
    Add-Type -AssemblyName System.Windows.Forms
    Add-Type -AssemblyName System.Drawing
} catch {
    Write-Error 'Crity Guard requires Windows PowerShell 5.1 with Windows Forms.'
    exit 1
}

[System.Windows.Forms.Application]::EnableVisualStyles()

$script:scanJob = $null
$script:scanType = ''
$ink = [System.Drawing.Color]::FromArgb(20, 37, 43)
$muted = [System.Drawing.Color]::FromArgb(98, 114, 113)
$paper = [System.Drawing.Color]::FromArgb(243, 245, 239)
$lime = [System.Drawing.Color]::FromArgb(217, 247, 123)
$line = [System.Drawing.Color]::FromArgb(222, 229, 220)

$form = New-Object System.Windows.Forms.Form
$form.Text = 'Crity Guard for Windows'
$form.StartPosition = 'CenterScreen'
$form.ClientSize = New-Object System.Drawing.Size(600, 500)
$form.MinimumSize = New-Object System.Drawing.Size(616, 539)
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
    param(
        [string]$Text,
        [int]$X,
        [int]$Y,
        [int]$Width,
        [bool]$Primary = $false
    )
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

$brand = New-Label -Text 'CRITY GUARD  /  WINDOWS' -X 28 -Y 22 -Width 500 -Height 24 -Size 9 -Color ([System.Drawing.Color]::FromArgb(85, 111, 55)) -Bold $true
$title = New-Label -Text 'Run a Microsoft Defender scan.' -X 28 -Y 57 -Width 540 -Height 43 -Size 22 -Color $ink -Bold $true
$description = New-Label -Text 'This app requests scans from the antivirus already built into Windows. It does not install or replace an antivirus engine.' -X 30 -Y 105 -Width 530 -Height 48 -Size 10 -Color $muted
$description.AutoSize = $false

$card = New-Object System.Windows.Forms.Panel
$card.Location = New-Object System.Drawing.Point(28, 168)
$card.Size = New-Object System.Drawing.Size(544, 156)
$card.BackColor = [System.Drawing.Color]::White
$card.BorderStyle = [System.Windows.Forms.BorderStyle]::FixedSingle

$cardTitle = New-Label -Text 'WINDOWS SECURITY STATUS' -X 18 -Y 13 -Width 480 -Height 22 -Size 9 -Color $muted -Bold $true
$defenderStatus = New-Label -Text 'Checking Microsoft Defender…' -X 18 -Y 42 -Width 505 -Height 52 -Size 11 -Color $ink
$defenderStatus.AutoSize = $false
$refreshButton = New-ActionButton -Text 'Refresh status' -X 18 -Y 105 -Width 145
$openSecurityButton = New-ActionButton -Text 'Open Windows Security' -X 174 -Y 105 -Width 190
$card.Controls.AddRange(@($cardTitle, $defenderStatus, $refreshButton, $openSecurityButton))

$statusTitle = New-Label -Text 'START A SCAN' -X 30 -Y 340 -Width 500 -Height 22 -Size 9 -Color $muted -Bold $true
$statusLabel = New-Label -Text 'Choose a scan. Defender performs it in the background; check Windows Security for progress and results.' -X 30 -Y 364 -Width 530 -Height 43 -Size 10 -Color $muted
$statusLabel.AutoSize = $false
$quickButton = New-ActionButton -Text 'Start quick scan' -X 30 -Y 419 -Width 190 -Primary $true
$fullButton = New-ActionButton -Text 'Start full scan' -X 235 -Y 419 -Width 190
$footer = New-Label -Text 'If Windows denies the request, open Windows Security or rerun this script as Administrator. Crity Guard never elevates itself.' -X 30 -Y 466 -Width 530 -Height 26 -Size 8 -Color $muted
$footer.AutoSize = $false
$form.Controls.AddRange(@($brand, $title, $description, $card, $statusTitle, $statusLabel, $quickButton, $fullButton, $footer))

function Update-DefenderStatus {
    try {
        Import-Module Defender -ErrorAction Stop
        $state = Get-MpComputerStatus -ErrorAction Stop
        $enabledText = if ($state.AntivirusEnabled) { 'Microsoft Defender Antivirus: active' } else { 'Microsoft Defender Antivirus: not reporting as active' }
        $realtimeText = if ($state.RealTimeProtectionEnabled) { 'Real-time protection: on' } else { 'Real-time protection: off' }
        $signatureText = 'Security intelligence: unavailable'
        if ($state.AntivirusSignatureLastUpdated) {
            $signatureText = 'Security intelligence updated: ' + $state.AntivirusSignatureLastUpdated.ToString('g')
        }
        $defenderStatus.Text = "$enabledText`r`n$realtimeText  ·  $signatureText"
    } catch {
        $defenderStatus.Text = 'Defender status could not be read. Use Windows Security to check your active antivirus provider.'
    }
}

$refreshButton.Add_Click({ Update-DefenderStatus })
$openSecurityButton.Add_Click({
    try {
        Start-Process 'windowsdefender:'
    } catch {
        try { Start-Process 'ms-settings:windowsdefender' } catch { $statusLabel.Text = 'Open Windows Security from the Start menu.' }
    }
})

$timer = New-Object System.Windows.Forms.Timer
$timer.Interval = 500
$timer.Add_Tick({
    if (-not $script:scanJob) { return }
    $job = $script:scanJob
    if ($job.State -eq 'Running' -or $job.State -eq 'NotStarted') {
        $statusLabel.Text = "Microsoft Defender is handling the $($script:scanType.ToLowerInvariant()) scan request. Check Windows Security for progress."
        return
    }

    $timer.Stop()
    $jobState = $job.State
    $jobOutput = (Receive-Job -Job $job -ErrorAction SilentlyContinue 2>&1 | Out-String).Trim()
    Remove-Job -Job $job -Force -ErrorAction SilentlyContinue
    $script:scanJob = $null
    $quickButton.Enabled = $true
    $fullButton.Enabled = $true

    if ($jobState -eq 'Completed') {
        $statusLabel.Text = 'Defender accepted the scan request. The scan may continue in the background; open Windows Security to see progress and results.'
    } else {
        $message = if ($jobOutput) { $jobOutput } else { 'Microsoft Defender could not start the scan.' }
        $statusLabel.Text = "Scan request failed. $message Open Windows Security or try again as Administrator."
    }
})

function Start-DefenderScan {
    param([ValidateSet('QuickScan', 'FullScan')][string]$ScanType)
    if ($script:scanJob -and $script:scanJob.State -eq 'Running') { return }

    $script:scanType = $ScanType
    $quickButton.Enabled = $false
    $fullButton.Enabled = $false
    $statusLabel.Text = "Requesting a Microsoft Defender $($ScanType.ToLowerInvariant())…"
    try {
        $script:scanJob = Start-Job -ArgumentList $ScanType -ScriptBlock {
            param([string]$RequestedScan)
            Import-Module Defender -ErrorAction Stop
            Start-MpScan -ScanType $RequestedScan -ErrorAction Stop
            'Microsoft Defender accepted the scan request.'
        }
        $timer.Start()
    } catch {
        $script:scanJob = $null
        $quickButton.Enabled = $true
        $fullButton.Enabled = $true
        $statusLabel.Text = "Could not request the scan. $($_.Exception.Message) Open Windows Security or try again as Administrator."
    }
}

$quickButton.Add_Click({ Start-DefenderScan -ScanType 'QuickScan' })
$fullButton.Add_Click({ Start-DefenderScan -ScanType 'FullScan' })

Update-DefenderStatus
[void]$form.ShowDialog()

if ($script:scanJob) {
    Remove-Job -Job $script:scanJob -Force -ErrorAction SilentlyContinue
}
