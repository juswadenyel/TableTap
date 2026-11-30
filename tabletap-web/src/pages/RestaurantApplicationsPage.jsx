import React, { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

export default function RestaurantApplicationsPage({ admin = false }) {
  const [items, setItems] = useState([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(null)
  const load = () => client.get(admin ? '/api/admin/restaurant-applications' : '/api/restaurant-applications/me').then(({ data }) => setItems(data)).catch(() => setError('Could not load restaurant applications.'))
  useEffect(() => { load() }, [admin])
  async function review(id, approve) {
    setBusy(id); setError('')
    try { await client.patch(`/api/admin/restaurant-applications/${id}`, { approve }); await load() }
    catch { setError('Could not review this application.') }
    finally { setBusy(null) }
  }
  return <main className="page-shell"><section className="content-card">
    <p className="eyebrow">{admin ? 'ADMINISTRATION' : 'RESTAURANT OWNER'}</p>
    <h1>{admin ? 'Restaurant applications' : 'Application status'}</h1>
    {!admin && <p>We will review your restaurant details. Once approved, sign in again to access owner tools.</p>}
    {error && <p className="form-alert" role="alert">{error}</p>}
    {!items.length && <p>{admin ? 'There are no pending applications.' : 'No application found.'}</p>}
    {items.map((app) => <article className="application-card" key={app.id}>
      <h2>{app.restaurantName}</h2><p>{app.address}</p>{app.description && <p>{app.description}</p>}
      {admin && <p>Applicant: {app.applicantName} · {app.applicantEmail}</p>}
      <p>Status: <strong>{app.status}</strong></p>
      {admin && app.status === 'PENDING' && <div className="button-row"><button className="button button-primary" disabled={busy === app.id} onClick={() => review(app.id, true)}>Approve</button><button className="button button-quiet" disabled={busy === app.id} onClick={() => review(app.id, false)}>Reject</button></div>}
    </article>)}
    {!admin && <p><Link to="/diner">Return to TableTap</Link></p>}
  </section></main>
}
