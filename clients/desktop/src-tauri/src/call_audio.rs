//! Native Call-mode audio bridge (WASAPI via cpal).
//! Capture never blocks on HTTP — a dedicated uploader drains a bounded queue.

use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use cpal::{SampleFormat, StreamConfig};
use once_cell::sync::Lazy;
use std::collections::VecDeque;
use std::io::Read;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;

const TARGET_RATE: u32 = 16_000;
const CHANNELS: u16 = 1;
/// ~40ms mono @ 16kHz.
const CHUNK_SAMPLES: usize = (TARGET_RATE as usize * 40) / 1000;
/// Keep ~240ms pending upload (drop oldest if network stalls).
const MAX_UPLOAD_CHUNKS: usize = 6;
/// Merge ~120ms per HTTP POST so phone→PC / PC→phone do not stall on tiny requests.
const UPLOAD_BATCH_CHUNKS: usize = 3;
/// Playback jitter for phone→PC (~450ms @ 16k before upsample).
const MAX_PLAY_SAMPLES_16K: usize = (TARGET_RATE as usize * 450) / 1000;

struct CallHandle {
  stop: Arc<AtomicBool>,
}

static ACTIVE: Lazy<Mutex<Option<CallHandle>>> = Lazy::new(|| Mutex::new(None));

pub fn start_call_audio(session_id: String, access_token: String, api_base: String) -> Result<(), String> {
  let mut guard = ACTIVE.lock().map_err(|e| e.to_string())?;
  if let Some(existing) = guard.as_ref() {
    if !existing.stop.load(Ordering::SeqCst) {
      return Ok(());
    }
  }
  stop_locked(&mut guard);

  let stop = Arc::new(AtomicBool::new(false));
  let stop_cap = Arc::clone(&stop);
  let stop_up = Arc::clone(&stop);
  let stop_play = Arc::clone(&stop);
  let api_base = api_base.trim_end_matches('/').to_string();

  let upload_q: Arc<Mutex<VecDeque<Vec<u8>>>> = Arc::new(Mutex::new(VecDeque::new()));
  let upload_cap = Arc::clone(&upload_q);
  let upload_worker = Arc::clone(&upload_q);
  let play_queue: Arc<Mutex<VecDeque<i16>>> = Arc::new(Mutex::new(VecDeque::new()));
  let last_phone_seq = Arc::new(AtomicU64::new(0));

  let session_up = session_id.clone();
  let token_up = access_token.clone();
  let api_up = api_base.clone();
  let session_play = session_id;
  let token_play = access_token;
  let api_play = api_base;

  thread::Builder::new()
    .name("deskbridge-pc-mic".into())
    .spawn(move || capture_loop(stop_cap, upload_cap))
    .map_err(|e| e.to_string())?;

  thread::Builder::new()
    .name("deskbridge-audio-up".into())
    .spawn(move || upload_loop(stop_up, session_up, token_up, api_up, upload_worker))
    .map_err(|e| e.to_string())?;

  thread::Builder::new()
    .name("deskbridge-phone-play".into())
    .spawn(move || {
      playback_loop(
        stop_play,
        session_play,
        token_play,
        api_play,
        play_queue,
        last_phone_seq,
      )
    })
    .map_err(|e| e.to_string())?;

  *guard = Some(CallHandle { stop });
  write_debug("call-audio.txt", "started native call audio (queued upload)");
  Ok(())
}

pub fn stop_call_audio() -> Result<(), String> {
  let mut guard = ACTIVE.lock().map_err(|e| e.to_string())?;
  stop_locked(&mut guard);
  write_debug("call-audio.txt", "stopped native call audio");
  Ok(())
}

fn stop_locked(guard: &mut Option<CallHandle>) {
  if let Some(handle) = guard.take() {
    handle.stop.store(true, Ordering::SeqCst);
  }
}

