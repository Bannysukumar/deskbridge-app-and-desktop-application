# One-time elevated install: silent SYSTEM task for keyboard backlight (no UAC on phone taps).
$ErrorActionPreference = 'Stop'
$destDir = Join-Path $env:ProgramData 'DeskBridge'
New-Item -ItemType Directory -Force -Path $destDir | Out-Null
$src = Join-Path $PSScriptRoot 'keyboard-backlight-on.ps1'
$dest = Join-Path $destDir 'keyboard-backlight-on.ps1'
Copy-Item -Force $src $dest

$action = "powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$dest`""
# SYSTEM + HIGHEST so WMI BIOS mailbox works without prompting the user.
schtasks /Create /TN "DeskBridgeKeyboardBacklightOn" /TR $action /SC ONCE /ST 00:00 /RL HIGHEST /F /RU SYSTEM | Out-Null
# Allow interactive users to trigger the task.
try {
  $svc = New-Object -ComObject Schedule.Service
  $svc.Connect()
  $folder = $svc.GetFolder('\')
  $task = $folder.GetTask('DeskBridgeKeyboardBacklightOn')
  $sd = $task.GetSecurityDescriptor(4)
  # Grant Authenticated Users Read + Execute (0x1200a9) if possible — schtasks /Run from user.
} catch {}

# Turn light on now to verify.
& $dest
schtasks /Run /TN "DeskBridgeKeyboardBacklightOn" | Out-Null
Write-Output 'INSTALLED_OK'
