import React from 'react'
import { NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { dashboardPath } from './ProtectedRoute'

const linksByRole = {
  DINER: [{ label: 'Restaurants', path: '/restaurants' }, { label: 'Reserve a Table', path: '/reserve' }, { label: 'My Reservations', path: '/reservations' }, { label: 'Profile', path: '/profile' }],
  STAFF: [{ label: "Today's Reservations", path: '/today' }, { label: 'Profile', path: '/profile' }],
  OWNER: [{ label: "Today's Reservations", path: '/today' }, { label: 'Menu', path: '/menu' }, { label: 'Reports', path: '/reports' }, { label: 'Floor Plan', path: '/floor-plan' }, { label: 'Tables', path: '/tables' }, { label: 'Profile', path: '/profile' }],
  ADMIN: [{ label: 'Restaurant applications', path: '/admin' }, { label: 'Profile', path: '/profile' }],
}

export default function Navbar() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const initials = (user.fullName || 'TableTap')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0])
    .join('')
    .toUpperCase()

  async function handleLogout() {
    try { await logout() } catch { /* Local session is cleared by AuthContext even if the request fails. */ }
    navigate('/login', { replace: true })
  }

  return (
    <header className="navbar">
      <div className="brand-group">
        <NavLink className="brand" to={dashboardPath(user.role)} aria-label="TableTap home">
          <span className="brand-mark">T</span><span className="brand-wordmark">TableTap</span>
        </NavLink>
        <span className="nav-role">{user.role.toLowerCase()}</span>
      </div>
      <nav className="nav-links" aria-label="Main navigation">
        {(linksByRole[user.role] || []).map((link) => <NavLink key={link.path} to={link.path}>{link.label}</NavLink>)}
      </nav>
      <div className="nav-user">
        <span className="nav-avatar" aria-hidden="true">{initials}</span>
        <span className="nav-name">{user.fullName}</span>
        <button className="button button-quiet button-small" onClick={handleLogout}>Log out</button>
      </div>
    </header>
  )
}
