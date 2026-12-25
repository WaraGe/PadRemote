@echo off
rem SPDX-License-Identifier: GPL-3.0-only
rem PadRemote PC companion server - one-click launcher for Windows.
setlocal
chcp 65001 >nul
title PadRemote PC server
cd /d "%~dp0"

set "PY="
where py >nul 2>&1
if not errorlevel 1 set "PY=py -3"
if not defined PY (
  where python >nul 2>&1
  if not errorlevel 1 set "PY=python"
)
if not defined PY (
  echo Python 3.9 or newer is required.
  echo Install it from https://www.python.org/downloads/windows/ (tick "Add python.exe to PATH")
  echo or run  powershell -ExecutionPolicy Bypass -File setup-windows.ps1  which tries winget.
  pause
  exit /b 1
)

%PY% -c "import sys; raise SystemExit(0 if sys.version_info >= (3, 9) else 1)" >nul 2>&1
if errorlevel 1 (
  echo Python 3.9 or newer is required. Found:
  %PY% --version
  pause
  exit /b 1
)

%PY% padremote_server.py %*
if errorlevel 1 (
  echo.
  echo PadRemote server stopped with an error. See the message above.
  pause
)
endlocal
