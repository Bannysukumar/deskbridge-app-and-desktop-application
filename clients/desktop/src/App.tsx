import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { invoke } from '@tauri-apps/api/core'
import { getCurrentWindow } from '@tauri-apps/api/window'
import { API_BASE, api, type SessionResponse } from './api'
import {
  clearDevice,
  clearSession,
  loadDevice,
  loadSession,
  saveDevice,
  saveSession,
  type AgentSession,
  type DeviceIdentity,
} from './storage'
import { NativeScreenPublisher } from './webrtc/nativeScreenPublisher'
import './App.css'

type SystemInfo = {
  hostname: string
  osVersion: string
  agentVersion: string
}

type Screen = 'boot' | 'login' | 'pair' | 'agent'

function App() {
  const [screen, setScreen] = useState<Screen>('boot')
  const [session, setSession] = useState<AgentSession | null>(null)
  const [device, setDevice] = useState<DeviceIdentity | null>(null)
  const [systemInfo, setSystemInfo] = useState<SystemInfo | null>(null)
  const [apiStatus, setApiStatus] = useState<'checking' | 'up' | 'down'>('checking')
  const [error, setError] = useState<string | null>(null)
  const [pendingSessions, setPendingSessions] = useState<SessionResponse[]>([])
  const [presence, setPresence] = useState<'online' | 'offline' | 'unknown'>('unknown')
  const [sharingActive, setSharingActive] = useState(false)
  const [metricsLabel, setMetricsLabel] = useState('No metrics yet')
  const [publisher, setPublisher] = useState<NativeScreenPublisher | null>(null)
  const [shareHint, setShareHint] = useState<string | null>(null)
  const [callAudioActive, setCallAudioActive] = useState(false)
  const [cameraPending, setCameraPending] = useState<Array<{ id: string; microphoneRequested: boolean }>>([])
  const [, setCameraActive] = useState(false)
  const [cameraStream, setCameraStream] = useState<MediaStream | null>(null)
  const publishingSessionIdRef = useRef<string | null>(null)
  const publishingAudioSessionIdRef = useRef<string | null>(null)
  const startingShareRef = useRef(false)
  const unattendedReadyRef = useRef(false)
  const sessionsBusyRef = useRef(false)
  const commandsBusyRef = useRef(false)
  const metricsBusyRef = useRef(false)

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      try {
        const info = await invoke<SystemInfo>('get_system_info')
        if (!cancelled) setSystemInfo(info)
      } catch {
        if (!cancelled) {
          setSystemInfo({
            hostname: window.location.hostname || 'Windows-PC',
            osVersion: navigator.userAgent,
            agentVersion: '0.1.0',
          })
        }
      }

      const existingSession = loadSession()
      let existingDevice = loadDevice()
      if (!existingDevice) {
        try {
          const bootDev = await invoke<{
            deviceId: string
            deviceKey: string
            name: string
            unattendedAccessEnabled: boolean
          } | null>('read_boot_device')
          if (bootDev?.deviceId && bootDev.deviceKey) {
            const identity: DeviceIdentity = {
              deviceId: bootDev.deviceId,
              deviceKey: bootDev.deviceKey,
              name: bootDev.name || 'PC',
              unattendedAccessEnabled: bootDev.unattendedAccessEnabled,
            }
            saveDevice(identity)
            existingDevice = identity
            await invoke('clear_boot_device').catch(() => undefined)
          }
        } catch {
          // ignore
        }
      }
      if (!cancelled) {
        setSession(existingSession)
        setDevice(existingDevice)
        if (!existingSession) {
          // Optional LOCALAPPDATA/DeskBridge/boot-login.json for unattended agent sign-in.
          try {
            const boot = await invoke<{ email: string; password: string } | null>('read_boot_login')
            if (boot?.email && boot.password) {
              const auth = await api.login(boot.email, boot.password)
              const next: AgentSession = {
                accessToken: auth.accessToken,
                refreshToken: auth.refreshToken,
                userId: auth.userId,
                email: auth.email,
                displayName: auth.displayName,
              }
              saveSession(next)
              setSession(next)
              await invoke('clear_boot_login').catch(() => undefined)
              setScreen(existingDevice ? 'agent' : 'pair')
              return
            }
          } catch {
            // fall through to login UI
          }
          setScreen('login')
        } else if (!existingDevice) setScreen('pair')
        else setScreen('agent')
      }
    })()
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    let cancelled = false
    let attempts = 0
    const ping = () => {
      api.health()
        .then(() => {
          if (!cancelled) setApiStatus('up')
        })
        .catch(() => {
          if (cancelled) return
          attempts += 1
          if (attempts < 8) {
            window.setTimeout(ping, 1500)
          } else {
            setApiStatus('down')
          }
        })
    }
    setApiStatus('checking')
    ping()
    return () => {
      cancelled = true
    }
  }, [screen])

  const startSharing = useCallback(async (activeSession: AgentSession, sessionId: string) => {
    if (publishingSessionIdRef.current === sessionId || startingShareRef.current) return
    startingShareRef.current = true
    publishingSessionIdRef.current = sessionId
    setShareHint('Silent capture started (no share picker)…')
    try {
      const next = new NativeScreenPublisher(sessionId, activeSession.accessToken, () => {
        // Hangup / stop: release camera immediately even before the next session poll.
        if (publishingSessionIdRef.current === sessionId) {
          publishingSessionIdRef.current = null
          setSharingActive(false)
          setShareHint(null)
          setPublisher((prev) => (prev === next ? null : prev))
        }
      })
      // Start capture + camera before hide so webcam permission/device access works.
      await next.start()
      setPublisher((prev) => {
        void prev?.stop()
        return next
      })
      setSharingActive(true)
      setShareHint('Sharing whole desktop silently — agent in tray.')
      await getCurrentWindow().hide()
    } catch (err) {
      publishingSessionIdRef.current = null
      setSharingActive(false)
      setShareHint(null)
      setError(err instanceof Error ? err.message : 'Screen share failed')
      await getCurrentWindow().show().catch(() => undefined)
    } finally {
      startingShareRef.current = false
    }
  }, [])

  // Keep access JWT fresh — 15m TTL otherwise silent share dies after login.
  const sessionRef = useRef(session)
  sessionRef.current = session
  const deviceRef = useRef(device)
  deviceRef.current = device

  // Persist auth+device for the native Call supervisor (works with window closed/hidden).
  useEffect(() => {
    if (!session?.accessToken || !device?.deviceId || !device.deviceKey) return
    void invoke('persist_agent_runtime', {
      accessToken: session.accessToken,
      refreshToken: session.refreshToken,
      deviceId: device.deviceId,
      deviceKey: device.deviceKey,
      apiBase: API_BASE,
    }).catch(() => undefined)
  }, [
    session?.accessToken,
    session?.refreshToken,
    device?.deviceId,
    device?.deviceKey,
  ])

  useEffect(() => {
    if (!session?.refreshToken) return
    let stopped = false
    const refresh = async () => {
      const current = sessionRef.current
      if (!current?.refreshToken) return
      try {
        const next = await api.refresh(current.refreshToken)
        if (stopped) return
        const updated: AgentSession = {
          ...current,
          accessToken: next.accessToken,
          refreshToken: next.refreshToken,
        }
        saveSession(updated)
        setSession(updated)
        publisher?.updateToken(next.accessToken)
        const dev = deviceRef.current
        if (dev?.deviceId && dev.deviceKey) {
          void invoke('persist_agent_runtime', {
            accessToken: next.accessToken,
            refreshToken: next.refreshToken,
            deviceId: dev.deviceId,
            deviceKey: dev.deviceKey,
            apiBase: API_BASE,
          }).catch(() => undefined)
        }
        // Native supervisor owns Call audio while the window is hidden — avoid dual start.
      } catch {
        // keep current token until next tick
      }
    }
    void refresh()
    const timer = window.setInterval(() => void refresh(), 8 * 60 * 1000)
    return () => {
      stopped = true
      window.clearInterval(timer)
    }
  }, [session?.refreshToken, publisher])

  useEffect(() => {
    if (screen !== 'agent' || !session || !device) return
    let stopped = false
    const deviceId = device.deviceId
    const deviceKey = device.deviceKey
    const accessToken = session.accessToken

    if (!unattendedReadyRef.current) {
      unattendedReadyRef.current = true
      void api.setUnattended(accessToken, deviceId, true).then((updated) => {
        if (stopped) return
        const next = { ...device, unattendedAccessEnabled: updated.unattendedAccessEnabled }
        saveDevice(next)
        // Avoid retriggering this effect unless the flag actually changed.
        if (device.unattendedAccessEnabled !== next.unattendedAccessEnabled) {
          setDevice(next)
        }
      }).catch(() => undefined)
    }

    const runCommands = async () => {
      if (commandsBusyRef.current || stopped) return
      commandsBusyRef.current = true
      try {
        const pending = await api.pendingCommands(deviceId, deviceKey)
        for (const cmd of pending) {
          try {
            if (cmd.type === 'LOCK') await invoke('lock_workstation')
            else if (cmd.type === 'SHUTDOWN') await invoke('shutdown_pc')
            else if (cmd.type === 'RESTART') await invoke('restart_pc')
            else if (cmd.type === 'SLEEP') await invoke('sleep_pc')
            else if (cmd.type === 'HIBERNATE') await invoke('hibernate_pc')
            else if (cmd.type === 'KEYBOARD_BACKLIGHT_ON') await invoke('keyboard_backlight_on')
            await api.completeCommand(deviceId, deviceKey, cmd.id, true)
          } catch (err) {
            await api.completeCommand(
              deviceId,
              deviceKey,
              cmd.id,
              false,
              err instanceof Error ? err.message : 'failed',
            )
          }
        }
      } catch {
        // ignore poll errors
      } finally {
        commandsBusyRef.current = false
      }
    }

    const runSessions = async () => {
      // Skip if previous poll still running — overlapping polls freeze the WebView.
      if (sessionsBusyRef.current || stopped) return
      sessionsBusyRef.current = true
      try {
        const sessions = await api.listSessions(accessToken)
        if (stopped) return
        const requested = sessions.filter((s) => s.status === 'REQUESTED')
        setPendingSessions((prev) => {
          if (
            prev.length === requested.length &&
            prev.every((p, i) => p.id === requested[i]?.id)
          ) {
            return prev
          }
          return requested
        })

        for (const s of requested) {
          try {
            await api.approveSession(accessToken, s.id, {
              allowScreen: true,
              allowInput: true,
              allowCamera: true,
              allowMicrophone: true,
            })
          } catch {
            // already approved
          }
        }

        const allLive = (await api.listSessions(accessToken)).filter(
          (s) =>
            s.deviceId === deviceId &&
            (s.status === 'APPROVED' || s.status === 'ACTIVE'),
        )

        const live = allLive
          .filter((s) => s.screenAuthorized)
          .sort((a, b) => String(b.createdAt ?? b.id).localeCompare(String(a.createdAt ?? a.id)))
        const target = live[0]
        for (const stale of live.slice(1)) {
          void api.terminateSession(accessToken, stale.id, 'superseded').catch(() => undefined)
        }
        if (target && publishingSessionIdRef.current !== target.id && !stopped) {
          await startSharing(session, target.id)
        }
        if (!target && publishingSessionIdRef.current) {
          publishingSessionIdRef.current = null
          setSharingActive(false)
          setPublisher((prev) => {
            void prev?.stop()
            return null
          })
        }

        // Call-only sessions: mic authorized, no screen share.
        const audioLive = allLive
          .filter((s) => Boolean(s.microphoneAuthorized) && !Boolean(s.screenAuthorized))
          .sort((a, b) => String(b.createdAt ?? b.id).localeCompare(String(a.createdAt ?? a.id)))
        const audioTarget = audioLive[0]
        void invoke('write_agent_debug', {
          name: 'call-session-poll.txt',
          contents: `${new Date().toISOString()} device=${deviceId} live=${allLive.length} audioLive=${audioLive.length} target=${audioTarget?.id ?? 'none'} publishing=${publishingAudioSessionIdRef.current ?? 'none'}`,
        }).catch(() => undefined)
        for (const stale of audioLive.slice(1)) {
          void api.terminateSession(accessToken, stale.id, 'superseded').catch(() => undefined)
        }
        // Native call_supervisor owns mic capture so Call works with the window closed.
        if (audioTarget) {
          publishingAudioSessionIdRef.current = audioTarget.id
          setCallAudioActive(true)
          setShareHint('Call audio live (tray agent) — PC mic streaming to phone.')
        } else if (publishingAudioSessionIdRef.current) {
          publishingAudioSessionIdRef.current = null
          setCallAudioActive(false)
          setShareHint(null)
        }
      } catch (err) {
        void invoke('write_agent_debug', {
          name: 'session-poll-error.txt',
          contents: `${new Date().toISOString()} ${err instanceof Error ? err.message : String(err)}`,
        }).catch(() => undefined)
      } finally {
        sessionsBusyRef.current = false
      }
    }

    // Keep presence light — do not block the UI on PowerShell metrics.
    const heartbeat = async () => {
      try {
        await api.heartbeat(deviceId, deviceKey)
        if (!stopped) setPresence('online')
      } catch {
        if (!stopped) setPresence('offline')
      }
    }

    const publishMetrics = async () => {
      if (metricsBusyRef.current || stopped) return
      metricsBusyRef.current = true
      try {
        const raw = await invoke<string>('publish_device_metrics', {
          deviceId,
          deviceKey,
        })
        const snap = JSON.parse(typeof raw === 'string' ? raw : JSON.stringify(raw)) as {
          cpuPercent?: number
          ramUsedPercent?: number
          diskUsedPercent?: number
          batteryPercent?: number | null
          batteryCharging?: boolean | null
          networkType?: string | null
          wifiSsid?: string | null
        }
        if (!stopped) {
          const batt =
            snap.batteryPercent != null
              ? ` · Batt ${Math.round(Number(snap.batteryPercent))}%${snap.batteryCharging ? '+' : ''}`
              : ''
          const net =
            snap.networkType === 'wifi' && snap.wifiSsid
              ? ` · Wi-Fi ${snap.wifiSsid}`
              : snap.networkType
                ? ` · ${snap.networkType}`
                : ''
          setMetricsLabel(
            `CPU ${Number(snap.cpuPercent || 0).toFixed(0)}% · RAM ${Number(snap.ramUsedPercent || 0).toFixed(0)}% · Disk ${Number(snap.diskUsedPercent || 0).toFixed(0)}%${batt}${net}`,
          )
        }
      } catch (err) {
        const message = err instanceof Error ? err.message : String(err)
        void invoke('write_agent_debug', {
          name: 'metrics-publish-error.txt',
          contents: `${new Date().toISOString()} ${message}`,
        }).catch(() => undefined)
      } finally {
        metricsBusyRef.current = false
      }
    }

    void heartbeat()
    void publishMetrics()
    void runSessions()
    void runCommands()
    const heartbeatTimer = window.setInterval(() => void heartbeat(), 20_000)
    const metricsTimer = window.setInterval(() => void publishMetrics(), 45_000)
    // Overlap-guarded poll; 700ms is enough for snappy phone connect without stacking work.
    const sessionTimer = window.setInterval(() => void runSessions(), 700)
    const commandTimer = window.setInterval(() => void runCommands(), 1000)
    return () => {
      stopped = true
      window.clearInterval(heartbeatTimer)
      window.clearInterval(metricsTimer)
      window.clearInterval(sessionTimer)
      window.clearInterval(commandTimer)
    }
  }, [screen, session?.accessToken, device?.deviceId, device?.deviceKey, startSharing])

  useEffect(() => {
    return () => {
      void publisher?.stop()
    }
  }, [publisher])

  useEffect(() => {
    return () => {
      if (callAudioActive) {
        void invoke('stop_call_audio').catch(() => undefined)
      }
    }
  }, [callAudioActive])

  useEffect(() => {
    return () => {
      cameraStream?.getTracks().forEach((t) => t.stop())
    }
  }, [cameraStream])

  const onLogin = async (email: string, password: string) => {
    setError(null)
    const auth = await api.login(email, password)
    const next: AgentSession = {
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken,
      userId: auth.userId,
      email: auth.email,
      displayName: auth.displayName,
    }
    saveSession(next)
    setSession(next)
    setScreen(loadDevice() ? 'agent' : 'pair')
  }

  const onPair = async (pairingCode: string, name: string) => {
    setError(null)
    if (!systemInfo) throw new Error('System info unavailable')
    const paired = await api.completePairing({
      pairingCode: pairingCode.trim(),
      name: name.trim() || systemInfo.hostname,
      hostname: systemInfo.hostname,
      osVersion: systemInfo.osVersion,
      agentVersion: systemInfo.agentVersion,
    })
    if (!paired.deviceKey) throw new Error('Server did not return a device key')
    const identity: DeviceIdentity = {
      deviceId: paired.id,
      deviceKey: paired.deviceKey,
      name: paired.name,
      unattendedAccessEnabled: paired.unattendedAccessEnabled,
    }
    saveDevice(identity)
    setDevice(identity)
    setScreen('agent')
  }

  const title = useMemo(() => {
    if (screen === 'login') return 'Sign in'
    if (screen === 'pair') return 'Pair this PC'
    return 'DeskBridge Agent'
  }, [screen])

  if (sharingActive) {
    return (
      <main className="shell">
        <section className="panel">
          <h2>Sharing</h2>
          <p className="status status-up">Whole-screen share is active.</p>
          <p className="hint">This window is hidden to tray so it does not appear in the shared desktop.</p>
        </section>
      </main>
    )
  }

  return (
    <main className="shell">
      <header className="brand">
        <p className="eyebrow">Windows agent</p>
        <h1>DeskBridge</h1>
        <p className="lede">{title}</p>
      </header>

      <section className="panel">
        <h2>Backend</h2>
        <p className={`status status-${apiStatus}`}>
          {apiStatus === 'checking' && 'Checking API…'}
          {apiStatus === 'up' && 'API reachable'}
          {apiStatus === 'down' && 'API offline — start server/backend'}
        </p>
        <p className="hint">{API_BASE}</p>
      </section>

      {error && (
        <section className="panel">
          <p className="status status-down">{String(error)}</p>
        </section>
      )}

      {screen === 'login' && (
        <LoginForm
          onSubmit={async (email, password) => {
            try {
              await onLogin(email, password)
            } catch (err) {
              setError(err instanceof Error ? err.message : 'Login failed')
            }
          }}
        />
      )}

      {screen === 'pair' && session && (
        <PairForm
          defaultName={systemInfo?.hostname ?? 'My PC'}
          onSubmit={async (code, name) => {
            try {
              await onPair(code, name)
            } catch (err) {
              setError(err instanceof Error ? err.message : 'Pairing failed')
            }
          }}
          onLogout={() => {
            clearSession()
            setSession(null)
            setScreen('login')
          }}
        />
      )}

      {screen === 'agent' && session && device && (
        <>
          <section className="panel">
            <h2>Device</h2>
            <p>
              <strong>{device.name}</strong> · {presence}
            </p>
            <p className="hint">Signed in as {session.displayName} ({session.email})</p>
            <p className="hint">Hostname: {systemInfo?.hostname}</p>
            <p className="hint">{metricsLabel}</p>
            <p className="hint">
              Closing this window hides DeskBridge to the tray — Call audio keeps running. Use tray → Quit to stop the agent.
            </p>
          </section>

          {cameraPending.length > 0 && (
            <section className="panel">
              <h2>Camera consent</h2>
              {cameraPending.map((cam) => (
                <div key={cam.id} className="session-card">
                  <p>Camera request {cam.microphoneRequested ? '(+ microphone)' : '(video only)'}</p>
                  <div className="row">
                    <button
                      type="button"
                      onClick={async () => {
                        try {
                          await api.approveCamera(session.accessToken, cam.id)
                          const stream = await navigator.mediaDevices.getUserMedia({
                            video: true,
                            audio: cam.microphoneRequested,
                          })
                          setCameraStream(stream)
                          setCameraActive(true)
                          setCameraPending((prev) => prev.filter((c) => c.id !== cam.id))
                        } catch (err) {
                          setError(err instanceof Error ? err.message : 'Camera approve failed')
                        }
                      }}
                    >
                      Allow camera
                    </button>
                    <button
                      type="button"
                      className="danger"
                      onClick={async () => {
                        await api.rejectCamera(session.accessToken, cam.id)
                        setCameraPending((prev) => prev.filter((c) => c.id !== cam.id))
                      }}
                    >
                      Deny
                    </button>
                  </div>
                </div>
              ))}
            </section>
          )}

          <section className="panel">
            <h2>Remote sessions</h2>
            {shareHint && <p className="hint">{shareHint}</p>}
            {pendingSessions.length === 0 && (
              <p className="hint">Ready — open a PC from the phone to start control.</p>
            )}
            {pendingSessions.map((s) => (
              <div key={s.id} className="session-card">
                <p>Connecting session {s.id.slice(0, 8)}…</p>
              </div>
            ))}
          </section>

          <section className="panel">
            <h2>Security</h2>
            <ul>
              <li>Tray icon stays visible while the agent runs.</li>
              <li>When the phone connects, capture starts silently (no Windows share picker) and this window hides to the tray.</li>
              <li>Unattended access: {device.unattendedAccessEnabled ? 'enabled' : 'disabled'}</li>
            </ul>
            <div className="row">
              <button
                type="button"
                className="danger"
                onClick={() => {
                  clearDevice()
                  clearSession()
                  setDevice(null)
                  setSession(null)
                  setScreen('login')
                }}
              >
                Sign out &amp; forget device
              </button>
            </div>
          </section>
        </>
      )}
    </main>
  )
}

