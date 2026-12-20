/**
 * WebRTC signaling helpers for DeskBridge remote desktop (Phase 5).
 * Media capture/encode is implemented on the Rust/Windows side in later ticks.
 */

export type SignalMessage = {
  type: 'offer' | 'answer' | 'ice' | 'hangup' | 'input'
  sessionId: string
  sdp?: string
  candidate?: RTCIceCandidateInit | Record<string, unknown>
}

export async function fetchIceServers(apiBase: string, accessToken: string): Promise<RTCIceServer[]> {
  const res = await fetch(`${apiBase}/webrtc/ice-servers`, {
    headers: { Authorization: `Bearer ${accessToken}` },
  })
  if (!res.ok) throw new Error(`ICE config HTTP ${res.status}`)
  const body = (await res.json()) as { iceServers: RTCIceServer[] }
  return body.iceServers ?? []
}

export function createPeerConnection(iceServers: RTCIceServer[]): RTCPeerConnection {
  return new RTCPeerConnection({ iceServers })
}
