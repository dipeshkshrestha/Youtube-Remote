@echo off
cd /d "%~dp0"
if not exist node_modules (
  echo Installing Node.js dependencies first...
  call npm install
)
powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%~dp0tray.ps1"