fn write_debug(name: &str, contents: &str) {
  if let Some(dir) = std::env::var_os("LOCALAPPDATA").map(std::path::PathBuf::from) {
    let path = dir.join("DeskBridge").join(name);
    let _ = std::fs::create_dir_all(path.parent().unwrap_or(std::path::Path::new(".")));
    let _ = std::fs::write(path, format!("{}\n{}", chrono_now(), contents));
  }
}

fn chrono_now() -> String {
  use std::time::{SystemTime, UNIX_EPOCH};
  let ms = SystemTime::now()
    .duration_since(UNIX_EPOCH)
    .map(|d| d.as_millis())
    .unwrap_or(0);
  format!("{ms}")
}

fn capture_loop(stop: Arc<AtomicBool>, upload_q: Arc<Mutex<VecDeque<Vec<u8>>>>) {
  let host = cpal::default_host();
  let device = match host.default_input_device() {
    Some(d) => d,
    None => {
      write_debug("call-audio-error.txt", "no default input device");
      return;
    }
  };
  let device_name = device.name().unwrap_or_else(|_| "unknown-mic".into());
  let supported = match device.default_input_config() {
    Ok(c) => c,
    Err(e) => {
      write_debug("call-audio-error.txt", &format!("input config: {e}"));
      return;
    }
  };
  let sample_rate = supported.sample_rate().0;
  let channels = supported.channels().max(1);
  let config: StreamConfig = supported.clone().into();
  let pending: Arc<Mutex<Vec<i16>>> = Arc::new(Mutex::new(Vec::new()));
  let pending_cb = Arc::clone(&pending);
  let err_fn = |e| write_debug("call-audio-error.txt", &format!("input stream: {e}"));

  let stream = match supported.sample_format() {
    SampleFormat::F32 => device.build_input_stream(
      &config,
      move |data: &[f32], _| {
        if let Ok(mut buf) = pending_cb.lock() {
          push_downmix_f32(data, channels, &mut buf);
        }
      },
      err_fn,
      None,
    ),
    SampleFormat::I16 => device.build_input_stream(
      &config,
      move |data: &[i16], _| {
        if let Ok(mut buf) = pending_cb.lock() {
          push_downmix_i16(data, channels, &mut buf);
        }
      },
      err_fn,
      None,
    ),
    SampleFormat::U16 => device.build_input_stream(
      &config,
      move |data: &[u16], _| {
        if let Ok(mut buf) = pending_cb.lock() {
          for frame in data.chunks(channels as usize) {
            let s = frame.first().copied().unwrap_or(u16::MAX / 2);
            buf.push((s as i32 - 32768) as i16);
          }
        }
      },
      err_fn,
      None,
    ),
    other => {
      write_debug("call-audio-error.txt", &format!("unsupported input format {other:?}"));
      return;
    }
  };

  let stream = match stream {
    Ok(s) => s,
    Err(e) => {
      write_debug("call-audio-error.txt", &format!("build input: {e}"));
      return;
    }
  };
  if let Err(e) = stream.play() {
    write_debug("call-audio-error.txt", &format!("play input: {e}"));
    return;
  }

  let mut resample_state = Resampler::new(sample_rate, TARGET_RATE);
  let mut enhancer = AmbientEnhancer::new(TARGET_RATE);
  let mut out_buf: Vec<i16> = Vec::new();
  let mut log_every = 0u32;
  write_debug(
    "call-audio.txt",
    &format!(
      "capture ok mic=\"{device_name}\" rate={sample_rate} ch={channels} chunk={CHUNK_SAMPLES} ambient+denoise on"
    ),
  );

  while !stop.load(Ordering::SeqCst) {
    let raw = {
      let mut pending_guard = match pending.lock() {
        Ok(g) => g,
        Err(_) => break,
      };
      std::mem::take(&mut *pending_guard)
    };
    if !raw.is_empty() {
      let resampled = resample_state.process(&raw);
      out_buf.extend(resampled);
      while out_buf.len() >= CHUNK_SAMPLES {
        let mut chunk: Vec<i16> = out_buf.drain(..CHUNK_SAMPLES).collect();
        let rms = enhancer.process_chunk(&mut chunk);
        log_every += 1;
        if log_every % 25 == 1 {
          write_debug(
            "call-audio-level.txt",
            &format!("rms={rms:.0} gain={:.2} noise={:.0}", enhancer.gain, enhancer.noise_rms),
          );
        }
        let bytes = i16_slice_to_bytes(&chunk);
        if let Ok(mut q) = upload_q.lock() {
          while q.len() >= MAX_UPLOAD_CHUNKS {
            q.pop_front();
          }
          q.push_back(bytes);
        }
      }
    } else {
      thread::sleep(Duration::from_millis(5));
    }
  }
  drop(stream);
}

