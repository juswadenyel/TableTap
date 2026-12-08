import React, { useEffect, useRef, useState } from 'react'
import client from '../api/client'

const message = error => error.response?.data?.message || 'Could not save the floor plan.'

export default function OwnerFloorPlanPage() {
  const [plans, setPlans] = useState([])
  const [planId, setPlanId] = useState('')
  const [planName, setPlanName] = useState('')
  const [tables, setTables] = useState([])
  const [selectedId, setSelectedId] = useState('')
  const [draggedId, setDraggedId] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false)
  const deleteActionRef = useRef(null)

  useEffect(() => {
    client.get('/api/floor-plans').then(({ data }) => {
      setPlans(data)
      if (data.length) setPlanId(data[0].floorPlanId)
    }).catch(e => setError(message(e)))
  }, [])

  useEffect(() => {
    if (!planId) { setTables([]); return }
    client.get('/api/tables', { params: { floorPlanId: planId } })
      .then(({ data }) => setTables(data))
      .catch(e => setError(message(e)))
  }, [planId])

  useEffect(() => {
    if (!deleteConfirmOpen) return
    deleteActionRef.current?.focus()
    function closeOnEscape(event) {
      if (event.key === 'Escape') setDeleteConfirmOpen(false)
    }
    window.addEventListener('keydown', closeOnEscape)
    return () => window.removeEventListener('keydown', closeOnEscape)
  }, [deleteConfirmOpen])

  async function createPlan(event) {
    event.preventDefault(); setError('')
    try {
      const { data } = await client.post('/api/floor-plans', { name: planName, layoutData: null })
      setPlans(current => [...current, data]); setPlanId(data.floorPlanId); setPlanName('')
      setNotice('Floor plan created.')
    } catch (e) { setError(message(e)) }
  }

  async function deletePlan() {
    const plan = plans.find(item => item.floorPlanId === planId)
    if (!plan) return
    setBusy(true); setError(''); setNotice('')
    try {
      await client.delete('/api/floor-plans/' + plan.floorPlanId)
      const remaining = plans.filter(item => item.floorPlanId !== plan.floorPlanId)
      setPlans(remaining)
      setPlanId(remaining[0]?.floorPlanId || '')
      setSelectedId('')
      setDeleteConfirmOpen(false)
      setNotice(`Floor plan "${plan.name}" deleted.`)
    } catch (e) { setError(message(e)) }
    finally { setBusy(false) }
  }

  const selectedPlan = plans.find(plan => plan.floorPlanId === planId)

  async function moveTable(tableId, x, y) {
    const moving = tables.find(table => table.tableId === tableId)
    if (!moving || (moving.positionX === x && moving.positionY === y)) return
    const occupant = tables.find(table => table.tableId !== tableId && table.positionX === x && table.positionY === y)
    const positions = [{ tableId: moving.tableId, positionX: x, positionY: y }]
    if (occupant) positions.push({ tableId: occupant.tableId, positionX: moving.positionX, positionY: moving.positionY })
    setBusy(true); setError(''); setNotice('')
    try {
      await client.put('/api/tables/positions', { positions })
      setNotice(occupant ? 'Tables ' + moving.tableNumber + ' and ' + occupant.tableNumber + ' swapped places.' : 'Table ' + moving.tableNumber + ' moved.')
      const { data } = await client.get('/api/tables', { params: { floorPlanId: planId } })
      setTables(data)
    } catch (e) { setError(message(e)) }
    finally { setBusy(false); setDraggedId('') }
  }

  function drop(event, x, y) {
    event.preventDefault()
    const id = event.dataTransfer.getData('text/plain') || draggedId || selectedId
    if (id) moveTable(id, x, y)
  }

  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Owner tools</span><h1>Floor plan</h1><p>Drag tables to arrange the room. Drop a table onto another to swap their places, or select one and click a cell.</p></header>
    {error && <p className="inline-error" role="alert">{error}</p>}{notice && <p className="notice" role="status">{notice}</p>}
    <form className="panel inline-form" onSubmit={createPlan}><label>New floor plan<input required value={planName} onChange={e => setPlanName(e.target.value)} placeholder="Main dining room" /></label><button className="button button-primary">Create floor plan</button></form>
    {plans.length > 0 && <>
      <div className="floor-plan-picker">
        <label className="plan-select">Floor plan<select value={planId} onChange={e => setPlanId(e.target.value)}>{plans.map(plan => <option key={plan.floorPlanId} value={plan.floorPlanId}>{plan.name} · {plan.createdAt ? new Date(plan.createdAt).toLocaleString() : plan.floorPlanId.slice(-6)}</option>)}</select></label>
        <button type="button" className="button button-quiet floor-plan-delete" onClick={() => setDeleteConfirmOpen(true)} disabled={busy}>Delete selected plan</button>
      </div>
      <label className="plan-select">Selected table for click placement<select value={selectedId} onChange={e => setSelectedId(e.target.value)}><option value="">Choose table</option>{tables.map(table => <option key={table.tableId} value={table.tableId}>Table {table.tableNumber} | {table.shape || 'SQUARE'} | {table.capacity} seats</option>)}</select></label>
      <div className="floor-grid" aria-label="Floor plan placement grid">{Array.from({ length: 48 }, (_, index) => {
        const x = index % 8; const y = Math.floor(index / 8)
        const table = tables.find(item => item.positionX === x && item.positionY === y)
        return <div className={'floor-cell ' + (draggedId ? 'floor-cell-drop-target' : '')} key={index} onClick={() => selectedId && moveTable(selectedId, x, y)} onDragOver={e => e.preventDefault()} onDrop={e => drop(e, x, y)}>
          {table && <span className={"floor-table table-shape-" + (table.shape || "SQUARE").toLowerCase()} draggable={!busy} title="Drag to move this table" onClick={e => { e.stopPropagation(); setSelectedId(table.tableId) }} onDragStart={e => { e.dataTransfer.effectAllowed = 'move'; e.dataTransfer.setData('text/plain', table.tableId); setDraggedId(table.tableId) }} onDragEnd={() => setDraggedId('')}>{table.tableNumber}<small>{table.capacity} seats</small></span>}
        </div>
      })}</div>
      {busy && <p>Saving table positionsÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦</p>}
      {!tables.length && <p className="muted">Add active tables from Manage tables to arrange them here.</p>}
    </>}
    {deleteConfirmOpen && selectedPlan && <div className="dialog-backdrop" onMouseDown={event => { if (event.target === event.currentTarget) setDeleteConfirmOpen(false) }}>
      <section className="confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="delete-plan-title" aria-describedby="delete-plan-description">
        <span className="eyebrow">Floor plan settings</span>
        <button type="button" className="dialog-close" aria-label="Close dialog" onClick={() => setDeleteConfirmOpen(false)}>×</button>
        <h2 id="delete-plan-title">Delete this floor plan?</h2>
        <p className="confirm-dialog-plan-name">{selectedPlan.name}</p>
        <p id="delete-plan-description">This permanently removes the selected plan. Move its tables to another plan first; plans that still contain tables cannot be deleted.</p>
        <div className="confirm-dialog-actions">
          <button type="button" className="button button-secondary" onClick={() => setDeleteConfirmOpen(false)} disabled={busy}>Keep plan</button>
          <button ref={deleteActionRef} type="button" className="button button-danger" onClick={deletePlan} disabled={busy}>{busy ? 'Deleting...' : 'Delete floor plan'}</button>
        </div>
      </section>
    </div>}
  </main>
}
