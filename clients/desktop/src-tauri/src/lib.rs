use serde::Serialize;
use tauri::{
  menu::{Menu, MenuItem},
  tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
  Manager, Runtime, WindowEvent,
};

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SystemInfo {
  hostname: String,
  os_version: String,
  agent_version: String,
}

#[derive(Serialize, serde::Deserialize, Clone)]
#[serde(rename_all = "camelCase")]
struct DiskSnapshot {
  name: String,
  // f64 avoids JS BigInt IPC issues with large u64 values.
  total_bytes: f64,
  used_bytes: f64,
  free_bytes: f64,
}

#[derive(Serialize, serde::Deserialize)]
#[serde(rename_all = "camelCase")]
struct MetricsSnapshot {
  cpu_percent: f64,
  ram_used_percent: f64,
  disk_used_percent: f64,
  network_send_mbps: f64,
  network_recv_mbps: f64,
  #[serde(skip_serializing_if = "Option::is_none")]
  battery_percent: Option<f64>,
  #[serde(skip_serializing_if = "Option::is_none")]
  battery_charging: Option<bool>,
  #[serde(default)]
  disks: Vec<DiskSnapshot>,
  #[serde(skip_serializing_if = "Option::is_none")]
  network_type: Option<String>,
  #[serde(skip_serializing_if = "Option::is_none")]
  wifi_ssid: Option<String>,
}

#[tauri::command]
fn read_boot_login() -> Option<BootLogin> {
  let path = std::env::var_os("LOCALAPPDATA")
    .map(std::path::PathBuf::from)
    .map(|p| p.join("DeskBridge").join("boot-login.json"))?;
  let raw = std::fs::read_to_string(path).ok()?;
  serde_json::from_str(&raw).ok()
}

#[derive(serde::Deserialize, Serialize)]
struct BootLogin {
  email: String,
  password: String,
}

#[tauri::command]
fn clear_boot_login() -> Result<(), String> {
  if let Some(path) = std::env::var_os("LOCALAPPDATA")
    .map(std::path::PathBuf::from)
    .map(|p| p.join("DeskBridge").join("boot-login.json"))
  {
    let _ = std::fs::remove_file(path);
  }
  Ok(())
}

#[derive(serde::Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct BootDevice {
  device_id: String,
  device_key: String,
  name: String,
  unattended_access_enabled: bool,
}

#[tauri::command]
fn read_boot_device() -> Option<BootDevice> {
  let path = std::env::var_os("LOCALAPPDATA")
    .map(std::path::PathBuf::from)
    .map(|p| p.join("DeskBridge").join("boot-device.json"))?;
  let raw = std::fs::read_to_string(path).ok()?;
  serde_json::from_str(&raw).ok()
}

#[tauri::command]
fn clear_boot_device() -> Result<(), String> {
  if let Some(path) = std::env::var_os("LOCALAPPDATA")
    .map(std::path::PathBuf::from)
    .map(|p| p.join("DeskBridge").join("boot-device.json"))
  {
    let _ = std::fs::remove_file(path);
  }
  Ok(())
}

#[tauri::command]
fn write_agent_debug(name: String, contents: String) -> Result<(), String> {
  let dir = std::env::var_os("LOCALAPPDATA")
    .map(std::path::PathBuf::from)
    .map(|p| p.join("DeskBridge"))
    .ok_or_else(|| "LOCALAPPDATA missing".to_string())?;
  std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
  let safe = name
    .chars()
    .map(|c| if matches!(c, '/' | '\\' | ':') { '_' } else { c })
    .collect::<String>();
  std::fs::write(dir.join(safe), contents).map_err(|e| e.to_string())
}

#[tauri::command]
fn get_system_info() -> SystemInfo {
  let hostname = hostname::get()
    .ok()
    .and_then(|v| v.into_string().ok())
    .unwrap_or_else(|| "Windows-PC".to_string());

  SystemInfo {
    hostname,
    os_version: std::env::consts::OS.to_string(),
    agent_version: env!("CARGO_PKG_VERSION").to_string(),
  }
}

#[tauri::command]
async fn lock_workstation() -> Result<(), String> {
  run_windows_command_async("rundll32.exe", &["user32.dll,LockWorkStation"]).await
}

