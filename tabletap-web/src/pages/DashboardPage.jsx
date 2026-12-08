import React from 'react'
import { useEffect, useState } from 'react'
import client from '../api/client'
import { Link } from 'react-router-dom'

const dashboardCopy = {
  DINER: { eyebrow: 'Your TableTap', title: 'A seat is waiting.' },
  STAFF: { eyebrow: 'Service overview', title: 'Your shift starts here.' },
  OWNER: { eyebrow: 'Restaurant overview', title: 'Your floor, at a glance.' },
}
const dashboardActions = {
  DINER: [
    { label: 'Reserve a table', description: 'Find a place for your next meal.', path: '/reserve' },
    { label: 'View my reservations', description: 'Review and manage upcoming visits.', path: '/reservations' },
  ],
  STAFF: [
    { label: "Today's reservations", description: 'Keep service moving throughout the shift.', path: '/today' },
  ],
  OWNER: [
    { label: "Today's reservations", description: 'Manage arrivals and keep the floor on track.', path: '/today' },
    { label: 'Reservation reports', description: 'Understand booking trends and busy hours.', path: '/reports' },
    { label: 'Manage tables', description: 'Update table capacity and availability.', path: '/tables' },
    { label: 'Edit floor plan', description: 'Arrange tables to match your dining room.', path: '/floor-plan' },
  ],
}

export default function DashboardPage({ role }) {
  const [dashboard, setDashboard] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    client.get(`/api/dashboard/${role.toLowerCase()}`)
      .then(({ data }) => { if (active) setDashboard(data) })
      .catch((requestError) => {
        if (active && requestError.response?.status !== 401) {
          setError(requestError.response?.data?.message || 'Dashboard could not be loaded. Please try again.')
        }
      })
    return () => { active = false }
  }, [role])

  const copy = dashboardCopy[role]
  return (
    <main className="dashboard-page">
      <section className="dashboard-hero">
        <span className="eyebrow">{copy.eyebrow}</span>
        <h1>{dashboard?.welcomeMessage || copy.title}</h1>
        <p>Your TableTap tools are ready when you are.</p>
        <div className="hero-stamp" aria-hidden="true">{role === 'DINER' ? 'DINING\nMADE EASY' : role === 'STAFF' ? 'SERVICE\nIN SYNC' : 'YOUR PLACE\nYOUR PACE'}</div>
      </section>
      <section className="feature-section">
        <div className="section-heading"><div><span className="eyebrow">At your fingertips</span><h2>What you can do</h2></div><span className="role-pill">{role}</span></div>
        {error && <p className="form-alert" role="alert">{error}</p>}
        {!dashboard && !error && <p className="muted">Loading your dashboard…</p>}
        {dashboard && <>
          <div className="metric-grid">{Object.entries(dashboard.metrics || {}).map(([key, value]) => <article className="metric-card" key={key}><strong>{value}</strong><span>{key.replace(/([A-Z])/g, ' $1')}</span></article>)}</div>
          <div className="dashboard-actions">{dashboardActions[role].map((action, index) => <Link className="dashboard-action-card" key={action.path} to={action.path}>
            <span className="dashboard-action-number">{String(index + 1).padStart(2, '0')}</span>
            <span className="dashboard-action-copy"><strong>{action.label}</strong><small>{action.description}</small></span>
            <span className="dashboard-action-arrow" aria-hidden="true">→</span>
          </Link>)}</div>
        </>}
      </section>
    </main>
  )
}