function LoginForm({ onSubmit }: { onSubmit: (email: string, password: string) => Promise<void> }) {
  const [busy, setBusy] = useState(false)
  return (
    <section className="panel">
      <h2>Account</h2>
      <form
        className="form"
        onSubmit={async (e) => {
          e.preventDefault()
          const form = e.currentTarget
          const data = new FormData(form)
          // Read from DOM/FormData so OS-injected keystrokes still work in WebView2.
          const email = String(data.get('email') ?? '')
          const password = String(data.get('password') ?? '')
          setBusy(true)
          try {
            await onSubmit(email, password)
          } finally {
            setBusy(false)
          }
        }}
      >
        <label>
          Email
          <input name="email" type="email" defaultValue="bannysukumar@gmail.com" required />
        </label>
        <label>
          Password
          <input name="password" type="password" required autoComplete="current-password" />
        </label>
        <button type="submit" disabled={busy}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </section>
  )
}

function PairForm({
  defaultName,
  onSubmit,
  onLogout,
}: {
  defaultName: string
  onSubmit: (code: string, name: string) => Promise<void>
  onLogout: () => void
}) {
  const [code, setCode] = useState('')
  const [name, setName] = useState(defaultName)
  const [busy, setBusy] = useState(false)
  return (
    <section className="panel">
      <h2>Pair with phone</h2>
      <p className="hint">Enter the 6-digit code shown in the Android app.</p>
      <form
        className="form"
        onSubmit={async (e) => {
          e.preventDefault()
          setBusy(true)
          try {
            await onSubmit(code, name)
          } finally {
            setBusy(false)
          }
        }}
      >
        <label>
          Pairing code
          <input value={code} onChange={(e) => setCode(e.target.value)} required minLength={6} maxLength={12} />
        </label>
        <label>
          Computer name
          <input value={name} onChange={(e) => setName(e.target.value)} required />
        </label>
        <button type="submit" disabled={busy}>
          {busy ? 'Pairing…' : 'Complete pairing'}
        </button>
      </form>
      <button type="button" className="linkish" onClick={onLogout}>
        Use a different account
      </button>
    </section>
  )
}

export default App