fn upload_loop(
  stop: Arc<AtomicBool>,
  session_id: String,
  token: String,
  api_base: String,
  upload_q: Arc<Mutex<VecDeque<Vec<u8>>>>,
) {
  while !stop.load(Ordering::SeqCst) {
    let batched = {
      let mut q = match upload_q.lock() {
        Ok(g) => g,
        Err(_) => break,
      };
      if q.is_empty() {
        None
      } else {
        let mut parts = Vec::new();
        let mut total = 0usize;
        while parts.len() < UPLOAD_BATCH_CHUNKS {
          match q.pop_front() {
            Some(b) => {
              total += b.len();
              parts.push(b);
            }
            None => break,
          }
        }
        let mut merged = Vec::with_capacity(total);
        for p in parts {
          merged.extend_from_slice(&p);
        }
        Some(merged)
      }
    };
    match batched {
      Some(bytes) if !bytes.is_empty() => {
        post_pcm(&api_base, &session_id, &token, "pc-mic", &bytes)
      }
      _ => thread::sleep(Duration::from_millis(12)),
    }
  }
}

fn playback_loop(
  stop: Arc<AtomicBool>,
  session_id: String,
  token: String,
  api_base: String,
  play_queue: Arc<Mutex<VecDeque<i16>>>,
  last_phone_seq: Arc<AtomicU64>,
) {
  let host = cpal::default_host();
  let device = match host.default_output_device() {
    Some(d) => d,
    None => {
      write_debug("call-audio-error.txt", "no default output device");
      while !stop.load(Ordering::SeqCst) {
        let _ = poll_phone(&api_base, &session_id, &token, &last_phone_seq);
        thread::sleep(Duration::from_millis(40));
      }
      return;
    }
  };
  let supported = match device.default_output_config() {
    Ok(c) => c,
    Err(e) => {
      write_debug("call-audio-error.txt", &format!("output config: {e}"));
      return;
    }
  };
  let out_rate = supported.sample_rate().0;
  let out_ch = supported.channels().max(1);
  let config: StreamConfig = supported.clone().into();
  let q = Arc::clone(&play_queue);
  let err_fn = |e| write_debug("call-audio-error.txt", &format!("output stream: {e}"));

  let stream = match supported.sample_format() {
    SampleFormat::F32 => device.build_output_stream(
      &config,
      move |data: &mut [f32], _| fill_output_f32(data, out_ch, &q),
      err_fn,
      None,
    ),
    SampleFormat::I16 => device.build_output_stream(
      &config,
      move |data: &mut [i16], _| fill_output_i16(data, out_ch, &q),
      err_fn,
      None,
    ),
    other => {
      write_debug("call-audio-error.txt", &format!("unsupported output format {other:?}"));
      return;
    }
  };
  let stream = match stream {
    Ok(s) => s,
    Err(e) => {
      write_debug("call-audio-error.txt", &format!("build output: {e}"));
      return;
    }
  };
  if let Err(e) = stream.play() {
    write_debug("call-audio-error.txt", &format!("play output: {e}"));
    return;
  }

  write_debug("call-audio.txt", &format!("playback ok rate={out_rate} ch={out_ch}"));
  let mut upsample = Resampler::new(TARGET_RATE, out_rate);
  let mut phone_fx = PhonePlaybackEnhancer::new(TARGET_RATE);
  let max_play = (MAX_PLAY_SAMPLES_16K as u64 * out_rate as u64 / TARGET_RATE as u64) as usize;
  let prime_samples = (out_rate as usize * 80) / 1000; // ~80ms before first fill

  while !stop.load(Ordering::SeqCst) {
    let mut got = false;
    // One larger drain per loop — fewer HTTP polls, smoother speech.
    if let Some(pcm) = poll_phone(&api_base, &session_id, &token, &last_phone_seq) {
      got = true;
      let mut samples = bytes_to_i16(&pcm);
      phone_fx.process_chunk(&mut samples);
      let up = upsample.process(&samples);
      if let Ok(mut q) = play_queue.lock() {
        for s in up {
          q.push_back(s);
        }
        while q.len() > max_play {
          q.pop_front();
        }
      }
    }
    if !got {
      let buffered = play_queue.lock().map(|q| q.len()).unwrap_or(0);
      if buffered < prime_samples {
        thread::sleep(Duration::from_millis(15));
      } else {
        thread::sleep(Duration::from_millis(10));
      }
    } else {
      thread::sleep(Duration::from_millis(3));
    }
  }
  drop(stream);
}

