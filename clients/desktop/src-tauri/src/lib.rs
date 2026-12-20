use serde::Serialize;
use tauri::{
  menu::{Menu, MenuItem},
  tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
  Manager, Runtime,
};

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SystemInfo {
  hostname: String,
  os_version: String,
  agent_version: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct MetricsSnapshot {
  cpu_percent: f64,
  ram_used_percent: f64,
  disk_used_percent: f64,
  network_send_mbps: f64,
  network_recv_mbps: f64,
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
fn lock_workstation() -> Result<(), String> {
  run_windows_command("rundll32.exe", &["user32.dll,LockWorkStation"])
}

#[tauri::command]
fn shutdown_pc() -> Result<(), String> {
  run_windows_command("shutdown.exe", &["/s", "/t", "0"])
}

#[tauri::command]
fn restart_pc() -> Result<(), String> {
  run_windows_command("shutdown.exe", &["/r", "/t", "0"])
}

#[tauri::command]
fn sleep_pc() -> Result<(), String> {
  run_windows_command(
    "powershell.exe",
    &[
      "-NoProfile",
      "-WindowStyle",
      "Hidden",
      "-Command",
      "Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.Application]::SetSuspendState('Suspend',$false,$false) | Out-Null",
    ],
  )
}

#[tauri::command]
fn hibernate_pc() -> Result<(), String> {
  run_windows_command("shutdown.exe", &["/h"])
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

/// Injects authorized mouse/keyboard events via documented Win32 SendInput.
/// x/y may be absolute pixels or normalized 0..1 fractions of the primary screen.
#[tauri::command]
fn inject_input(event: InputEvent) -> Result<(), String> {
  #[cfg(windows)]
  {
    let action = event.action.to_lowercase();
    let (abs_x, abs_y) = resolve_screen_point(event.x.unwrap_or(0.0), event.y.unwrap_or(0.0));
    let script = match action.as_str() {
      "move" => {
        format!(
          r#"Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class DeskBridgeInput {{ [DllImport(\"user32.dll\")] public static extern bool SetCursorPos(int X, int Y); }}'; [DeskBridgeInput]::SetCursorPos({abs_x},{abs_y}) | Out-Null"#
        )
      }
      "click" | "dblclick" => {
        let right = event.button.as_deref() == Some("right");
        let down = if right { 0x0008 } else { 0x0002 };
        let up = if right { 0x0010 } else { 0x0004 };
        let twice = if action == "dblclick" { 2 } else { 1 };
        format!(
          r#"Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class DeskBridgeInput {{ [DllImport(\"user32.dll\")] public static extern bool SetCursorPos(int X, int Y); [DllImport(\"user32.dll\")] public static extern void mouse_event(int dwFlags, int dx, int dy, int dwData, int dwExtraInfo); }}'; [DeskBridgeInput]::SetCursorPos({abs_x},{abs_y}) | Out-Null; 1..{twice} | ForEach-Object {{ [DeskBridgeInput]::mouse_event({down},0,0,0,0); [DeskBridgeInput]::mouse_event({up},0,0,0,0) }}"#
        )
      }
      "scroll" => {
        let delta = event.delta_y.unwrap_or(-120);
        format!(
          r#"Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class DeskBridgeInput {{ [DllImport(\"user32.dll\")] public static extern void mouse_event(int dwFlags, int dx, int dy, int dwData, int dwExtraInfo); }}'; [DeskBridgeInput]::mouse_event(0x0800,0,0,{delta},0)"#
        )
      }
      "key" => {
        let key = event.key.unwrap_or_default().replace('\'', "");
        if key.is_empty() {
          return Err("Missing key".into());
        }
        format!(
          r#"Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.SendKeys]::SendWait('{key}')"#
        )
      }
      _ => return Err(format!("Unsupported input action: {action}")),
    };
    run_windows_command(
      "powershell.exe",
      &["-NoProfile", "-WindowStyle", "Hidden", "-Command", &script],
    )
  }
  #[cfg(not(windows))]
  {
    let _ = event;
    Err("Input injection is Windows-only".into())
  }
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
  // Warm the first frame before returning when possible.
  if let Ok(frame) = encode_monitor_jpeg(max_width, quality) {
    if let Ok(mut guard) = hub.latest.lock() {
      *guard = Some(frame);
    }
  }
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

#[tauri::command]
fn get_metrics_snapshot() -> Result<MetricsSnapshot, String> {
  #[cfg(windows)]
  {
    let script = r#"
$cpu = (Get-CimInstance Win32_Processor | Measure-Object -Property LoadPercentage -Average).Average
$os = Get-CimInstance Win32_OperatingSystem
$ram = [math]::Round((($os.TotalVisibleMemorySize - $os.FreePhysicalMemory) / $os.TotalVisibleMemorySize) * 100, 2)
$disk = (Get-CimInstance Win32_LogicalDisk -Filter "DeviceID='C:'")
$diskPct = if ($disk.Size -gt 0) { [math]::Round((($disk.Size - $disk.FreeSpace) / $disk.Size) * 100, 2) } else { 0 }
Write-Output "$cpu|$ram|$diskPct|0|0"
"#;
    let output = hidden_command("powershell.exe", &["-NoProfile", "-WindowStyle", "Hidden", "-Command", script])?;
    let text = String::from_utf8_lossy(&output);
    let line = text.lines().last().unwrap_or("0|0|0|0|0");
    let parts: Vec<&str> = line.trim().split('|').collect();
    Ok(MetricsSnapshot {
      cpu_percent: parts.first().and_then(|v| v.parse().ok()).unwrap_or(0.0),
      ram_used_percent: parts.get(1).and_then(|v| v.parse().ok()).unwrap_or(0.0),
      disk_used_percent: parts.get(2).and_then(|v| v.parse().ok()).unwrap_or(0.0),
      network_send_mbps: parts.get(3).and_then(|v| v.parse().ok()).unwrap_or(0.0),
      network_recv_mbps: parts.get(4).and_then(|v| v.parse().ok()).unwrap_or(0.0),
    })
  }
  #[cfg(not(windows))]
  {
    Ok(MetricsSnapshot {
      cpu_percent: 0.0,
      ram_used_percent: 0.0,
      disk_used_percent: 0.0,
      network_send_mbps: 0.0,
      network_recv_mbps: 0.0,
    })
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
  use std::os::windows::process::CommandExt;
  const CREATE_NO_WINDOW: u32 = 0x0800_0000;
  let output = std::process::Command::new("powershell.exe")
    .args([
      "-NoProfile",
      "-WindowStyle",
      "Hidden",
      "-Command",
      "Add-Type -AssemblyName System.Windows.Forms; Write-Output \"$([System.Windows.Forms.Screen]::PrimaryScreen.Bounds.Width)|$([System.Windows.Forms.Screen]::PrimaryScreen.Bounds.Height)\"",
    ])
    .creation_flags(CREATE_NO_WINDOW)
    .output();
  if let Ok(out) = output {
    let text = String::from_utf8_lossy(&out.stdout);
    let line = text.lines().last().unwrap_or("1920|1080");
    let parts: Vec<&str> = line.trim().split('|').collect();
    let w = parts.first().and_then(|v| v.parse().ok()).unwrap_or(1920);
    let h = parts.get(1).and_then(|v| v.parse().ok()).unwrap_or(1080);
    return (w, h);
  }
  (1920, 1080)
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

#[cfg(windows)]
fn hidden_command(program: &str, args: &[&str]) -> Result<Vec<u8>, String> {
  use std::os::windows::process::CommandExt;
  const CREATE_NO_WINDOW: u32 = 0x0800_0000;
  let output = std::process::Command::new(program)
    .args(args)
    .creation_flags(CREATE_NO_WINDOW)
    .output()
    .map_err(|e| e.to_string())?;
  if output.status.success() {
    Ok(output.stdout)
  } else {
    Err(String::from_utf8_lossy(&output.stderr).to_string())
  }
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
      "quit" => app.exit(0),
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

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
  tauri::Builder::default()
    .plugin(tauri_plugin_log::Builder::default().level(log::LevelFilter::Info).build())
    .invoke_handler(tauri::generate_handler![
      get_system_info,
      lock_workstation,
      shutdown_pc,
      restart_pc,
      sleep_pc,
      hibernate_pc,
      get_metrics_snapshot,
      inject_input,
      capture_screen_jpeg,
      start_screen_capture,
      stop_screen_capture,
      take_screen_jpeg
    ])
    .setup(|app| {
      build_tray(app.handle())?;
      Ok(())
    })
    .run(tauri::generate_context!())
    .expect("error while building tauri application");
}
