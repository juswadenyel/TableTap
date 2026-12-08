import React, { useEffect, useState } from 'react'
import client from '../api/client'
import { Link, useSearchParams } from 'react-router-dom'

function message(error) { return error.response?.data?.message || 'Something went wrong. Please try again.' }
function localDate(date = new Date()) { const d = new Date(date); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10) }
const paymentLabels = { PENDING: 'Pending', PAID: 'Paid', FAILED: 'Failed' }
function hasPayment(item) { return Boolean(paymentLabels[item.paymentStatus]) }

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
  const [availabilityChecked, setAvailabilityChecked] = useState(false)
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
    setAvailabilityChecked(false)
    if (!restaurantId) { setError('Choose a restaurant first.'); return }
    if (!futureSlot(date, time)) { setError('Choose a date and time in the future.'); return }
    setLoading(true)
    try {
      const { data } = await client.get('/api/availability', { params: { date, time, partySize, restaurantId } })
      setTables(data)
      setAvailabilityChecked(true)
      if (!data.length) setNotice('No tables available for that time. Try a different date, time or party size.')
    } catch (e) { setError(message(e)) } finally { setLoading(false) }
  }

  async function book() {
    if (!selected || !futureSlot(date, time)) { setError('Choose a future date and time and an available table.'); return }
    setLoading(true); setError('')
    try {
      const { data } = await client.post('/api/reservations', { date, time, partySize: Number(partySize), tableId: selected })
      if (data.paymentUrl) {
        window.location.assign(data.paymentUrl)
        return
      }
      setNotice(data.paymentMessage || (data.status === 'PENDING_PAYMENT'
        ? 'Your reservation is waiting for deposit payment. You can retry from My Reservations.'
        : 'Reservation confirmed. Check My Reservations for its details.'))
      setTables([]); setSelected(''); setAvailabilityChecked(false)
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
    <header className="reservation-hero">
      <span className="eyebrow">A better table awaits</span>
      <h1>Find your table</h1>
      <p>Good food starts with a place around the table.</p>
    </header>
    <ol className="reservation-steps" aria-label="Reservation steps">
      <li className={availabilityChecked ? 'is-complete' : 'is-current'}><span>Step 1</span><strong>Date &amp; party</strong></li>
      <li className={availabilityChecked ? selected ? 'is-complete' : 'is-current' : ''}><span>Step 2</span><strong>Select a table</strong></li>
      <li className={selected ? 'is-current' : ''}><span>Step 3</span><strong>Confirm reservation</strong></li>
    </ol>
    <form className="panel form-grid reservation-search" onSubmit={search}>
      <div className="reservation-search-heading"><span className="eyebrow">Your next dining experience</span><h2>Make a reservation</h2><p>Select a restaurant, date, and party size to find an available table.</p></div>
      <label>Restaurant<select value={restaurantId} onChange={e => { setRestaurantId(e.target.value); setTables([]); setSelected(''); setAvailabilityChecked(false) }} required><option value="">Choose a restaurant</option>{restaurants.map(r => <option key={r.id} value={r.id}>{r.name}</option>)}</select></label>
      <label>Date<input type="date" min={localDate()} value={date} onChange={e => { setDate(e.target.value); setTables([]); setSelected(''); setAvailabilityChecked(false) }} required /></label>
      <label>Time<input type="time" value={time} onChange={e => { setTime(e.target.value); setTables([]); setSelected(''); setAvailabilityChecked(false) }} required /></label>
      <label>People<input type="number" min="1" value={partySize} onChange={e => { setPartySize(e.target.value); setTables([]); setSelected(''); setAvailabilityChecked(false) }} required /></label>
      <button className="button button-primary" disabled={loading}>{loading ? 'Finding tables…' : 'Find a table'}</button>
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
  const [paymentDialog, setPaymentDialog] = useState('')
  const [paymentReservationId, setPaymentReservationId] = useState('')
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
    const payment = searchParams.get('payment')
    if (payment === 'success') {
      setPaymentDialog('verifying')
      setPaymentReservationId(searchParams.get('reservationId') || '')
    }
    if (payment === 'failed') {
      setPaymentDialog('failed')
      setPaymentReservationId('')
    }
    if (payment !== null) {
      const cleanParams = new URLSearchParams(searchParams)
      cleanParams.delete('payment')
      cleanParams.delete('reservationId')
      setSearchParams(cleanParams, { replace: true })
    }
  }, [searchParams, setSearchParams])
  useEffect(() => {
    if (paymentDialog !== 'verifying') return
    let cancelled = false
    let timer
    let attempts = 0
    async function verifyPayment() {
      if (!paymentReservationId) {
        setPaymentDialog('pending')
        return
      }
      try {
        const { data } = await client.get('/api/reservations/me')
        if (cancelled) return
        setItems(data)
        const reservation = data.find(item => item.reservationId === paymentReservationId)
        if (reservation?.status === 'BOOKED') {
          setPaymentDialog('confirmed')
          return
        }
      } catch (e) {
        if (cancelled) return
        setError(message(e))
        setPaymentDialog('pending')
        return
      }
      attempts += 1
      if (attempts >= 12) {
        setPaymentDialog('pending')
        return
      }
      timer = window.setTimeout(verifyPayment, 1500)
    }
    verifyPayment()
    return () => {
      cancelled = true
      window.clearTimeout(timer)
    }
  }, [paymentDialog, paymentReservationId])
  useEffect(() => {
    if (paymentDialog !== 'confirmed') return
    const timer = window.setTimeout(() => setPaymentDialog(''), 3500)
    return () => window.clearTimeout(timer)
  }, [paymentDialog])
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
    setBusy(id); setError('')
    try {
      const { data } = await client.post('/api/reservations/' + id + '/payment/retry')
      if (data.paymentUrl) {
        window.location.assign(data.paymentUrl)
        return
      }
      setError(data.paymentMessage || 'Payment checkout is not available. Please try again.')
      await load()
      setError(data.paymentMessage || 'Payment checkout is not available. Please try again.')
    } catch (e) { setError(message(e)) } finally { setBusy('') }
  }
  if (loading) return <main className="content-page"><p>Loading reservations...</p></main>
  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Your account</span><h1>My reservations</h1></header>
    {error && <p className="inline-error" role="alert">{error}</p>}
    {!items.length && !error && <section className="panel empty-state">You don't have any reservations yet.</section>}
    <div className="reservation-list">{items.map(item => {
      const pending = item.status === 'PENDING_PAYMENT'
      const editable = pending || item.status === 'BOOKED'
      const showPayment = item.status !== 'CANCELLED' && hasPayment(item)
      const canPay = pending && ['PENDING', 'FAILED'].includes(item.paymentStatus)
      return <article className="panel reservation-card" key={item.reservationId}>
        <div><span className={'status-badge ' + item.status.toLowerCase()}>{item.status.replaceAll('_', ' ')}</span>
          {item.restaurantName && <p className="reservation-restaurant-line"><span>Restaurant</span>{item.restaurantId ? <Link to={`/restaurants/${item.restaurantId}`}>{item.restaurantName}</Link> : item.restaurantName}</p>}
          <h2>Table {item.tableNumber}</h2><p>{item.date} at {item.time} · {item.partySize} guests</p>
          {pending && <p className="muted">Complete your deposit to confirm this reservation.</p>}
          {item.status === 'BOOKED' && <p className="muted">Confirmed. Please arrive within 20 minutes of your reservation time.</p>}
          {showPayment && <p>Payment: <span className={'status-badge payment-' + item.paymentStatus.toLowerCase()}>{paymentLabels[item.paymentStatus]}</span></p>}
          {showPayment && item.paymentMessage && <p className="muted">{item.paymentMessage}</p>}
        </div>
        {(editable || canPay) && <div className="card-actions">
          {editable && <>
            <button className="button button-secondary" onClick={() => beginEdit(item)}>Modify</button>
            <button className="button button-quiet" onClick={() => cancel(item.reservationId)} disabled={busy === item.reservationId}>Cancel reservation</button>
          </>}
          {canPay && <button className="button button-primary" onClick={() => retryPayment(item.reservationId)} disabled={busy === item.reservationId}>{busy === item.reservationId ? 'Opening checkout...' : 'Pay deposit'}</button>}
        </div>}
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
      {paymentDialog && <div className="dialog-backdrop" onMouseDown={event => { if (event.target === event.currentTarget) setPaymentDialog('') }}>
        <section className="confirm-dialog payment-confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="payment-dialog-title" aria-describedby="payment-dialog-description">
          <span className="eyebrow">Deposit payment</span>
          <h2 id="payment-dialog-title">{paymentDialog === 'failed'
            ? 'Payment not completed'
            : paymentDialog === 'confirmed'
              ? 'Payment confirmed'
              : paymentDialog === 'verifying'
                ? 'Confirming your payment'
                : 'Payment received'}</h2>
          <p id="payment-dialog-description">{paymentDialog === 'failed'
            ? 'Your payment was not completed. You can try again from My Reservations.'
            : paymentDialog === 'confirmed'
              ? 'Your deposit is confirmed. Returning you to My Reservations.'
              : paymentDialog === 'verifying'
                ? 'We are checking the payment confirmation. This may take a few moments.'
                : 'Your payment is still being verified. Check the payment status below in My Reservations.'}</p>
          <div className="confirm-dialog-actions">
            <button type="button" className="button button-primary" onClick={() => setPaymentDialog('')}>
              {paymentDialog === 'failed' ? 'Close' : 'Continue to My Reservations'}
            </button>
          </div>
        </section>
      </div>}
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
  const showPayment = filtered.some(hasPayment)
  const statuses = ['PENDING_PAYMENT', 'BOOKED', 'SEATED', 'COMPLETED', 'NO_SHOW', 'CANCELLED']
  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Operations</span><h1>Daily reservations</h1><p>Track deposits, seat arrivals, and manage confirmed bookings.</p></header>
    <section className="panel form-grid date-filter">
      <label>Reservation date<input type="date" value={date} onChange={e => setDate(e.target.value)} /></label>
      <label>Status<select value={statusFilter} onChange={e => setStatusFilter(e.target.value)}><option value="ALL">All statuses</option>{statuses.map(status => <option key={status} value={status}>{status.replaceAll('_', ' ')}</option>)}</select></label>
    </section>
    {error && <p className="inline-error" role="alert">{error}</p>}
    {loading ? <p>Loading reservations...</p> : !filtered.length ? <p className="panel empty-state">No reservations match this day and status.</p> : <div className="table-scroll"><table className="data-table">
      <thead><tr><th>Time</th><th>Table</th><th>Party</th><th>Status</th>{showPayment && <th>Payment</th>}<th>Actions</th></tr></thead>
      <tbody>{filtered.map(item => <tr key={item.reservationId}>
        <td>{item.time}</td><td>{item.tableNumber}</td><td>{item.partySize}</td>
        <td><span className={'status-badge ' + item.status.toLowerCase()}>{item.status.replaceAll('_', ' ')}</span></td>
        {showPayment && <td>{hasPayment(item) && <span className={'status-badge payment-' + item.paymentStatus.toLowerCase()}>{paymentLabels[item.paymentStatus]}</span>}</td>}
        <td><div className="card-actions">
          {item.status === 'BOOKED' && <>
            <button className="button button-small button-primary" disabled={!!busy} onClick={() => update(item, 'SEATED')}>Seat</button>
            <button className="button button-small button-quiet" disabled={!!busy} onClick={() => update(item, 'CANCELLED')}>Cancel</button>
          </>}
          {item.status === 'SEATED' && <button className="button button-small button-primary" disabled={!!busy} onClick={() => update(item, 'COMPLETED')}>Complete</button>}
        </div>{item.status === 'BOOKED' && <small className="muted">Auto no-show 20 minutes after reservation time if not seated.</small>}</td>
      </tr>)}</tbody></table></div>}
  </main>
}