#[tauri::command]
async fn shutdown_pc() -> Result<(), String> {
  run_windows_command_async("shutdown.exe", &["/s", "/t", "0"]).await
}

#[tauri::command]
async fn restart_pc() -> Result<(), String> {
  run_windows_command_async("shutdown.exe", &["/r", "/t", "0"]).await
}

#[tauri::command]
async fn sleep_pc() -> Result<(), String> {
  run_windows_command_async(
    "powershell.exe",
    &[
      "-NoProfile",
      "-WindowStyle",
      "Hidden",
      "-Command",
      "Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.Application]::SetSuspendState('Suspend',$false,$false) | Out-Null",
    ],
  )
  .await
}

#[tauri::command]
async fn hibernate_pc() -> Result<(), String> {
  run_windows_command_async("shutdown.exe", &["/h"]).await
}

/// Turn keyboard backlight on (HP Victus/OMEN). Silent — no UAC on phone taps.
/// Agent runs elevated (app.manifest); WMI works in-process without RunAs prompts.
#[tauri::command]
async fn keyboard_backlight_on() -> Result<(), String> {
  tauri::async_runtime::spawn_blocking(keyboard_backlight_on_inner)
    .await
    .map_err(|e| e.to_string())?
}

fn keyboard_backlight_on_inner() -> Result<(), String> {
  #[cfg(windows)]
  {
    // HP Victus 15-fb3xxx (8DD0): white / zoned backlight via BIOS mailbox 0x20009.
    // Must OFF→ON (not only set ON) or EC often leaves LEDs dark. Also paint zones white.
    // Never Start-Process -Verb RunAs (that caused PowerShell UAC on phone taps).
    let dir = std::env::var_os("LOCALAPPDATA")
      .map(std::path::PathBuf::from)
      .map(|p| p.join("DeskBridge"))
      .ok_or_else(|| "LOCALAPPDATA missing".to_string())?;
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let script = dir.join("keyboard-backlight-on.ps1");
    // OmenMon SetBacklight uses hpqBIOSInt0 (out size 0). Int4/Int128 "succeed" on
    // Victus 8DD0 but do not drive the white LEDs — Int0 is the call that lights them.
    let ps = r#"
$ErrorActionPreference = 'Stop'
$sign = [byte[]](0x53,0x45,0x43,0x55)
$bios = Get-CimInstance -ClassName 'hpqBIntM' -Namespace 'root\wmi'
function Invoke-HpBios([uint32]$Command, [uint32]$CommandType, [byte[]]$Payload, [string]$OutSize) {
  $props = @{
    Command = $Command
    CommandType = $CommandType
    Sign = $sign
    Size = [uint32]0
  }
  if ($null -ne $Payload) {
    $props.hpqBData = $Payload
    $props.Size = [uint32]$Payload.Length
  }
  $in = New-CimInstance -ClassName 'hpqBDataIn' -ClientOnly -Namespace 'root\wmi' -Property $props
  $r = Invoke-CimMethod -InputObject $bios -MethodName ("hpqBIOSInt" + $OutSize) -Arguments @{ InData = [CimInstance]$in }
  $rc = 0
  if ($null -ne $r.OutData -and $null -ne $r.OutData.rwReturnCode) { $rc = [int]$r.OutData.rwReturnCode }
  elseif ($null -ne $r.rwReturnCode) { $rc = [int]$r.rwReturnCode }
  if ($rc -ne 0) { throw ("HP BIOS rwReturnCode={0} cmd=0x{1:X} type=0x{2:X} out={3}" -f $rc, $Command, $CommandType, $OutSize) }
  return $r
}
function Set-HpBacklightByte([byte]$Value) {
  # OmenMon: write-only Send -> hpqBIOSInt0
  $null = Invoke-HpBios 0x20009 0x05 ([byte[]]($Value,0,0,0)) '0'
}
function Get-HpBacklightByte {
  # OmenMon: GetBacklight uses out size 4 (not 128)
  $r = Invoke-HpBios 0x20009 0x04 ([byte[]](0,0,0,0)) '4'
  return [byte]$r.OutData.Data[0]
}

$probe = ''
try {
  $sup = Invoke-HpBios 0x20009 0x01 ([byte[]](0,0,0,0)) '4'
  $probe += ('sup=0x{0:X2} ' -f $sup.OutData.Data[0])
} catch { $probe += "sup=err " }
try {
  $kt = Invoke-HpBios 0x20008 0x2B ([byte[]](0,0,0,0)) '4'
  $probe += ('type=0x{0:X2} ' -f $kt.OutData.Data[0])
} catch { $probe += "type=err " }

# 1) Paint all zones solid white FIRST. On this Victus the colour table was black
#    (count=3, RGB 000000) while the backlight byte already read 0xE4 — LEDs stay
#    dark until the zones are white. Colour write must use a real 128-byte buffer.
$colorNote = 'nocolor'
try {
  $table = Invoke-HpBios 0x20009 0x02 ([byte[]](0,0,0,0)) '128'
  $src = @($table.OutData.Data)
  $colors = New-Object byte[] 128
  $n = [Math]::Min(128, $src.Length)
  for ($i = 0; $i -lt $n; $i++) { $colors[$i] = [byte]$src[$i] }
  if ($colors[0] -eq 0) { $colors[0] = 3 }
  for ($z = 0; $z -lt 4; $z++) {
    $o = 25 + (3 * $z)
    $colors[$o] = 0xFF
    $colors[$o + 1] = 0xFF
    $colors[$o + 2] = 0xFF
  }
  # Try Int0 (OmenMon), then Int4 — both accepted on 8DD0; verify readback.
  try { $null = Invoke-HpBios 0x20009 0x03 $colors '0' } catch { $null = Invoke-HpBios 0x20009 0x03 $colors '4' }
  $check = Invoke-HpBios 0x20009 0x02 ([byte[]](0,0,0,0)) '128'
  $c0 = @($check.OutData.Data)[25]
  $colorNote = ('color=0x{0:X2}' -f [byte]$c0)
} catch { $colorNote = "color=err:$($_.Exception.Message)" }

# 2) Force hardware transition: OFF then ON (Victus often ignores a no-op ON).
Set-HpBacklightByte 0x64
Start-Sleep -Milliseconds 150
Set-HpBacklightByte 0xE4
Start-Sleep -Milliseconds 100
# Re-assert white after the OFF pulse (some BIOS clears the table on OFF).
try {
  $null = Invoke-HpBios 0x20009 0x03 $colors '0'
  Set-HpBacklightByte 0xE4
} catch {}

# 3) Hotkey fallback when Fn-lock maps F4 to backlight.
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class DeskBridgeKbLight {
  [DllImport("user32.dll")] static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);
  const uint KEYUP = 2;
  public static void Chord(byte[] downs) {
    foreach (byte vk in downs) keybd_event(vk, 0, 0, UIntPtr.Zero);
    for (int i = downs.Length - 1; i >= 0; i--) keybd_event(downs[i], 0, KEYUP, UIntPtr.Zero);
  }
}
'@
[DeskBridgeKbLight]::Chord([byte[]](0x73))       # F4 (Fn-lock)
Start-Sleep -Milliseconds 80
[DeskBridgeKbLight]::Chord([byte[]](0x11, 0x73)) # Ctrl+F4
Start-Sleep -Milliseconds 80
Set-HpBacklightByte 0xE4

$final = Get-HpBacklightByte
Write-Output ("HP_WMI_OK {0}{1} final=0x{2:X2}" -f $probe, $colorNote, $final)
"#;
    std::fs::write(&script, ps).map_err(|e| e.to_string())?;
    let script_str = script.to_string_lossy().to_string();
    let (stdout, stderr, ok) = hidden_command_full(
      "powershell.exe",
      &[
        "-NoProfile",
        "-WindowStyle",
        "Hidden",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        &script_str,
      ],
    )?;
    let out = String::from_utf8_lossy(&stdout).trim().to_string();
    let err = String::from_utf8_lossy(&stderr).trim().to_string();
    let _ = write_agent_debug(
      "keyboard-backlight.txt".into(),
      format!("wmi ok={ok} out={out} err={err}"),
    );
    if ok && out.contains("HP_WMI_OK") {
      return Ok(());
    }
    Err(if !err.is_empty() {
      format!(
        "Keyboard light failed: {err}. Quit DeskBridge, start it again, and click Yes on the Windows admin prompt."
      )
    } else {
      format!("Keyboard light failed: {out}")
    })
  }
  #[cfg(not(windows))]
  {
    Err("Keyboard backlight is Windows-only".into())
  }
}

