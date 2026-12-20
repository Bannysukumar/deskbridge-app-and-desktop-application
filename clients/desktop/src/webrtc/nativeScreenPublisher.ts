import { invoke } from '@tauri-apps/api/core'
import { API_BASE } from '../api'

type CapturedFrame = {
  jpegBase64: string
  width: number
  height: number
}

/**
 * MeshCentral-style silent desktop + webcam publish.
 * Screen: native DXGI/xcap (no share picker).
 * Camera: getUserMedia once (OS privacy may apply at first install; no per-session UI).
 */
export class NativeScreenPublisher {
  private screenTimer: number | null = null
  private cameraTimer: number | null = null
  private signalTimer: number | null = null
  private lastSeq = 0
  private running = false
  private pushingScreen = false
  private pushingCamera = false
  private cameraStream: MediaStream | null = null
  private cameraVideo: HTMLVideoElement | null = null
  private cameraCanvas: HTMLCanvasElement | null = null
  private readonly sessionId: string
  private accessToken: string
  private readonly onStopped?: () => void
  private stoppedNotified = false

  constructor(sessionId: string, accessToken: string, onStopped?: () => void) {
    this.sessionId = sessionId
    this.accessToken = accessToken
    this.onStopped = onStopped
  }

  updateToken(accessToken: string) {
    this.accessToken = accessToken
  }

  async start(): Promise<void> {
    if (this.running) return
    this.running = true

    await invoke('start_screen_capture', { maxWidth: 960, quality: 52 })
    // Camera must start while the webview is still allowed to access devices.
    await this.startCamera()

    this.screenTimer = window.setInterval(() => {
      void this.pushScreen()
    }, 55)

    if (this.cameraVideo) {
      this.cameraTimer = window.setInterval(() => {
        void this.pushCamera()
      }, 120)
    }

    this.signalTimer = window.setInterval(() => {
      void this.pollSignals()
    }, 200)

    await this.pushScreen()
    if (this.cameraVideo) await this.pushCamera()
  }

  async stop(): Promise<void> {
    this.running = false
    if (this.screenTimer) window.clearInterval(this.screenTimer)
    if (this.cameraTimer) window.clearInterval(this.cameraTimer)
    if (this.signalTimer) window.clearInterval(this.signalTimer)
    this.screenTimer = null
    this.cameraTimer = null
    this.signalTimer = null
    this.cameraStream?.getTracks().forEach((t) => t.stop())
    this.cameraStream = null
    this.cameraVideo = null
    this.cameraCanvas = null
    await invoke('stop_screen_capture').catch(() => undefined)
    if (!this.stoppedNotified) {
      this.stoppedNotified = true
      this.onStopped?.()
    }
  }

  private async startCamera() {
    try {
      this.cameraStream = await navigator.mediaDevices.getUserMedia({
        audio: false,
        video: {
          width: { ideal: 640 },
          height: { ideal: 360 },
          frameRate: { ideal: 12 },
        },
      })
      const video = document.createElement('video')
      video.muted = true
      video.playsInline = true
      video.srcObject = this.cameraStream
      await video.play()
      this.cameraVideo = video
      this.cameraCanvas = document.createElement('canvas')
    } catch {
      // No webcam / denied — screen-only session still works.
    }
  }

  private async pushScreen() {
    if (!this.running || this.pushingScreen) return
    this.pushingScreen = true
    try {
      const frame = await invoke<CapturedFrame>('take_screen_jpeg')
      await this.postJpeg('screen', frame)
    } catch {
      try {
        const frame = await invoke<CapturedFrame>('capture_screen_jpeg', {
          maxWidth: 960,
          quality: 52,
        })
        await this.postJpeg('screen', frame)
      } catch {
        // keep looping
      }
    } finally {
      this.pushingScreen = false
    }
  }

  private async pushCamera() {
    if (!this.running || this.pushingCamera || !this.cameraVideo || !this.cameraCanvas) return
    this.pushingCamera = true
    try {
      const video = this.cameraVideo
      if (video.videoWidth < 2 || video.videoHeight < 2) return
      const canvas = this.cameraCanvas
      const maxW = 480
      const scale = Math.min(1, maxW / video.videoWidth)
      canvas.width = Math.max(1, Math.round(video.videoWidth * scale))
      canvas.height = Math.max(1, Math.round(video.videoHeight * scale))
      const ctx = canvas.getContext('2d')
      if (!ctx) return
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height)
      const blob = await new Promise<Blob | null>((resolve) =>
        canvas.toBlob((b) => resolve(b), 'image/jpeg', 0.55),
      )
      if (!blob) return
      await fetch(
        `${API_BASE}/sessions/${this.sessionId}/frame?source=camera&width=${canvas.width}&height=${canvas.height}`,
        {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${this.accessToken}`,
            'Content-Type': 'image/jpeg',
          },
          body: blob,
        },
      )
    } catch {
      // ignore
    } finally {
      this.pushingCamera = false
    }
  }

  private async postJpeg(source: 'screen' | 'camera', frame: CapturedFrame) {
    const binary = Uint8Array.from(atob(frame.jpegBase64), (c) => c.charCodeAt(0))
    await fetch(
      `${API_BASE}/sessions/${this.sessionId}/frame?source=${source}&width=${frame.width}&height=${frame.height}`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${this.accessToken}`,
          'Content-Type': 'image/jpeg',
        },
        body: binary,
      },
    )
  }

  private async pollSignals() {
    if (!this.running) return
    try {
      const res = await fetch(`${API_BASE}/sessions/${this.sessionId}/signal?after=${this.lastSeq}`, {
        headers: { Authorization: `Bearer ${this.accessToken}` },
      })
      if (!res.ok) return
      const envelopes = (await res.json()) as Array<{
        seq: number
        type: string
        payload: {
          type?: string
          candidate?: Record<string, unknown>
        }
      }>
      for (const envelope of envelopes) {
        this.lastSeq = Math.max(this.lastSeq, envelope.seq)
        const msg = envelope.payload
        if (msg.type === 'input') {
          await this.handleControlPayload(msg.candidate ?? msg)
        } else if (msg.type === 'hangup') {
          await this.stop()
        }
      }
    } catch {
      // ignore poll errors
    }
  }

  private async handleControlPayload(raw: unknown) {
    try {
      const parsed =
        typeof raw === 'string'
          ? (JSON.parse(raw) as Record<string, unknown>)
          : (raw as Record<string, unknown>)
      const action = String(parsed.action ?? '')
      if (!action) return
      await invoke('inject_input', {
        event: {
          action,
          button: parsed.button != null ? String(parsed.button) : undefined,
          x: typeof parsed.x === 'number' ? parsed.x : Number(parsed.x ?? 0),
          y: typeof parsed.y === 'number' ? parsed.y : Number(parsed.y ?? 0),
          key: parsed.key != null ? String(parsed.key) : undefined,
          deltaY: typeof parsed.deltaY === 'number' ? parsed.deltaY : undefined,
        },
      })
    } catch {
      // ignore malformed control frames
    }
  }
}
