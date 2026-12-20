export const API_BASE = import.meta.env.VITE_API_BASE_URL ?? 'http://127.0.0.1:8080/api/v1'

export type AuthResponse = {
  accessToken: string
  refreshToken: string
  userId: string
  email: string
  displayName: string
  roles: string[]
  expiresIn: number
}

export type DeviceResponse = {
  id: string
  name: string
  hostname?: string
  osVersion?: string
  agentVersion?: string
  status: string
  unattendedAccessEnabled: boolean
  wolMacAddress?: string
  lastSeenAt?: string
  deviceKey?: string
}

export type SessionResponse = {
  id: string
  deviceId: string
  ownerId: string
  requesterUserId: string
  status: string
  screenAuthorized?: boolean
  inputAuthorized?: boolean
  cameraAuthorized?: boolean
  microphoneAuthorized?: boolean
  createdAt?: string
}

async function request<T>(path: string, init: RequestInit = {}, token?: string): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Content-Type', 'application/json')
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const res = await fetch(`${API_BASE}${path}`, { ...init, headers })
  if (!res.ok) {
    const body = await res.text()
    throw new Error(body || `HTTP ${res.status}`)
  }
  if (res.status === 204) return undefined as T
  return res.json() as Promise<T>
}

export const api = {
  health: () => request<{ status: string }>('/health'),
  login: (email: string, password: string) =>
    request<AuthResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),
  refresh: (refreshToken: string) =>
    request<AuthResponse>('/auth/refresh', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    }),
  register: (email: string, password: string, displayName: string) =>
    request<AuthResponse>('/auth/register', {
      method: 'POST',
      body: JSON.stringify({ email, password, displayName }),
    }),
  completePairing: (payload: {
    pairingCode: string
    name: string
    hostname?: string
    osVersion?: string
    agentVersion?: string
  }) =>
    request<DeviceResponse>('/devices/pairing/complete', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  listDevices: (token: string) => request<DeviceResponse[]>('/devices', {}, token),
  listSessions: (token: string) => request<SessionResponse[]>('/sessions', {}, token),
  approveSession: (
    token: string,
    sessionId: string,
    body: {
      allowScreen: boolean
      allowInput: boolean
      allowCamera: boolean
      allowMicrophone: boolean
    },
  ) =>
    request<SessionResponse>(`/sessions/${sessionId}/approve`, {
      method: 'POST',
      body: JSON.stringify(body),
    }, token),
  rejectSession: (token: string, sessionId: string, reason?: string) =>
    request<SessionResponse>(`/sessions/${sessionId}/reject`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }, token),
  terminateSession: (token: string, sessionId: string, reason?: string) =>
    request<SessionResponse>(`/sessions/${sessionId}/terminate`, {
      method: 'POST',
      body: JSON.stringify({ reason: reason ?? 'terminated' }),
    }, token),
  heartbeat: (deviceId: string, deviceKey: string) =>
    request<DeviceResponse>(`/devices/${deviceId}/heartbeat`, {
      method: 'POST',
      headers: { 'X-Device-Key': deviceKey },
    }),
  setUnattended: (token: string, deviceId: string, enabled: boolean) =>
    request<DeviceResponse>(
      `/devices/${deviceId}/unattended`,
      { method: 'POST', body: JSON.stringify({ enabled }) },
      token,
    ),
  publishMetrics: (
    deviceId: string,
    deviceKey: string,
    body: {
      cpuPercent: number
      ramUsedPercent: number
      diskUsedPercent: number
      networkSendMbps: number
      networkRecvMbps: number
      batteryPercent?: number | null
      batteryCharging?: boolean | null
      disks?: Array<{
        name: string
        totalBytes: number
        usedBytes: number
        freeBytes: number
      }>
      networkType?: string | null
      wifiSsid?: string | null
    },
  ) =>
    request(`/devices/${deviceId}/metrics`, {
      method: 'POST',
      headers: { 'X-Device-Key': deviceKey },
      body: JSON.stringify(body),
    }),
  pendingCamera: (token: string, deviceId: string) =>
    request<Array<{ id: string; status: string; microphoneRequested: boolean }>>(
      `/devices/${deviceId}/camera/pending`,
      {},
      token,
    ),
  approveCamera: (token: string, cameraSessionId: string) =>
    request(`/camera/${cameraSessionId}/approve`, { method: 'POST' }, token),
  rejectCamera: (token: string, cameraSessionId: string) =>
    request(`/camera/${cameraSessionId}/reject`, { method: 'POST' }, token),
  pendingCommands: (deviceId: string, deviceKey: string) =>
    request<Array<{ id: string; type: string; status: string }>>(
      `/devices/${deviceId}/commands/pending`,
      { headers: { 'X-Device-Key': deviceKey } },
    ),
  completeCommand: (
    deviceId: string,
    deviceKey: string,
    commandId: string,
    success: boolean,
    details = '',
  ) =>
    request(`/devices/${deviceId}/commands/${commandId}/complete`, {
      method: 'POST',
      headers: { 'X-Device-Key': deviceKey },
      body: JSON.stringify({ success, details }),
    }),
}