#[derive(serde::Deserialize)]
#[serde(rename_all = "camelCase")]
struct InputEvent {
  action: String,
  #[serde(default)]
  button: Option<String>,
  #[serde(default)]
  x: Option<f64>,
  #[serde(default)]
  y: Option<f64>,
  #[serde(default)]
  key: Option<String>,
  #[serde(default)]
  delta_y: Option<i32>,
}

fn inject_input_inner(event: InputEvent) -> Result<(), String> {
  #[cfg(windows)]
  {
    use enigo::{
      Button, Coordinate, Direction, Enigo, Key, Keyboard, Mouse, Settings,
    };
    let action = event.action.to_lowercase();
    let (abs_x, abs_y) = resolve_screen_point(event.x.unwrap_or(0.0), event.y.unwrap_or(0.0));
    let mut enigo = Enigo::new(&Settings::default()).map_err(|e| e.to_string())?;
    match action.as_str() {
      "move" => enigo
        .move_mouse(abs_x, abs_y, Coordinate::Abs)
        .map_err(|e| e.to_string())?,
      "click" | "dblclick" => {
        let button = if event.button.as_deref() == Some("right") {
          Button::Right
        } else {
          Button::Left
        };
        enigo
          .move_mouse(abs_x, abs_y, Coordinate::Abs)
          .map_err(|e| e.to_string())?;
        let times = if action == "dblclick" { 2 } else { 1 };
        for _ in 0..times {
          enigo
            .button(button, Direction::Click)
            .map_err(|e| e.to_string())?;
        }
      }
      "scroll" => {
        let delta = event.delta_y.unwrap_or(-120);
        enigo
          .scroll(delta / 120, enigo::Axis::Vertical)
          .map_err(|e| e.to_string())?;
      }
      "key" => {
        let key = event.key.unwrap_or_default();
        if key.is_empty() {
          return Err("Missing key".into());
        }
        // Best-effort mapping for common keys; fall back to unicode text.
        match key.to_lowercase().as_str() {
          "enter" | "return" => enigo.key(Key::Return, Direction::Click).map_err(|e| e.to_string())?,
          "esc" | "escape" => enigo.key(Key::Escape, Direction::Click).map_err(|e| e.to_string())?,
          "tab" => enigo.key(Key::Tab, Direction::Click).map_err(|e| e.to_string())?,
          "backspace" => enigo.key(Key::Backspace, Direction::Click).map_err(|e| e.to_string())?,
          _ => enigo.text(&key).map_err(|e| e.to_string())?,
        }
      }
      _ => return Err(format!("Unsupported input action: {action}")),
    }
    Ok(())
  }
  #[cfg(not(windows))]
  {
    let _ = event;
    Err("Input injection is Windows-only".into())
  }
}