fn poll_phone(
  api_base: &str,
  session_id: &str,
  token: &str,
  last_seq: &AtomicU64,
) -> Option<Vec<u8>> {
  let after = last_seq.load(Ordering::SeqCst);
  let url = format!("{api_base}/sessions/{session_id}/audio?source=phone-mic&after={after}&max=6");
  let resp = ureq::get(&url)
    .set("Authorization", &format!("Bearer {token}"))
    .set("Accept", "application/octet-stream")
    .timeout(Duration::from_millis(900))
    .call()
    .ok()?;
  if resp.status() == 204 {
    return None;
  }
  if !(200..300).contains(&resp.status()) {
    return None;
  }
  if let Some(seq_hdr) = resp.header("X-Audio-Seq") {
    if let Ok(seq) = seq_hdr.parse::<u64>() {
      last_seq.store(seq, Ordering::SeqCst);
    }
  } else {
    last_seq.fetch_add(1, Ordering::SeqCst);
  }
  let mut bytes = Vec::new();
  resp.into_reader().take(512_000).read_to_end(&mut bytes).ok()?;
  if bytes.len() < 2 {
    return None;
  }
  Some(bytes)
}

fn post_pcm(api_base: &str, session_id: &str, token: &str, source: &str, pcm: &[u8]) {
  let url = format!(
    "{api_base}/sessions/{session_id}/audio?source={source}&sampleRate={TARGET_RATE}&channels={CHANNELS}"
  );
  let _ = ureq::post(&url)
    .set("Authorization", &format!("Bearer {token}"))
    .set("Content-Type", "application/octet-stream")
    .timeout(Duration::from_millis(2000))
    .send_bytes(pcm);
}

fn push_downmix_f32(data: &[f32], channels: u16, out: &mut Vec<i16>) {
  let ch = channels as usize;
  for frame in data.chunks(ch) {
    // Prefer the louder channel so nearby speech on one mic capsule is not averaged away.
    let mut best = 0.0f32;
    for s in frame {
      if s.abs() > best.abs() {
        best = *s;
      }
    }
    let mono = best.clamp(-1.0, 1.0);
    out.push((mono * 32767.0) as i16);
  }
}

fn push_downmix_i16(data: &[i16], channels: u16, out: &mut Vec<i16>) {
  let ch = channels as usize;
  for frame in data.chunks(ch) {
    let mut best = 0i16;
    for &s in frame {
      if (s as i32).abs() > (best as i32).abs() {
        best = s;
      }
    }
    out.push(best);
  }
}

/// Boost quiet nearby speech + cut steady hiss/rumble for Call surroundings mode.
struct AmbientEnhancer {
  hp_prev_x: f32,
  hp_prev_y: f32,
  hp_alpha: f32,
  pub gain: f32,
  pub noise_rms: f32,
  gate_open: bool,
}

