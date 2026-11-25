param(
  [switch]$Uninstall
)

$StartupDir = [Environment]::GetFolderPath('Startup')
$ShortcutPath = Join-Path $StartupDir 'YouTubeRemoteServer.lnk'

if ($Uninstall) {
  if (Test-Path $ShortcutPath) {
    Remove-Item $ShortcutPath -Force
    Write-Host "Removed YouTube Remote startup shortcut: $ShortcutPath"
  } else {
    Write-Host "No startup shortcut found."
  }
  exit 0
}

$ServerScript = Join-Path $PSScriptRoot 'src\server.js'
if (-not (Test-Path $ServerScript)) {
  Write-Error "Could not find $ServerScript"
  exit 1
}

$NodeExe = (Get-Command node -ErrorAction SilentlyContinue).Source
if (-not $NodeExe) {
  Write-Error "Node.js was not found on PATH. Install Node.js LTS first."
  exit 1
}

$Shell = New-Object -ComObject WScript.Shell
$Shortcut = $Shell.CreateShortcut($ShortcutPath)
$Shortcut.TargetPath = $NodeExe
$Shortcut.Arguments = "`"$ServerScript`" --headless"
$Shortcut.WorkingDirectory = $PSScriptRoot
$Shortcut.WindowStyle = 7
$Shortcut.Description = "YouTube Remote Desktop WebSocket Server"
$Shortcut.Save()

Write-Host "Installed startup shortcut at: $ShortcutPath"