/// Injects authorized mouse/keyboard events via Enigo (fast native SendInput).
/// Runs off the UI thread so rapid remote taps cannot hang the agent window.
#[tauri::command]
async fn inject_input(event: InputEvent) -> Result<(), String> {
  tauri::async_runtime::spawn_blocking(move || inject_input_inner(event))
    .await
    .map_err(|e| e.to_string())?
}

#[derive(Serialize, Clone)]
#[serde(rename_all = "camelCase")]
struct ScreenFrame {
  jpeg_base64: String,
  width: u32,
  height: u32,
}

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Mutex, OnceLock};
use std::thread;
use std::time::Duration;

struct ScreenCaptureHub {
  latest: Mutex<Option<ScreenFrame>>,
  running: AtomicBool,
}

fn screen_hub() -> &'static ScreenCaptureHub {
  static HUB: OnceLock<ScreenCaptureHub> = OnceLock::new();
  HUB.get_or_init(|| ScreenCaptureHub {
    latest: Mutex::new(None),
    running: AtomicBool::new(false),
  })
}

fn encode_monitor_jpeg(max_width: u32, quality: u8) -> Result<ScreenFrame, String> {
  #[cfg(windows)]
  {
    use base64::Engine;
    use image::imageops::FilterType;
    use image::ExtendedColorType;

    let monitors = xcap::Monitor::all().map_err(|e| e.to_string())?;
    let monitor = monitors
      .into_iter()
      .next()
      .ok_or_else(|| "No monitor found".to_string())?;
    let rgba = monitor.capture_image().map_err(|e| e.to_string())?;
    let mut img = image::DynamicImage::ImageRgba8(rgba);
    if max_width > 0 && img.width() > max_width {
      let ratio = max_width as f32 / img.width() as f32;
      let height = ((img.height() as f32) * ratio).round().max(1.0) as u32;
      img = img.resize(max_width, height, FilterType::Triangle);
    }
    let rgb = img.to_rgb8();
    let mut buffer = Vec::new();
    let q = quality.clamp(35, 90);
    let mut encoder = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut buffer, q);
    encoder
      .encode(rgb.as_raw(), rgb.width(), rgb.height(), ExtendedColorType::Rgb8)
      .map_err(|e| e.to_string())?;
    Ok(ScreenFrame {
      jpeg_base64: base64::engine::general_purpose::STANDARD.encode(buffer),
      width: rgb.width(),
      height: rgb.height(),
    })
  }
  #[cfg(not(windows))]
  {
    let _ = (max_width, quality);
    Err("Screen capture is Windows-only".into())
  }
}