impl AmbientEnhancer {
  fn new(sample_rate: u32) -> Self {
    // ~100 Hz high-pass (cuts fan rumble / desk vibration, keeps voice).
    let cutoff = 100.0f32;
    let rc = 1.0 / (2.0 * std::f32::consts::PI * cutoff);
    let dt = 1.0 / sample_rate as f32;
    let hp_alpha = rc / (rc + dt);
    Self {
      hp_prev_x: 0.0,
      hp_prev_y: 0.0,
      hp_alpha,
      gain: 3.2,
      noise_rms: 400.0,
      gate_open: false,
    }
  }

  fn process_chunk(&mut self, samples: &mut [i16]) -> f32 {
    if samples.is_empty() {
      return 0.0;
    }

    // 1) High-pass
    let mut filtered = Vec::with_capacity(samples.len());
    for &s in samples.iter() {
      let x = s as f32;
      let y = self.hp_alpha * (self.hp_prev_y + x - self.hp_prev_x);
      self.hp_prev_x = x;
      self.hp_prev_y = y;
      filtered.push(y);
    }

    // 2) Chunk RMS
    let mut sum_sq = 0.0f32;
    for v in &filtered {
      sum_sq += *v * *v;
    }
    let rms = (sum_sq / filtered.len() as f32).sqrt();

    // 3) Track noise floor slowly (only when quiet)
    if rms < self.noise_rms * 1.35 {
      self.noise_rms = self.noise_rms * 0.95 + rms * 0.05;
    } else {
      self.noise_rms = self.noise_rms * 0.995 + rms * 0.005;
    }
    self.noise_rms = self.noise_rms.clamp(80.0, 2500.0);

    // 4) Soft gate — attenuate hiss, stay open for nearby speech
    let open_th = (self.noise_rms * 1.8).max(350.0);
    let close_th = (self.noise_rms * 1.25).max(220.0);
    if self.gate_open {
      if rms < close_th {
        self.gate_open = false;
      }
    } else if rms > open_th {
      self.gate_open = true;
    }
    let gate = if self.gate_open { 1.0 } else { 0.22 };

    // 5) Adaptive gain toward healthy speech level (~4500 RMS) for nearby voices
    let target = 4500.0f32;
    if rms > 120.0 {
      let desired = (target / rms.max(1.0)).clamp(1.4, 8.0);
      self.gain = self.gain * 0.88 + desired * 0.12;
    } else {
      // Keep sensitivity high while waiting for nearby speech
      self.gain = self.gain * 0.98 + 3.5 * 0.02;
    }
    self.gain = self.gain.clamp(1.5, 8.0);

    // 6) Apply gain + soft clip
    for (i, sample) in samples.iter_mut().enumerate() {
      let v = filtered[i] * self.gain * gate;
      let shaped = if v.abs() < 28000.0 {
        v
      } else {
        // Soft knee to avoid harsh clip noise
        v.signum() * (28000.0 + (v.abs() - 28000.0) * 0.25)
      };
      *sample = shaped.clamp(i16::MIN as f32, i16::MAX as f32) as i16;
    }
    rms * self.gain * gate
  }
}

fn fill_output_f32(data: &mut [f32], channels: u16, q: &Arc<Mutex<VecDeque<i16>>>) {
  let ch = channels as usize;
  let mut guard = match q.lock() {
    Ok(g) => g,
    Err(_) => {
      data.fill(0.0);
      return;
    }
  };
  for frame in data.chunks_mut(ch) {
    let sample = guard.pop_front().unwrap_or(0) as f32 / 32768.0;
    for s in frame.iter_mut() {
      *s = sample;
    }
  }
}

fn fill_output_i16(data: &mut [i16], channels: u16, q: &Arc<Mutex<VecDeque<i16>>>) {
  let ch = channels as usize;
  let mut guard = match q.lock() {
    Ok(g) => g,
    Err(_) => {
      data.fill(0);
      return;
    }
  };
  for frame in data.chunks_mut(ch) {
    let sample = guard.pop_front().unwrap_or(0);
    for s in frame.iter_mut() {
      *s = sample;
    }
  }
}

