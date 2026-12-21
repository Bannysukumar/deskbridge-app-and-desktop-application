//! Background Call supervisor — keeps PC-mic streaming even when the UI window is hidden/closed.
//! Reads auth/device from LOCALAPPDATA\\DeskBridge\\agent-runtime.json (written by the frontend).

use crate::call_audio;
use once_cell::sync::Lazy;
use serde::{Deserialize, Serialize};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Mutex;
use std::thread;
use std::time::Duration;

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct AgentRuntime {
  pub access_token: String,
  pub refresh_token: String,
  pub device_id: String,
  pub device_key: String,
  pub api_base: String,
}

static SUPERVISOR_STARTED: AtomicBool = AtomicBool::new(false);
static CURRENT_CALL: Lazy<Mutex<Option<String>>> = Lazy::new(|| Mutex::new(None));

fn runtime_path() -> Option<std::path::PathBuf> {
  std::env::var_os("LOCALAPPDATA").map(|p| {
    std::path::PathBuf::from(p)
      .join("DeskBridge")
      .join("agent-runtime.json")
  })
}

pub fn persist_runtime(runtime: AgentRuntime) -> Result<(), String> {
  let path = runtime_path().ok_or_else(|| "LOCALAPPDATA missing".to_string())?;
  if let Some(parent) = path.parent() {
    std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
  }
  let raw = serde_json::to_string_pretty(&runtime).map_err(|e| e.to_string())?;
  std::fs::write(&path, raw).map_err(|e| e.to_string())?;
  Ok(())
}

fn load_runtime() -> Option<AgentRuntime> {
  let path = runtime_path()?;
  let raw = std::fs::read_to_string(path).ok()?;
  serde_json::from_str(&raw).ok()
}

fn write_debug(name: &str, contents: &str) {
  if let Some(dir) = std::env::var_os("LOCALAPPDATA").map(std::path::PathBuf::from) {
    let path = dir.join("DeskBridge").join(name);
    let _ = std::fs::create_dir_all(path.parent().unwrap_or(std::path::Path::new(".")));
    let _ = std::fs::write(
      path,
      format!(
        "{}\n{}",
        std::time::SystemTime::now()
          .duration_since(std::time::UNIX_EPOCH)
          .map(|d| d.as_millis())
          .unwrap_or(0),
        contents
      ),
    );
  }
}

pub fn start_supervisor() {
  if SUPERVISOR_STARTED.swap(true, Ordering::SeqCst) {
    return;
  }
  thread::Builder::new()
    .name("deskbridge-call-supervisor".into())
    .spawn(|| supervisor_loop())
    .ok();
  write_debug("call-supervisor.txt", "supervisor started");
}

fn supervisor_loop() {
  let mut consecutive_auth_fail = 0u32;
  loop {
    thread::sleep(Duration::from_millis(900));
    let Some(mut runtime) = load_runtime() else {
      continue;
    };
    if runtime.access_token.is_empty() || runtime.device_id.is_empty() || runtime.api_base.is_empty()
    {
      continue;
    }

    match list_call_sessions(&runtime) {
      Ok(target) => {
        consecutive_auth_fail = 0;
        let mut current = CURRENT_CALL.lock().unwrap_or_else(|e| e.into_inner());
        match (target, current.as_ref()) {
          (Some(id), Some(cur)) if id == *cur => {
            // already live
          }
          (Some(id), _) => {
            let _ = call_audio::stop_call_audio();
            match call_audio::start_call_audio(
              id.clone(),
              runtime.access_token.clone(),
              runtime.api_base.clone(),
            ) {
              Ok(()) => {
                *current = Some(id.clone());
                write_debug(
                  "call-supervisor.txt",
                  &format!("started call audio for {id} (window may be hidden)"),
                );
              }
              Err(e) => {
                *current = None;
                write_debug("call-supervisor-error.txt", &format!("start failed: {e}"));
              }
            }
          }
          (None, Some(_)) => {
            let _ = call_audio::stop_call_audio();
            *current = None;
            write_debug("call-supervisor.txt", "no call session — stopped audio");
          }
          (None, None) => {}
        }
      }
      Err(err) => {
        if err.contains("401") || err.contains("403") || err.to_lowercase().contains("unauthorized")
        {
          consecutive_auth_fail += 1;
          if consecutive_auth_fail >= 2 {
            if let Some(next) = refresh_token(&runtime) {
              runtime.access_token = next.access_token;
              runtime.refresh_token = next.refresh_token;
              let _ = persist_runtime(runtime);
              consecutive_auth_fail = 0;
              write_debug("call-supervisor.txt", "refreshed access token");
            }
          }
        } else {
          write_debug("call-supervisor-error.txt", &err);
        }
      }
    }
  }
}

#[derive(Deserialize)]
struct SessionDto {
  id: String,
  #[serde(rename = "deviceId")]
  device_id: Option<String>,
  status: Option<String>,
  #[serde(rename = "microphoneAuthorized")]
  microphone_authorized: Option<bool>,
  #[serde(rename = "screenAuthorized")]
  screen_authorized: Option<bool>,
  #[serde(rename = "createdAt")]
  created_at: Option<String>,
}

#[derive(Deserialize)]
struct AuthResponse {
  #[serde(rename = "accessToken")]
  access_token: String,
  #[serde(rename = "refreshToken")]
  refresh_token: String,
}

fn list_call_sessions(runtime: &AgentRuntime) -> Result<Option<String>, String> {
  let base = runtime.api_base.trim_end_matches('/');
  let url = format!("{base}/sessions");
  let resp = ureq::get(&url)
    .set("Authorization", &format!("Bearer {}", runtime.access_token))
    .set("Accept", "application/json")
    .timeout(Duration::from_secs(3))
    .call()
    .map_err(|e| e.to_string())?;
  if resp.status() == 401 || resp.status() == 403 {
    return Err(format!("unauthorized {}", resp.status()));
  }
  if !(200..300).contains(&resp.status()) {
    return Err(format!("sessions HTTP {}", resp.status()));
  }
  let sessions: Vec<SessionDto> = resp.into_json().map_err(|e| e.to_string())?;
  let mut audio: Vec<&SessionDto> = sessions
    .iter()
    .filter(|s| {
      let status = s.status.as_deref().unwrap_or("");
      (status == "APPROVED" || status == "ACTIVE")
        && s.device_id.as_deref() == Some(runtime.device_id.as_str())
        && s.microphone_authorized.unwrap_or(false)
        && !s.screen_authorized.unwrap_or(false)
    })
    .collect();
  audio.sort_by(|a, b| {
    b.created_at
      .as_deref()
      .unwrap_or(b.id.as_str())
      .cmp(a.created_at.as_deref().unwrap_or(a.id.as_str()))
  });
  Ok(audio.first().map(|s| s.id.clone()))
}

fn refresh_token(runtime: &AgentRuntime) -> Option<AuthResponse> {
  if runtime.refresh_token.is_empty() {
    return None;
  }
  let base = runtime.api_base.trim_end_matches('/');
  let url = format!("{base}/auth/refresh");
  let body = serde_json::json!({ "refreshToken": runtime.refresh_token });
  let resp = ureq::post(&url)
    .set("Content-Type", "application/json")
    .timeout(Duration::from_secs(5))
    .send_json(body)
    .ok()?;
  if !(200..300).contains(&resp.status()) {
    return None;
  }
  resp.into_json().ok()
}
