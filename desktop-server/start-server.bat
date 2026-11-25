@echo off
setlocal
cd /d "%~dp0"

if not exist "node_modules" (
  echo Installing desktop-server dependencies...
  call npm install
)

start "" "http://127.0.0.1:8765"
node src/server.js %*