/// Starts a background capture loop so JS never blocks on DXGI capture.
#[tauri::command]
fn start_screen_capture(max_width: u32, quality: u8) -> Result<(), String> {
  let hub = screen_hub();
  if hub.running.swap(true, Ordering::SeqCst) {
    return Ok(());
  }
  // Do NOT capture on the caller thread — that freezes the WebView ("Not Responding").
  thread::spawn(move || {
    while screen_hub().running.load(Ordering::SeqCst) {
      match encode_monitor_jpeg(max_width, quality) {
        Ok(frame) => {
          if let Ok(mut guard) = screen_hub().latest.lock() {
            *guard = Some(frame);
          }
        }
        Err(_) => thread::sleep(Duration::from_millis(50)),
      }
      // ~15–20 fps target; capture itself usually dominates.
      thread::sleep(Duration::from_millis(40));
    }
  });
  Ok(())
}

#[tauri::command]
fn stop_screen_capture() -> Result<(), String> {
  screen_hub().running.store(false, Ordering::SeqCst);
  if let Ok(mut guard) = screen_hub().latest.lock() {
    *guard = None;
  }
  Ok(())
}

/// Instant read of the latest captured frame (no capture wait).
#[tauri::command]
fn take_screen_jpeg() -> Result<ScreenFrame, String> {
  screen_hub()
    .latest
    .lock()
    .map_err(|e| e.to_string())?
    .clone()
    .ok_or_else(|| "No screen frame yet".to_string())
}

/// One-shot capture (fallback). Prefer start_screen_capture + take_screen_jpeg.
#[tauri::command]
fn capture_screen_jpeg(max_width: u32, quality: u8) -> Result<ScreenFrame, String> {
  encode_monitor_jpeg(max_width, quality)
}

fn publish_device_metrics_inner(device_id: String, device_key: String) -> Result<String, String> {
  let json = collect_metrics_snapshot_json()?;
  let url = format!("http://127.0.0.1:8080/api/v1/devices/{device_id}/metrics");
  let resp = ureq::post(&url)
    .set("Content-Type", "application/json")
    .set("X-Device-Key", &device_key)
    .send_string(&json)
    .map_err(|e| e.to_string())?;
  if !(200..300).contains(&resp.status()) {
    return Err(format!("metrics HTTP {}", resp.status()));
  }
  if let Some(dir) = std::env::var_os("LOCALAPPDATA").map(std::path::PathBuf::from) {
    let dir = dir.join("DeskBridge");
    let _ = std::fs::create_dir_all(&dir);
    let _ = std::fs::write(
      dir.join("metrics-publish-ok.txt"),
      format!("native ok status={}", resp.status()),
    );
  }
  Ok(json)
}

