import { useEffect, useState } from 'react'
import './App.css'

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? 'http://127.0.0.1:8080/api/v1'

type Health = {
  status?: string
  service?: string
  timestamp?: string
}

type AuthResponse = {
  accessToken: string
  email: string
  displayName: string
  roles: string[]
}

type Stats = {
  totalUsers: number
  registeredComputers: number
  onlineDevices: number
  activeSessions: number
}

type AuditLog = {
  id: string
  actorUserId?: string
  action: string
  resourceType?: string
  resourceId?: string
  createdAt?: string
}

function App() {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem('deskbridge.admin.token'))
  const [email, setEmail] = useState('admin@example.com')
  const [password, setPassword] = useState('')
  const [health, setHealth] = useState<Health | null>(null)
  const [stats, setStats] = useState<Stats | null>(null)
  const [logs, setLogs] = useState<AuditLog[]>([])
  const [users, setUsers] = useState<Array<{ id: string; email: string; displayName: string; enabled: boolean }>>([])
  const [devices, setDevices] = useState<Array<{ id: string; name: string; status: string; ownerId: string }>>([])
  const [error, setError] = useState<string | null>(null)
  const [userLabel, setUserLabel] = useState(localStorage.getItem('deskbridge.admin.user') ?? '')

  useEffect(() => {
    let cancelled = false
    fetch(`${API_BASE}/health`)
      .then(async (res) => {
        if (!res.ok) throw new Error(`HTTP ${res.status}`)
        return res.json() as Promise<Health>
      })
      .then((data) => {
        if (!cancelled) {
          setHealth(data)
        }
      })
      .catch((err: Error) => {
        if (!cancelled) setError(err.message)
      })
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    if (!token) return
    let cancelled = false
    const headers = { Authorization: `Bearer ${token}` }
    Promise.all([
      fetch(`${API_BASE}/admin/stats`, { headers }).then(async (res) => {
        if (!res.ok) throw new Error(`stats HTTP ${res.status}`)
        return res.json() as Promise<Stats>
      }),
      fetch(`${API_BASE}/admin/audit-logs`, { headers }).then(async (res) => {
        if (!res.ok) throw new Error(`audit HTTP ${res.status}`)
        return res.json() as Promise<AuditLog[]>
      }),
      fetch(`${API_BASE}/admin/users`, { headers }).then(async (res) => {
        if (!res.ok) throw new Error(`users HTTP ${res.status}`)
        return res.json() as Promise<Array<{ id: string; email: string; displayName: string; enabled: boolean }>>
      }),
      fetch(`${API_BASE}/admin/devices`, { headers }).then(async (res) => {
        if (!res.ok) throw new Error(`devices HTTP ${res.status}`)
        return res.json() as Promise<Array<{ id: string; name: string; status: string; ownerId: string }>>
      }),
    ])
      .then(([nextStats, nextLogs, nextUsers, nextDevices]) => {
        if (!cancelled) {
          setStats(nextStats)
          setLogs(nextLogs)
          setUsers(nextUsers)
          setDevices(nextDevices)
          setError(null)
        }
      })
      .catch((err: Error) => {
        if (!cancelled) setError(err.message)
      })
    return () => {
      cancelled = true
    }
  }, [token])

  const login = async () => {
    setError(null)
    const res = await fetch(`${API_BASE}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    })
    if (!res.ok) {
      setError(await res.text())
      return
    }
    const body = (await res.json()) as AuthResponse
    if (!body.roles?.includes('ADMIN')) {
      setError('This account is not an admin')
      return
    }
    localStorage.setItem('deskbridge.admin.token', body.accessToken)
    localStorage.setItem('deskbridge.admin.user', body.displayName || body.email)
    setToken(body.accessToken)
    setUserLabel(body.displayName || body.email)
  }

  const logout = () => {
    localStorage.removeItem('deskbridge.admin.token')
    localStorage.removeItem('deskbridge.admin.user')
    setToken(null)
    setUserLabel('')
  }

  if (!token) {
    return (
      <div className="login-wrap">
        <form
          className="login-card"
          onSubmit={(e) => {
            e.preventDefault()
            void login()
          }}
        >
          <p className="eyebrow">DeskBridge</p>
          <h1>Admin sign in</h1>
          <label>
            Email
            <input value={email} onChange={(e) => setEmail(e.target.value)} type="email" required />
          </label>
          <label>
            Password
            <input value={password} onChange={(e) => setPassword(e.target.value)} type="password" required />
          </label>
          {error && <p className="error">{error}</p>}
          <button type="submit">Sign in</button>
          <p className="muted">Uses bootstrap admin from `.env` / `ADMIN_BOOTSTRAP_*`.</p>
        </form>
      </div>
    )
  }

  return (
    <div className="layout">
      <aside className="sidebar">
        <div className="logo">DeskBridge</div>
        <nav>
          <a className="active" href="#overview">Overview</a>
          <a href="#users">Users</a>
          <a href="#devices">Devices</a>
          <a href="#sessions">Sessions</a>
          <a href="#security">Security</a>
          <a href="#logs">Audit logs</a>
        </nav>
        <button type="button" className="logout" onClick={logout}>Log out</button>
      </aside>

      <main>
        <header className="top">
          <div>
            <p className="eyebrow">Admin console</p>
            <h1>Operations overview</h1>
            <p className="muted">Signed in as {userLabel}</p>
          </div>
          <span className={`pill ${error && !health ? 'down' : 'up'}`}>
            {health?.status === 'UP' ? 'API linked' : 'API status unknown'}
          </span>
        </header>

        <section className="grid" id="overview">
          <article>
            <h2>Backend health</h2>
            {health ? (
              <dl>
                <div><dt>Status</dt><dd>{health.status}</dd></div>
                <div><dt>Service</dt><dd>{health.service}</dd></div>
                <div><dt>Checked</dt><dd>{health.timestamp}</dd></div>
              </dl>
            ) : (
              <p className="muted">{error ?? 'Loading…'}</p>
            )}
          </article>
          <article id="stats">
            <h2>Live statistics</h2>
            {stats ? (
              <dl>
                <div><dt>Users</dt><dd>{stats.totalUsers}</dd></div>
                <div><dt>Computers</dt><dd>{stats.registeredComputers}</dd></div>
                <div><dt>Online</dt><dd>{stats.onlineDevices}</dd></div>
                <div><dt>Sessions</dt><dd>{stats.activeSessions}</dd></div>
              </dl>
            ) : (
              <p className="muted">Requires Mongo-backed API + ADMIN role.</p>
            )}
            {error && <p className="error">{error}</p>}
          </article>
          <article id="users">
            <h2>Users</h2>
            {users.length === 0 && <p className="muted">No users loaded.</p>}
            <ul>
              {users.slice(0, 10).map((u) => (
                <li key={u.id}>{u.displayName || u.email} · {u.enabled ? 'enabled' : 'disabled'}</li>
              ))}
            </ul>
          </article>
          <article id="devices">
            <h2>Devices</h2>
            {devices.length === 0 && <p className="muted">No devices loaded.</p>}
            <ul>
              {devices.slice(0, 10).map((d) => (
                <li key={d.id}>{d.name} · {d.status}</li>
              ))}
            </ul>
          </article>
          <article id="logs">
            <h2>Recent audit logs</h2>
            {logs.length === 0 && <p className="muted">No audit events loaded.</p>}
            <ul>
              {logs.slice(0, 8).map((log) => (
                <li key={log.id}>{log.action} · {log.resourceType}/{log.resourceId}</li>
              ))}
            </ul>
          </article>
          <article id="security">
            <h2>Security posture</h2>
            <ul>
              <li>JWT access + refresh rotation</li>
              <li>Pairing codes expire</li>
              <li>Camera/mic never auto-granted</li>
            </ul>
          </article>
        </section>
      </main>
    </div>
  )
}

export default App
