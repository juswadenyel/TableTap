import React, { useEffect, useState } from 'react'
import client from '../api/client'
import { useSearchParams } from 'react-router-dom'

function message(error) { return error.response?.data?.message || 'Something went wrong. Please try again.' }
function localDate(date = new Date()) { const d = new Date(date); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10) }

export function ReservePage() {
  const [searchParams] = useSearchParams()
  const [restaurantId, setRestaurantId] = useState(searchParams.get('restaurantId') || '')
  const [restaurants, setRestaurants] = useState([])
  const [floorPlans, setFloorPlans] = useState([])
  const [date, setDate] = useState(localDate())
  const [time, setTime] = useState('18:00')
  const [partySize, setPartySize] = useState(2)
  const [tables, setTables] = useState([])
  const [selected, setSelected] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const futureSlot = (day, hour) => !!day && !!hour && new Date(day + 'T' + hour) > new Date()

  useEffect(() => { client.get('/api/restaurants').then(({ data }) => setRestaurants(data)).catch(() => setError('Restaurants could not be loaded.')) }, [])
  useEffect(() => {
    if (!restaurantId || !futureSlot(date, time)) { setFloorPlans([]); return }
    client.get('/api/restaurants/' + restaurantId + '/floor-plan', { params: { date, time, partySize } })
      .then(({ data }) => setFloorPlans(data)).catch(() => setFloorPlans([]))
  }, [restaurantId, date, time, partySize])

  async function search(event) {
    event?.preventDefault()
    setError(''); setNotice(''); setTables([]); setSelected('')
    if (!restaurantId) { setError('Choose a restaurant first.'); return }
    if (!futureSlot(date, time)) { setError('Choose a date and time in the future.'); return }
    setLoading(true)
    try {
      const { data } = await client.get('/api/availability', { params: { date, time, partySize, restaurantId } })
      setTables(data)
      if (!data.length) setNotice('No tables available for that time. Try a different date, time or party size.')
    } catch (e) { setError(message(e)) } finally { setLoading(false) }
  }

  async function book() {
    if (!selected || !futureSlot(date, time)) { setError('Choose a future date and time and an available table.'); return }
    setLoading(true); setError('')
    try {
      const { data: reservation } = await client.post('/api/reservations', { date, time, partySize: Number(partySize), tableId: selected })
      if (reservation.paymentUrl) {
        window.location.assign(reservation.paymentUrl)
        return
      }
      setNotice(reservation.paymentMessage || 'Reservation request sent. The restaurant must accept it before it is confirmed. Check My Reservations for its status.')
      setTables([]); setSelected('')
      if (restaurantId && futureSlot(date, time)) {
        const { data } = await client.get('/api/restaurants/' + restaurantId + '/floor-plan', { params: { date, time, partySize } })
        setFloorPlans(data)
      }
    } catch (e) {
      setError(message(e))
      if (e.response?.status === 409) setNotice('That table was just requested. Search again for current availability.')
    } finally { setLoading(false) }
  }

  function chooseTable(table) {
    if (!table.available) return
    if (tables.some(option => option.tableId === table.id)) setSelected(table.id)
    else setNotice('Check availability first to select an open table.')
  }

  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Reservations</span><h1>Find your table</h1><p>Choose a restaurant and time to see its floor plan and open tables.</p></header>
    <form className="panel form-grid" onSubmit={search}>
      <label>Restaurant<select value={restaurantId} onChange={e => { setRestaurantId(e.target.value); setTables([]); setSelected('') }} required><option value="">Choose a restaurant</option>{restaurants.map(r => <option key={r.id} value={r.id}>{r.name}</option>)}</select></label>
      <label>Date<input type="date" min={localDate()} value={date} onChange={e => { setDate(e.target.value); setTables([]); setSelected('') }} required /></label>
      <label>Time<input type="time" value={time} onChange={e => { setTime(e.target.value); setTables([]); setSelected('') }} required /></label>
      <label>Party size<input type="number" min="1" value={partySize} onChange={e => { setPartySize(e.target.value); setTables([]); setSelected('') }} required /></label>
      <button className="button button-primary" disabled={loading}>{loading ? 'Checking...' : 'Check availability'}</button>
    </form>
    {error && <p className="inline-error" role="alert">{error}</p>}{notice && <p className="notice" role="status">{notice}</p>}
    {!!floorPlans.length && <section className="panel booking-floor-section">
      <h2>Floor plan · {date} at {time}</h2><p className="muted">Green tables are open for your party size. Muted tables are reserved or too small.</p>
      <div className="booking-floorplans">{floorPlans.map(plan => <div className="public-floorplan" key={plan.id}><strong>{plan.name}</strong><div className="floor-grid public-floor-grid">
        {Array.from({ length: 48 }, (_, i) => {
          const x = i % 8, y = Math.floor(i / 8)
          const table = plan.tables.find(t => t.x === x && t.y === y)
          const available = table?.available === true
          return <div className="floor-cell" key={i}>{table && <button type="button" disabled={!available} aria-label={'Table ' + table.tableNumber + (available ? ', available' : ', unavailable') + ', seats ' + table.capacity} onClick={() => chooseTable(table)} className={'floor-table table-shape-' + (table.shape || 'SQUARE').toLowerCase() + (available ? ' floor-table-available' : ' floor-table-unavailable') + (selected === table.id ? ' floor-table-selected' : '')}>{table.tableNumber}<small>{table.capacity} seats</small></button>}</div>
        })}
      </div></div>)}</div>
      <div className="floor-legend"><span><i className="legend-open" /> Available</span><span><i className="legend-busy" /> Reserved / too small</span></div>
    </section>}
    {!!tables.length && <section className="panel"><h2>Available tables</h2><div className="table-options">{tables.map(t => <button type="button" className={'table-option ' + (selected === t.tableId ? 'selected' : '')} key={t.tableId} onClick={() => setSelected(t.tableId)}><strong>Table {t.tableNumber}</strong><span>Seats up to {t.capacity}</span></button>)}</div><button className="button button-primary" onClick={book} disabled={!selected || loading}>{loading ? 'Sending request...' : 'Request reservation'}</button></section>}
  </main>
}
export function ReservationsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [paymentToast, setPaymentToast] = useState(null)
  const [busy, setBusy] = useState('')
  const [editId, setEditId] = useState('')
  const [form, setForm] = useState({ date: localDate(), time: '18:00', partySize: 2 })
  async function load() {
    setLoading(true)
    try { const { data } = await client.get('/api/reservations/me'); setItems(data); setError('') }
    catch (e) { setError(message(e)) } finally { setLoading(false) }
  }
  useEffect(() => { load() }, [])
  useEffect(() => {
    const paymentResult = searchParams.get('payment')
    if (paymentResult !== 'success' && paymentResult !== 'failed') return
    setPaymentToast(paymentResult)
    setSearchParams(current => {
      const next = new URLSearchParams(current)
      next.delete('payment')
      return next
    }, { replace: true })
  }, [searchParams, setSearchParams])
  useEffect(() => {
    if (!paymentToast) return
    const timeoutId = window.setTimeout(() => setPaymentToast(null), 8000)
    return () => window.clearTimeout(timeoutId)
  }, [paymentToast])
  function beginEdit(item) { setEditId(item.reservationId); setForm({ date: item.date, time: item.time, partySize: item.partySize }) }
  async function saveEdit(e) {
    e.preventDefault(); setBusy(editId); setError('')
    try { await client.put('/api/reservations/' + editId, { ...form, partySize: Number(form.partySize) }); setEditId(''); await load() }
    catch (e2) { setError(message(e2)) } finally { setBusy('') }
  }
  async function cancel(id) {
    setBusy(id); setError('')
    try { await client.post('/api/reservations/' + id + '/cancel'); await load() }
    catch (e) { setError(message(e)) } finally { setBusy('') }
  }
  async function retryPayment(id) {
    setBusy(id); setError(''); setNotice('')
    try {
      const { data } = await client.post('/api/reservations/' + id + '/payment/retry')
      if (data.paymentUrl) {
        window.location.assign(data.paymentUrl)
        return
      }
      setNotice(data.paymentMessage || 'Checkout is unavailable. Your reservation remains saved; please try again shortly.')
      await load()
    } catch (e) { setError(message(e)) } finally { setBusy('') }
  }
  if (loading) return <main className="content-page"><p>Loading reservations...</p></main>
  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Your account</span><h1>My reservations</h1></header>
    {paymentToast && <aside className={'payment-return-toast payment-return-toast-' + paymentToast}
      role={paymentToast === 'failed' ? 'alert' : 'status'}>
      <div>
        <strong>{paymentToast === 'success' ? 'Payment submitted successfully' : 'Payment was not completed'}</strong>
        <p>{paymentToast === 'success'
          ? 'Xendit is confirming the payment. Your reservation status will update when confirmation arrives.'
          : 'The checkout was cancelled or failed. You can retry from the payment details below.'}</p>
      </div>
      <button type="button" className="payment-return-dismiss" onClick={() => setPaymentToast(null)}>Dismiss</button>
    </aside>}
    {error && <p className="inline-error" role="alert">{error}</p>}{notice && <p className="notice" role="status">{notice}</p>}
    {!items.length && !error && <section className="panel empty-state">You don't have any reservations yet.</section>}
    <div className="reservation-list">{items.map(item => {
      const pending = item.status === 'PENDING_CONFIRMATION'
      const editable = pending || item.status === 'BOOKED'
      const cancelled = item.status === 'CANCELLED'
      const hasPayment = !cancelled && item.paymentStatus && item.paymentStatus !== 'NOT_REQUIRED'
      return <article className="panel reservation-card" key={item.reservationId}>
        <div><span className={'status-badge ' + item.status.toLowerCase()}>{item.status.replaceAll('_', ' ')}</span>
          <h2>Table {item.tableNumber}</h2><p>{item.date} at {item.time} · {item.partySize} guests</p>
          {pending && <p className="muted">Waiting for the restaurant to accept your request.</p>}
          {item.status === 'BOOKED' && <p className="muted">Confirmed. Please arrive within 20 minutes of your reservation time.</p>}
        </div>
        {editable && <div className="card-actions">
          <button className="button button-secondary" onClick={() => beginEdit(item)}>Modify</button>
          <button className="button button-quiet" onClick={() => cancel(item.reservationId)} disabled={busy === item.reservationId}>Cancel request</button>
        </div>}
        {hasPayment && <section className="reservation-payment" aria-label="Deposit payment">
          <div>
            <strong>Deposit payment</strong>
            <p className={'payment-status payment-status-' + item.paymentStatus.toLowerCase()}>{item.paymentStatus}</p>
            {item.paymentMessage && <p className="muted">{item.paymentMessage}</p>}
          </div>
          {item.paymentStatus === 'PENDING' && item.paymentUrl && <a className="button button-primary" href={item.paymentUrl}>Continue to payment</a>}
          {item.paymentStatus === 'FAILED' && <button className="button button-primary" onClick={() => retryPayment(item.reservationId)} disabled={busy === item.reservationId}>
            {busy === item.reservationId ? 'Preparing checkout...' : 'Retry payment'}
          </button>}
        </section>}
        {editId === item.reservationId && <form className="edit-reservation form-grid" onSubmit={saveEdit}>
          <p>This keeps Table {item.tableNumber} while checking its capacity and availability.</p>
          <label>Date<input type="date" min={localDate()} value={form.date} onChange={e => setForm({ ...form, date: e.target.value })} required /></label>
          <label>Time<input type="time" value={form.time} onChange={e => setForm({ ...form, time: e.target.value })} required /></label>
          <label>Party size<input type="number" min="1" value={form.partySize} onChange={e => setForm({ ...form, partySize: e.target.value })} required /></label>
          <button className="button button-primary" disabled={busy === item.reservationId}>Save changes</button>
          <button type="button" className="button button-quiet" onClick={() => setEditId('')}>Close</button>
        </form>}
      </article>
    })}</div>
  </main>
}
export function TodayPage() {
  const [date, setDate] = useState(localDate())
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState('')
  async function load() {
    setLoading(true); setError('')
    try { const { data } = await client.get('/api/reservations', { params: { date } }); setItems(data) }
    catch (e) { setError(message(e)) } finally { setLoading(false) }
  }
  useEffect(() => { load() }, [date])
  async function update(item, status) {
    setBusy(item.reservationId); setError('')
    try { await client.patch('/api/reservations/' + item.reservationId + '/status', { status }); await load() }
    catch (e) { setError(message(e)) } finally { setBusy('') }
  }
  const filtered = statusFilter === 'ALL' ? items : items.filter(item => item.status === statusFilter)
  const statuses = ['PENDING_CONFIRMATION', 'BOOKED', 'SEATED', 'COMPLETED', 'NO_SHOW', 'CANCELLED']
  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Operations</span><h1>Daily reservations</h1><p>Accept requests, seat arrivals, and track no-shows.</p></header>
    <section className="panel form-grid date-filter">
      <label>Reservation date<input type="date" value={date} onChange={e => setDate(e.target.value)} /></label>
      <label>Status<select value={statusFilter} onChange={e => setStatusFilter(e.target.value)}><option value="ALL">All statuses</option>{statuses.map(status => <option key={status} value={status}>{status.replaceAll('_', ' ')}</option>)}</select></label>
    </section>
    {error && <p className="inline-error" role="alert">{error}</p>}
    {loading ? <p>Loading reservations...</p> : !filtered.length ? <p className="panel empty-state">No reservations match this day and status.</p> : <div className="table-scroll"><table className="data-table">
      <thead><tr><th>Time</th><th>Table</th><th>Party</th><th>Status</th><th>Actions</th></tr></thead>
      <tbody>{filtered.map(item => <tr key={item.reservationId}>
        <td>{item.time}</td><td>{item.tableNumber}</td><td>{item.partySize}</td>
        <td><span className={'status-badge ' + item.status.toLowerCase()}>{item.status.replaceAll('_', ' ')}</span></td>
        <td><div className="card-actions">
          {item.status === 'PENDING_CONFIRMATION' && <>
            <button className="button button-small button-primary" disabled={!!busy} onClick={() => update(item, 'BOOKED')}>Accept</button>
            <button className="button button-small button-quiet" disabled={!!busy} onClick={() => update(item, 'CANCELLED')}>Decline</button>
          </>}
          {item.status === 'BOOKED' && <>
            <button className="button button-small button-primary" disabled={!!busy} onClick={() => update(item, 'SEATED')}>Seat</button>
            <button className="button button-small button-quiet" disabled={!!busy} onClick={() => update(item, 'CANCELLED')}>Cancel</button>
          </>}
          {item.status === 'SEATED' && <button className="button button-small button-primary" disabled={!!busy} onClick={() => update(item, 'COMPLETED')}>Complete</button>}
        </div>{item.status === 'BOOKED' && <small className="muted">Auto no-show 20 minutes after reservation time if not seated.</small>}</td>
      </tr>)}</tbody></table></div>}
  </main>
}
