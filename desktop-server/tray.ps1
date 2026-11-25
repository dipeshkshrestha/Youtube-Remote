Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

$ErrorActionPreference = 'Stop'
$ServerDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$DefaultConfigPath = Join-Path $ServerDir 'config\default.json'
$Port = 8765

if (Test-Path $DefaultConfigPath) {
  try {
    $cfg = Get-Content -Raw -Path $DefaultConfigPath | ConvertFrom-Json
    if ($cfg.port) { $Port = [int]$cfg.port }
  } catch {}
}

$DashboardUrl = "http://127.0.0.1:$Port"

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = "node"
$psi.Arguments = "src/server.js"
$psi.WorkingDirectory = $ServerDir
$psi.UseShellExecute = $false
$psi.CreateNoWindow = $true
$psi.WindowStyle = [System.Diagnostics.ProcessWindowStyle]::Hidden

$nodeProcess = New-Object System.Diagnostics.Process
$nodeProcess.StartInfo = $psi
[void]$nodeProcess.Start()

# Build a clean programmatic red play badge icon using System.Drawing
$bitmap = New-Object System.Drawing.Bitmap(32, 32)
$graphics = [System.Drawing.Graphics]::FromImage($bitmap)
$graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$bgBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 255, 45, 32))
$graphics.FillEllipse($bgBrush, 1, 1, 30, 30)
$playPoints = [System.Drawing.Point[]]@(
  (New-Object System.Drawing.Point(12, 9)),
  (New-Object System.Drawing.Point(24, 16)),
  (New-Object System.Drawing.Point(12, 23))
)
$fgBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
$graphics.FillPolygon($fgBrush, $playPoints)
$graphics.Dispose()
$trayIconHandle = $bitmap.GetHicon()
$icon = [System.Drawing.Icon]::FromHandle($trayIconHandle)

$notifyIcon = New-Object System.Windows.Forms.NotifyIcon
$notifyIcon.Icon = $icon
$notifyIcon.Text = "YouTube Remote Server (Port $Port)"
$notifyIcon.Visible = $true

$contextMenu = New-Object System.Windows.Forms.ContextMenuStrip

$openDashboardItem = New-Object System.Windows.Forms.ToolStripMenuItem("Open Companion Dashboard")
$openDashboardItem.Add_Click({
  Start-Process $DashboardUrl
})

$showPinItem = New-Object System.Windows.Forms.ToolStripMenuItem("Show Pairing PIN & IP")
$showPinItem.Add_Click({
  try {
    $status = Invoke-RestMethod -Uri "$DashboardUrl/api/status" -TimeoutSec 2
    $notifyIcon.ShowBalloonTip(
      6000,
      "YouTube Remote Pairing",
      "IP: $($status.primaryIp):$($status.port)`nPIN: $($status.pairingPin)",
      [System.Windows.Forms.ToolTipIcon]::Info
    )
  } catch {
    $notifyIcon.ShowBalloonTip(
      4000,
      "YouTube Remote Server",
      "Server is starting or unavailable on $DashboardUrl",
      [System.Windows.Forms.ToolTipIcon]::Warning
    )
  }
})

$exitItem = New-Object System.Windows.Forms.ToolStripMenuItem("Stop Server & Exit")
$exitItem.Add_Click({
  $notifyIcon.Visible = $false
  if ($nodeProcess -and -not $nodeProcess.HasExited) {
    try { $nodeProcess.Kill() } catch {}
  }
  $notifyIcon.Dispose()
  [System.Windows.Forms.Application]::ExitThread()
})

[void]$contextMenu.Items.Add($openDashboardItem)
[void]$contextMenu.Items.Add($showPinItem)
[void]$contextMenu.Items.Add("-")
[void]$contextMenu.Items.Add($exitItem)

$notifyIcon.ContextMenuStrip = $contextMenu
$notifyIcon.Add_DoubleClick({
  Start-Process $DashboardUrl
})

$notifyIcon.ShowBalloonTip(
  4500,
  "YouTube Remote Server Running",
  "Double-click tray icon to open the QR & Pairing dashboard ($DashboardUrl).",
  [System.Windows.Forms.ToolTipIcon]::Info
)

[System.Windows.Forms.Application]::Run()

if ($nodeProcess -and -not $nodeProcess.HasExited) {
  try { $nodeProcess.Kill() } catch {}
}