fn i16_slice_to_bytes(samples: &[i16]) -> Vec<u8> {
  let mut out = Vec::with_capacity(samples.len() * 2);
  for s in samples {
    out.extend_from_slice(&s.to_le_bytes());
  }
  out
}

fn bytes_to_i16(bytes: &[u8]) -> Vec<i16> {
  bytes
    .chunks_exact(2)
    .map(|c| i16::from_le_bytes([c[0], c[1]]))
    .collect()
}

/// Integer-ratio friendly resampler with linear interpolation (avoids the old
/// stuttering pos bug that skipped/duplicated samples unevenly).
struct Resampler {
  from: u32,
  to: u32,
  frac: f64,
  last: i16,
  has_last: bool,
}

impl Resampler {
  fn new(from: u32, to: u32) -> Self {
    Self {
      from: from.max(1),
      to: to.max(1),
      frac: 0.0,
      last: 0,
      has_last: false,
    }
  }

  fn process(&mut self, input: &[i16]) -> Vec<i16> {
    if self.from == self.to {
      return input.to_vec();
    }
    // Exact integer downsample (e.g. 48k → 16k): average groups — clearer voice.
    if self.from % self.to == 0 {
      let factor = (self.from / self.to) as usize;
      let mut out = Vec::with_capacity(input.len() / factor + 1);
      let mut i = 0;
      while i + factor <= input.len() {
        let mut sum = 0i32;
        for j in 0..factor {
          sum += input[i + j] as i32;
        }
        out.push((sum / factor as i32) as i16);
        i += factor;
      }
      return out;
    }
    // Upsample / arbitrary ratio: linear interpolation (sample-repeat sounds stuck/harsh).
    let mut out =
      Vec::with_capacity(((input.len() as u64 * self.to as u64) / self.from as u64 + 8) as usize);
    let ratio = self.from as f64 / self.to as f64;
    for &sample in input {
      if !self.has_last {
        self.last = sample;
        self.has_last = true;
        self.frac = 0.0;
        continue;
      }
      // Emit output samples spanning from last → sample.
      self.frac += 1.0;
      while self.frac >= ratio - 1e-9 {
        self.frac -= ratio;
        let t = (1.0 - (self.frac / ratio)).clamp(0.0, 1.0);
        let v = self.last as f64 + (sample as f64 - self.last as f64) * t;
        out.push(v.round().clamp(i16::MIN as f64, i16::MAX as f64) as i16);
      }
      self.last = sample;
    }
    out
  }
}

/// Light cleanup for phone→PC speech (clarity without heavy gating).
struct PhonePlaybackEnhancer {
  hp_prev_x: f32,
  hp_prev_y: f32,
  hp_alpha: f32,
  gain: f32,
}

impl PhonePlaybackEnhancer {
  fn new(sample_rate: u32) -> Self {
    let cutoff = 90.0f32;
    let rc = 1.0 / (2.0 * std::f32::consts::PI * cutoff);
    let dt = 1.0 / sample_rate as f32;
    Self {
      hp_prev_x: 0.0,
      hp_prev_y: 0.0,
      hp_alpha: rc / (rc + dt),
      gain: 1.8,
    }
  }

  fn process_chunk(&mut self, samples: &mut [i16]) {
    if samples.is_empty() {
      return;
    }
    let mut sum_sq = 0.0f32;
    for s in samples.iter_mut() {
      let x = *s as f32;
      let y = self.hp_alpha * (self.hp_prev_y + x - self.hp_prev_x);
      self.hp_prev_x = x;
      self.hp_prev_y = y;
      sum_sq += y * y;
      let boosted = (y * self.gain).clamp(i16::MIN as f32, i16::MAX as f32);
      *s = boosted as i16;
    }
    let rms = (sum_sq / samples.len() as f32).sqrt();
    if rms > 200.0 {
      let desired = (3800.0 / rms).clamp(1.2, 4.5);
      self.gain = self.gain * 0.9 + desired * 0.1;
    }
  }
}
