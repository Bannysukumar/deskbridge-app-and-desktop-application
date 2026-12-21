import { API_BASE } from '../api'

const SAMPLE_RATE = 16000
const CHANNELS = 1
/** 1024 samples @ 16kHz ≈ 64ms — lower latency than 2048 without thrashing HTTP. */
const CAPTURE_BUFFER = 1024
const POLL_MS = 35
const MAX_IN_FLIGHT = 2
/** If playback backlog exceeds this, drop schedule and catch up. */
const MAX_PLAYAHEAD_SEC = 0.18

/**
 * Call-mode audio bridge for the Windows agent.
 * - Captures PC mic (surroundings) → posts as pc-mic
 * - Polls phone-mic → plays on PC speakers
 */
export class AudioBridge {
  private readonly sessionId: string
  private accessToken: string
  private readonly onStopped?: () => void
  private running = false
  private stoppedNotified = false
  private captureCtx: AudioContext | null = null
  private playCtx: AudioContext | null = null
  private mediaStream: MediaStream | null = null
  private processor: ScriptProcessorNode | null = null
  private sourceNode: MediaStreamAudioSourceNode | null = null
  private pollTimer: number | null = null
  private lastPhoneSeq = 0
  private nextPlayTime = 0
  private inFlight = 0
  private pendingPcm: ArrayBuffer | null = null
  private polling = false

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

    this.captureCtx = new AudioContext({ sampleRate: SAMPLE_RATE })
    this.playCtx = new AudioContext({ sampleRate: SAMPLE_RATE })
    if (this.playCtx.state === 'suspended') await this.playCtx.resume()
    if (this.captureCtx.state === 'suspended') await this.captureCtx.resume()

    if (!navigator.mediaDevices?.getUserMedia) {
      this.running = false
      throw new Error('Microphone API unavailable in this WebView')
    }

    this.mediaStream = await navigator.mediaDevices.getUserMedia({
      audio: {
        channelCount: CHANNELS,
        echoCancellation: true,
        noiseSuppression: true,
        autoGainControl: true,
      },
      video: false,
    })

    this.sourceNode = this.captureCtx.createMediaStreamSource(this.mediaStream)
    this.processor = this.captureCtx.createScriptProcessor(CAPTURE_BUFFER, CHANNELS, CHANNELS)
    this.processor.onaudioprocess = (ev) => {
      if (!this.running) return
      const input = ev.inputBuffer.getChannelData(0)
      const pcm = floatTo16BitPCM(input)
      this.enqueueCapture(pcm)
    }
    this.sourceNode.connect(this.processor)
    const mute = this.captureCtx.createGain()
    mute.gain.value = 0
    this.processor.connect(mute)
    mute.connect(this.captureCtx.destination)

    this.pollTimer = window.setInterval(() => {
      void this.pollPhoneAudio()
    }, POLL_MS)
  }

  async stop(): Promise<void> {
    this.running = false
    if (this.pollTimer) window.clearInterval(this.pollTimer)
    this.pollTimer = null
    this.pendingPcm = null
    try {
      this.processor?.disconnect()
      this.sourceNode?.disconnect()
    } catch {
      // ignore
    }
    this.processor = null
    this.sourceNode = null
    this.mediaStream?.getTracks().forEach((t) => t.stop())
    this.mediaStream = null
    await this.captureCtx?.close().catch(() => undefined)
    await this.playCtx?.close().catch(() => undefined)
    this.captureCtx = null
    this.playCtx = null
    if (!this.stoppedNotified) {
      this.stoppedNotified = true
      this.onStopped?.()
    }
  }

  private enqueueCapture(pcm: ArrayBuffer) {
    if (this.inFlight >= MAX_IN_FLIGHT) {
      // Keep only the newest backlog chunk so delay does not grow.
      this.pendingPcm = pcm
      return
    }
    void this.postPcm('pc-mic', pcm)
  }

  private async postPcm(source: 'pc-mic' | 'phone-mic', pcm: ArrayBuffer) {
    if (!this.running || pcm.byteLength === 0) return
    this.inFlight++
    try {
      await fetch(
        `${API_BASE}/sessions/${this.sessionId}/audio?source=${source}&sampleRate=${SAMPLE_RATE}&channels=${CHANNELS}`,
        {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${this.accessToken}`,
            'Content-Type': 'application/octet-stream',
          },
          body: pcm,
        },
      )
    } catch {
      // ignore transient errors
    } finally {
      this.inFlight = Math.max(0, this.inFlight - 1)
      if (this.running && this.pendingPcm && this.inFlight < MAX_IN_FLIGHT) {
        const next = this.pendingPcm
        this.pendingPcm = null
        void this.postPcm('pc-mic', next)
      }
    }
  }

  private async pollPhoneAudio() {
    if (!this.running || this.polling || !this.playCtx) return
    this.polling = true
    try {
      // Drain a few queued chunks per tick for lower speak delay.
      for (let i = 0; i < 4; i++) {
        const res = await fetch(
          `${API_BASE}/sessions/${this.sessionId}/audio?source=phone-mic&after=${this.lastPhoneSeq}`,
          {
            headers: {
              Authorization: `Bearer ${this.accessToken}`,
              Accept: 'application/octet-stream',
            },
          },
        )
        if (res.status === 204 || !res.ok) break
        const seq = Number(res.headers.get('X-Audio-Seq') || this.lastPhoneSeq + 1)
        const sampleRate = Number(res.headers.get('X-Audio-Sample-Rate') || SAMPLE_RATE)
        const buf = await res.arrayBuffer()
        if (buf.byteLength < 2) break
        this.lastPhoneSeq = seq
        this.enqueuePcm(buf, sampleRate)
      }
    } catch {
      // ignore
    } finally {
      this.polling = false
    }
  }

  private enqueuePcm(pcm: ArrayBuffer, sampleRate: number) {
    const ctx = this.playCtx
    if (!ctx) return
    const samples = new Int16Array(pcm)
    if (samples.length === 0) return
    const audioBuffer = ctx.createBuffer(CHANNELS, samples.length, sampleRate || SAMPLE_RATE)
    const channel = audioBuffer.getChannelData(0)
    for (let i = 0; i < samples.length; i++) {
      channel[i] = samples[i] / 32768
    }
    const node = ctx.createBufferSource()
    node.buffer = audioBuffer
    node.connect(ctx.destination)
    const now = ctx.currentTime
    // Catch up if backlog grew (common cause of “speak delay”).
    if (this.nextPlayTime > now + MAX_PLAYAHEAD_SEC) {
      this.nextPlayTime = now
    }
    const startAt = Math.max(now + 0.01, this.nextPlayTime)
    node.start(startAt)
    this.nextPlayTime = startAt + audioBuffer.duration
  }
}

function floatTo16BitPCM(input: Float32Array): ArrayBuffer {
  const out = new ArrayBuffer(input.length * 2)
  const view = new DataView(out)
  for (let i = 0; i < input.length; i++) {
    const s = Math.max(-1, Math.min(1, input[i]))
    view.setInt16(i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true)
  }
  return out
}