/// Heavy PowerShell + HTTP — always run via spawn_blocking so the UI stays responsive.
#[tauri::command]
async fn publish_device_metrics(device_id: String, device_key: String) -> Result<String, String> {
  tauri::async_runtime::spawn_blocking(move || publish_device_metrics_inner(device_id, device_key))
    .await
    .map_err(|e| e.to_string())?
}

/// Returns metrics as a JSON string so large disk byte values never go through JS BigInt IPC.
#[tauri::command]
async fn get_metrics_snapshot() -> Result<String, String> {
  tauri::async_runtime::spawn_blocking(collect_metrics_snapshot_json)
    .await
    .map_err(|e| e.to_string())?
}

fn collect_metrics_snapshot_json() -> Result<String, String> {
  // Only one PowerShell metrics scrape at a time — overlapping scrapes freeze the agent.
  static METRICS_LOCK: Mutex<()> = Mutex::new(());
  let _guard = METRICS_LOCK
    .lock()
    .map_err(|_| "metrics lock poisoned".to_string())?;
  #[cfg(windows)]
  {
    let script = r#"
$ErrorActionPreference = 'SilentlyContinue'
$cpu = [math]::Round(((Get-CimInstance Win32_Processor | Measure-Object -Property LoadPercentage -Average).Average), 2)
$os = Get-CimInstance Win32_OperatingSystem
$ram = [math]::Round((($os.TotalVisibleMemorySize - $os.FreePhysicalMemory) / $os.TotalVisibleMemorySize) * 100, 2)
$disks = @(Get-CimInstance Win32_LogicalDisk -Filter "DriveType=3" | ForEach-Object {
  $total = [int64]($_.Size)
  $free = [int64]($_.FreeSpace)
  if ($total -le 0) { return }
  [ordered]@{
    name = [string]$_.DeviceID
    totalBytes = $total
    usedBytes = ($total - $free)
    freeBytes = $free
  }
})
$primary = $disks | Where-Object { $_.name -eq 'C:' } | Select-Object -First 1
if (-not $primary) { $primary = $disks | Select-Object -First 1 }
$diskPct = if ($primary -and $primary.totalBytes -gt 0) {
  [math]::Round(($primary.usedBytes / $primary.totalBytes) * 100, 2)
} else { 0 }
$batt = Get-CimInstance Win32_Battery | Select-Object -First 1
$batteryPercent = $null
$batteryCharging = $null
if ($batt) {
  $batteryPercent = [double]$batt.EstimatedChargeRemaining
  $batteryCharging = @(2,6,7,8,9) -contains [int]$batt.BatteryStatus
}
$wifiSsid = $null
$netsh = netsh wlan show interfaces 2>$null
if ($netsh) {
  foreach ($line in $netsh) {
    if ($line -match '^\s*SSID\s+:\s+(.+)$' -and $line -notmatch 'BSSID') {
      $wifiSsid = $Matches[1].Trim()
      if ($wifiSsid) { break }
    }
  }
}
$profile = Get-NetConnectionProfile | Select-Object -First 1
$networkType = if ($wifiSsid) { 'wifi' }
  elseif ($profile -and ($profile.InterfaceAlias -match 'Ethernet|eth|LAN')) { 'ethernet' }
  elseif ($profile) { 'other' }
  else { 'unknown' }
[ordered]@{
  cpuPercent = $cpu
  ramUsedPercent = $ram
  diskUsedPercent = $diskPct
  networkSendMbps = 0
  networkRecvMbps = 0
  batteryPercent = $batteryPercent
  batteryCharging = $batteryCharging
  disks = $disks
  networkType = $networkType
  wifiSsid = $wifiSsid
} | ConvertTo-Json -Compress -Depth 5
"#;
    // -File avoids PowerShell eating quotes when a large script is passed via -Command.
    let dir = std::env::temp_dir();
    let path = dir.join(format!("deskbridge-metrics-{}.ps1", std::process::id()));
    std::fs::write(&path, script.trim()).map_err(|e| e.to_string())?;
    let path_str = path.to_string_lossy().to_string();
    let (stdout, stderr, ok) = hidden_command_full(
      "powershell.exe",
      &["-NoProfile", "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass", "-File", &path_str],
    )?;
    let _ = std::fs::remove_file(&path);
    let text = String::from_utf8_lossy(&stdout);
    let json = text
      .lines()
      .map(str::trim)
      .filter(|l| l.starts_with('{'))
      .last()
      .unwrap_or("")
      .to_string();
    let debug_dir = std::env::var_os("LOCALAPPDATA")
      .map(std::path::PathBuf::from)
      .map(|p| p.join("DeskBridge"));
    if json.is_empty() {
      let err = format!(
        "metrics empty (ok={ok}): stderr={}",
        String::from_utf8_lossy(&stderr)
      );
      if let Some(dir) = &debug_dir {
        let _ = std::fs::create_dir_all(dir);
        let _ = std::fs::write(dir.join("metrics-error.txt"), &err);
      }
      return Err(err);
    }
    if let Err(e) = serde_json::from_str::<MetricsSnapshot>(&json) {
      let err = format!(
        "metrics parse: {e}; raw={json}; stderr={}",
        String::from_utf8_lossy(&stderr)
      );
      if let Some(dir) = &debug_dir {
        let _ = std::fs::create_dir_all(dir);
        let _ = std::fs::write(dir.join("metrics-error.txt"), &err);
      }
      return Err(err);
    }
    if let Some(dir) = &debug_dir {
      let _ = std::fs::create_dir_all(dir);
      let _ = std::fs::write(dir.join("metrics-last.json"), &json);
      let _ = std::fs::remove_file(dir.join("metrics-error.txt"));
      let _ = std::fs::write(
        dir.join("metrics-invoke-ok.txt"),
        format!("returned_json_len={}", json.len()),
      );
    }
    Ok(json)
  }
  #[cfg(not(windows))]
  {
    Ok(
      serde_json::to_string(&MetricsSnapshot {
        cpu_percent: 0.0,
        ram_used_percent: 0.0,
        disk_used_percent: 0.0,
        network_send_mbps: 0.0,
        network_recv_mbps: 0.0,
        battery_percent: None,
        battery_charging: None,
        disks: vec![],
        network_type: None,
        wifi_ssid: None,
      })
      .unwrap_or_else(|_| "{}".into()),
    )
  }
}

