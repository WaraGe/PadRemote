# SPDX-License-Identifier: GPL-3.0-only
# PadRemote PC server one-click setup for Windows (PowerShell 5.1 or PowerShell 7).
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File setup-windows.ps1
#   powershell -ExecutionPolicy Bypass -File setup-windows.ps1 -Port 8765 -Firewall -NoBrowser
#
# What it does:
#   1. Finds Python 3.9+ (py -3 or python). If missing, offers to install Python 3.12 with winget.
#   2. Optionally adds a Private-profile inbound firewall rule for the chosen TCP port (-Firewall).
#   3. Starts padremote_server.py, which prints the pairing URL + QR and opens the setup page.
# No third-party Python package is required; the server uses only the standard library.
param(
  [int]$Port = 8765,
  [switch]$Firewall,
  [switch]$InstallPython,
  [switch]$NoBrowser,
  [switch]$NoQr
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

function Find-Python {
  try {
    & py -3 -c "import sys; raise SystemExit(0 if sys.version_info >= (3, 9) else 1)" 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { return @('py', '-3') }
  } catch {}
  try {
    & python -c "import sys; raise SystemExit(0 if sys.version_info >= (3, 9) else 1)" 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { return @('python') }
  } catch {}
  return $null
}

$python = Find-Python
if (-not $python) {
  Write-Host 'Python 3.9+ was not found.'
  if ($InstallPython -or (Read-Host 'Install Python 3.12 now with winget? [y/N]') -match '^[yY]') {
    $winget = Get-Command winget -ErrorAction SilentlyContinue
    if (-not $winget) {
      Write-Host 'winget is not available. Install Python from https://www.python.org/downloads/windows/ and run this script again.'
      exit 1
    }
    & winget install --id Python.Python.3.12 -e --accept-source-agreements --accept-package-agreements
    Write-Host 'Python installed. Close this window, open a new one, and run setup-windows.ps1 again.'
    exit 0
  }
  Write-Host 'Install it from https://www.python.org/downloads/windows/ (tick "Add python.exe to PATH"), then run this script again.'
  exit 1
}

if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot 'padremote_server.py'))) {
  Write-Host 'padremote_server.py was not found next to this script. Unzip PadRemote-pc-server.zip fully first.'
  exit 1
}

if ($Firewall) {
  try {
    $existing = Get-NetFirewallRule -DisplayName 'PadRemote PC server' -ErrorAction SilentlyContinue
    # v0.1.9: an older rule for another port (e.g. the default 8765 after -Port 9000) does not
    # open the new port. Check the rule's port filter and replace the rule when it differs.
    $portOpen = $false
    if ($existing) {
      $portFilter = $existing | Get-NetFirewallPortFilter -ErrorAction SilentlyContinue
      if ($portFilter -and (@($portFilter.LocalPort) -contains "$Port")) { $portOpen = $true }
    }
    if (-not $portOpen) {
      if ($existing) { Remove-NetFirewallRule -DisplayName 'PadRemote PC server' -ErrorAction SilentlyContinue | Out-Null }
      New-NetFirewallRule -DisplayName 'PadRemote PC server' -Direction Inbound -Protocol TCP -LocalPort $Port -Profile Private -Action Allow | Out-Null
    }
    Write-Host "Firewall: inbound TCP $Port allowed on the Private (home Wi-Fi) profile only."
  } catch {
    Write-Host 'Firewall rule could not be added (run PowerShell as Administrator for -Firewall).'
    Write-Host 'Windows usually asks once when Python first listens; choose "Private networks".'
  }
}

$argsList = @('padremote_server.py', '--port', "$Port")
if ($NoBrowser) { $argsList += '--no-browser' }
if ($NoQr) { $argsList += '--no-qr' }
# v0.1.9: the old `$python[1..($python.Length - 1)]` range was `1..0` (reversed, not empty) when
# only `python` was found, so it passed $null + 'python' as arguments and Python exited with
# "can't open file ''". Select-Object -Skip 1 returns an empty list for a 1-element array.
$pyPrefix = @($python | Select-Object -Skip 1)

Write-Host "Starting PadRemote PC server on port $Port ..."
& $python[0] @($pyPrefix + $argsList)
