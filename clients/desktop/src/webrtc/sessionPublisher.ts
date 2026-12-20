import { invoke } from '@tauri-apps/api/core'
import { API_BASE } from '../api'
import { createPeerConnection, fetchIceServers, type SignalMessage } from './signaling'

/**
 * Publishes an authorized display stream to a remote DeskBridge session.
 * Requires explicit session approval with screenAuthorized=true.
 * Shows OS picker + in-app sharing banner; never captures without user consent.
 */
export class SessionPublisher {
  private pc: RTCPeerConnection | null = null
  private localStream: MediaStream | null = null
  private pollTimer: number | null = null
  private lastSeq = 0
  private dataChannel: RTCDataChannel | null = null
  private readonly sessionId: string
  private readonly accessToken: string
  private readonly onInput?: (message: string) => void

  constructor(sessionId: string, accessToken: string, onInput?: (message: string) => void) {
    this.sessionId = sessionId
    this.accessToken = accessToken
    this.onInput = onInput
  }

  async start(): Promise<MediaStream> {
    const iceServers = await fetchIceServers(API_BASE, this.accessToken)
    this.pc = createPeerConnection(iceServers)
    this.dataChannel = this.pc.createDataChannel('control')
    this.dataChannel.onmessage = (ev) => {
      this.onInput?.(String(ev.data))
      void this.handleControlPayload(String(ev.data))
    }

    // Prefer full monitor capture (user still confirms once in the OS picker).
    this.localStream = await navigator.mediaDevices.getDisplayMedia({
      video: {
        frameRate: 30,
        // Chromium / WebView2 display-surface hint
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        ...( { displaySurface: 'monitor' } as any ),
        width: { ideal: 1920 },
        height: { ideal: 1080 },
      },
      audio: false,
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      ...( { preferCurrentTab: false, selfBrowserSurface: 'exclude' } as any ),
    })
    for (const track of this.localStream.getTracks()) {
      this.pc.addTrack(track, this.localStream)
      track.addEventListener('ended', () => {
        void this.stop()
      })
    }

    this.pc.onicecandidate = (ev) => {
      if (!ev.candidate) return
      void this.postSignal({
        type: 'ice',
        sessionId: this.sessionId,
        candidate: ev.candidate.toJSON(),
      })
    }

    const offer = await this.pc.createOffer({
      offerToReceiveAudio: false,
      offerToReceiveVideo: false,
    })
    await this.pc.setLocalDescription(offer)
    await this.postSignal({
      type: 'offer',
      sessionId: this.sessionId,
      sdp: offer.sdp,
    })

    // Flush ICE quickly while phone is answering.
    this.pollTimer = window.setInterval(() => {
      void this.pollSignals()
    }, 500)

    return this.localStream
  }

  async stop() {
    if (this.pollTimer) window.clearInterval(this.pollTimer)
    this.pollTimer = null
    this.dataChannel?.close()
    this.localStream?.getTracks().forEach((t) => t.stop())
    this.pc?.close()
    this.localStream = null
    this.pc = null
    await this.postSignal({ type: 'hangup', sessionId: this.sessionId }).catch(() => undefined)
  }

  private async postSignal(message: SignalMessage) {
    await fetch(`${API_BASE}/sessions/${this.sessionId}/signal`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${this.accessToken}`,
      },
      body: JSON.stringify(message),
    })
  }

  private async pollSignals() {
    const res = await fetch(`${API_BASE}/sessions/${this.sessionId}/signal?after=${this.lastSeq}`, {
      headers: { Authorization: `Bearer ${this.accessToken}` },
    })
    if (!res.ok || !this.pc) return
    const envelopes = (await res.json()) as Array<{ seq: number; type: string; payload: SignalMessage }>
    for (const envelope of envelopes) {
      this.lastSeq = Math.max(this.lastSeq, envelope.seq)
      const msg = envelope.payload
      if (msg.type === 'answer' && msg.sdp) {
        await this.pc.setRemoteDescription({ type: 'answer', sdp: msg.sdp })
      } else if (msg.type === 'ice' && msg.candidate) {
        await this.pc.addIceCandidate(msg.candidate)
      } else if (msg.type === 'input') {
        await this.handleControlPayload(JSON.stringify(msg.candidate ?? msg))
      } else if (msg.type === 'hangup') {
        await this.stop()
      }
    }
  }

  private async handleControlPayload(raw: string) {
    try {
      const parsed = JSON.parse(raw) as {
        action?: string
        button?: string
        x?: number
        y?: number
        key?: string
        deltaY?: number
      }
      if (!parsed.action) return
      await invoke('inject_input', {
        event: {
          action: parsed.action,
          button: parsed.button,
          x: parsed.x,
          y: parsed.y,
          key: parsed.key,
          deltaY: parsed.deltaY,
        },
      })
      this.onInput?.(raw)
    } catch {
      // ignore malformed control frames
    }
  }
}
