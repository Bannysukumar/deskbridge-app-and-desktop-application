export type AgentSession = {
  accessToken: string
  refreshToken: string
  userId: string
  email: string
  displayName: string
}

export type DeviceIdentity = {
  deviceId: string
  deviceKey: string
  name: string
  unattendedAccessEnabled: boolean
}

const SESSION_KEY = 'deskbridge.session'
const DEVICE_KEY = 'deskbridge.device'

export function loadSession(): AgentSession | null {
  const raw = localStorage.getItem(SESSION_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as AgentSession
  } catch {
    return null
  }
}

export function saveSession(session: AgentSession) {
  localStorage.setItem(SESSION_KEY, JSON.stringify(session))
}

export function clearSession() {
  localStorage.removeItem(SESSION_KEY)
}

export function loadDevice(): DeviceIdentity | null {
  const raw = localStorage.getItem(DEVICE_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as DeviceIdentity
  } catch {
    return null
  }
}

export function saveDevice(device: DeviceIdentity) {
  localStorage.setItem(DEVICE_KEY, JSON.stringify(device))
}

export function clearDevice() {
  localStorage.removeItem(DEVICE_KEY)
}