#[cfg(windows)]
fn resolve_screen_point(x: f64, y: f64) -> (i32, i32) {
  // Normalized fractions from the phone viewer (0..1) map to primary screen pixels.
  if (0.0..=1.0).contains(&x) && (0.0..=1.0).contains(&y) {
    let (w, h) = primary_screen_size();
    (
      (x * w as f64).round() as i32,
      (y * h as f64).round() as i32,
    )
  } else {
    (x.round() as i32, y.round() as i32)
  }
}

#[cfg(windows)]
fn primary_screen_size() -> (i32, i32) {
  #[link(name = "user32")]
  unsafe extern "system" {
    fn GetSystemMetrics(n_index: i32) -> i32;
  }
  const SM_CXSCREEN: i32 = 0;
  const SM_CYSCREEN: i32 = 1;
  unsafe {
    let w = GetSystemMetrics(SM_CXSCREEN);
    let h = GetSystemMetrics(SM_CYSCREEN);
    if w > 0 && h > 0 {
      (w, h)
    } else {
      (1920, 1080)
    }
  }
}

fn run_windows_command(program: &str, args: &[&str]) -> Result<(), String> {
  #[cfg(windows)]
  {
    hidden_command(program, args).map(|_| ())
  }
  #[cfg(not(windows))]
  {
    let _ = (program, args);
    Err("Windows-only command".into())
  }
}

async fn run_windows_command_async(program: &str, args: &[&str]) -> Result<(), String> {
  let program = program.to_string();
  let args: Vec<String> = args.iter().map(|s| (*s).to_string()).collect();
  tauri::async_runtime::spawn_blocking(move || {
    let borrowed: Vec<&str> = args.iter().map(|s| s.as_str()).collect();
    run_windows_command(&program, &borrowed)
  })
  .await
  .map_err(|e| e.to_string())?
}

#[cfg(windows)]
fn hidden_command(program: &str, args: &[&str]) -> Result<Vec<u8>, String> {
  let (stdout, stderr, ok) = hidden_command_full(program, args)?;
  if ok {
    Ok(stdout)
  } else {
    Err(String::from_utf8_lossy(&stderr).to_string())
  }
}

#[cfg(windows)]
fn hidden_command_full(program: &str, args: &[&str]) -> Result<(Vec<u8>, Vec<u8>, bool), String> {
  use std::os::windows::process::CommandExt;
  const CREATE_NO_WINDOW: u32 = 0x0800_0000;
  let output = std::process::Command::new(program)
    .args(args)
    .creation_flags(CREATE_NO_WINDOW)
    .output()
    .map_err(|e| e.to_string())?;
  Ok((output.stdout, output.stderr, output.status.success()))
}

fn build_tray<R: Runtime>(app: &tauri::AppHandle<R>) -> tauri::Result<()> {
  let show_i = MenuItem::with_id(app, "show", "Show DeskBridge", true, None::<&str>)?;
  let quit_i = MenuItem::with_id(app, "quit", "Quit", true, None::<&str>)?;
  let menu = Menu::with_items(app, &[&show_i, &quit_i])?;

  let _tray = TrayIconBuilder::new()
    .icon(app.default_window_icon().unwrap().clone())
    .menu(&menu)
    .tooltip("DeskBridge Agent")
    .on_menu_event(|app, event| match event.id.as_ref() {
      "quit" => {
        let _ = call_audio::stop_call_audio();
        app.exit(0);
      }
      "show" => {
        if let Some(window) = app.get_webview_window("main") {
          let _ = window.show();
          let _ = window.set_focus();
        }
      }
      _ => {}
    })
    .on_tray_icon_event(|tray, event| {
      if let TrayIconEvent::Click {
        button: MouseButton::Left,
        button_state: MouseButtonState::Up,
        ..
      } = event
      {
        let app = tray.app_handle();
        if let Some(window) = app.get_webview_window("main") {
          let _ = window.show();
          let _ = window.set_focus();
        }
      }
    })
    .build(app)?;

  Ok(())
}

mod call_audio;
mod call_supervisor;

#[tauri::command]
fn start_call_audio(session_id: String, access_token: String, api_base: String) -> Result<(), String> {
  call_audio::start_call_audio(session_id, access_token, api_base)
}

#[tauri::command]
fn stop_call_audio() -> Result<(), String> {
  call_audio::stop_call_audio()
}

#[tauri::command]
fn persist_agent_runtime(
  access_token: String,
  refresh_token: String,
  device_id: String,
  device_key: String,
  api_base: String,
) -> Result<(), String> {
  call_supervisor::persist_runtime(call_supervisor::AgentRuntime {
    access_token,
    refresh_token,
    device_id,
    device_key,
    api_base,
  })
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
  use tauri::webview::{PermissionKind, PermissionResponse};

  tauri::Builder::default()
    .plugin(tauri_plugin_log::Builder::default().level(log::LevelFilter::Info).build())
    // Unattended Call / camera: never leave getUserMedia hanging on a WebView prompt.
    .on_permission_request(|_webview, kind| match kind {
      PermissionKind::Microphone | PermissionKind::Camera => PermissionResponse::Allow,
      _ => PermissionResponse::Default,
    })
    .invoke_handler(tauri::generate_handler![
      get_system_info,
      read_boot_login,
      clear_boot_login,
      read_boot_device,
      clear_boot_device,
      write_agent_debug,
      lock_workstation,
      shutdown_pc,
      restart_pc,
      sleep_pc,
      hibernate_pc,
      keyboard_backlight_on,
      get_metrics_snapshot,
      publish_device_metrics,
      inject_input,
      capture_screen_jpeg,
      start_screen_capture,
      stop_screen_capture,
      take_screen_jpeg,
      start_call_audio,
      stop_call_audio,
      persist_agent_runtime
    ])
    .setup(|app| {
      build_tray(app.handle())?;
      // Closing the X must NOT quit the agent — hide to tray so Call audio keeps running.
      if let Some(window) = app.get_webview_window("main") {
        let window_hide = window.clone();
        window.on_window_event(move |event| {
          if let WindowEvent::CloseRequested { api, .. } = event {
            api.prevent_close();
            let _ = window_hide.hide();
          }
        });
      }
      call_supervisor::start_supervisor();
      Ok(())
    })
    .run(tauri::generate_context!())
    .expect("error while building tauri application");
}
