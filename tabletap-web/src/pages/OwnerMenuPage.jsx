import React, { useEffect, useState } from 'react'
import client from '../api/client'

const message = error => error.response?.data?.message || 'Could not save restaurant details.'
const emptyItem = { name: '', description: '', price: '', imageUrl: '' }

async function imageAsDataUrl(file) {
  if (!file) throw new Error('Choose an image file.')
  if (!file.type.startsWith('image/')) throw new Error('Choose an image file.')
  if (file.size > 8 * 1024 * 1024) throw new Error('Choose an image smaller than 8 MB.')

  const bitmap = await createImageBitmap(file)
  let blob
  try {
    const scale = Math.min(1, 1200 / Math.max(bitmap.width, bitmap.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(bitmap.width * scale)
    canvas.height = Math.round(bitmap.height * scale)
    const context = canvas.getContext('2d')
    if (!context) throw new Error('Image conversion failed.')
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.82))
  } finally {
    bitmap.close()
  }
  if (!blob) throw new Error('Image conversion failed.')

  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => typeof reader.result === 'string' ? resolve(reader.result) : reject(new Error('Image reading failed.'))
    reader.onerror = () => reject(new Error('Image reading failed.'))
    reader.readAsDataURL(blob)
  })
}

export default function OwnerMenuPage() {
  const [restaurant, setRestaurant] = useState({ id: '', name: '', address: '', description: '', featuredImageUrl: '' })
  const [items, setItems] = useState([])
  const [form, setForm] = useState(emptyItem)
  const [editingId, setEditingId] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)

  async function load() {
    try {
      const profile = (await client.get('/api/restaurants/mine')).data
      setRestaurant(profile)
      setItems((await client.get('/api/restaurants/' + profile.id + '/menu')).data)
    } catch (e) { setError(message(e)) }
  }
  useEffect(() => { load() }, [])

  async function saveRestaurant(event) {
    event.preventDefault(); setError(''); setNotice('')
    try {
      const { data } = await client.put('/api/restaurants/mine', {
        name: restaurant.name,
        address: restaurant.address,
        description: restaurant.description,
        featuredImageUrl: restaurant.featuredImageUrl,
      })
      setRestaurant(data); setNotice('Restaurant details saved.')
    }
    catch (e) { setError(message(e)) }
  }

  async function chooseImage(file) {
    if (!file) return
    try { const imageUrl = await imageAsDataUrl(file); setForm(current => ({ ...current, imageUrl })); setError('') }
    catch (e) { setError(e.message || 'Could not process this image. Try another file.') }
  }

  async function chooseFeaturedImage(file) {
    if (!file) return
    try { const featuredImageUrl = await imageAsDataUrl(file); setRestaurant(current => ({ ...current, featuredImageUrl })); setError('') }
    catch (e) { setError(e.message || 'Could not process this image. Try another file.') }
  }

  async function saveItem(event) {
    event.preventDefault(); setBusy(true); setError(''); setNotice('')
    try {
      const payload = { ...form, price: Number(form.price) }
      if (editingId) await client.put('/api/restaurants/mine/menu/' + editingId, payload)
      else await client.post('/api/restaurants/mine/menu', payload)
      setForm(emptyItem); setEditingId(''); setNotice('Menu item saved.'); await load()
    } catch (e) { setError(message(e)) }
    finally { setBusy(false) }
  }

  function editItem(item) { setEditingId(item.id); setForm({ name: item.name, description: item.description || '', price: item.price, imageUrl: item.imageUrl || '' }) }
  async function removeItem(id) {
    try { await client.delete('/api/restaurants/mine/menu/' + id); await load() }
    catch (e) { setError(message(e)) }
  }

  return <main className="content-page">
    <header className="page-heading"><span className="eyebrow">Owner tools</span><h1>Restaurant profile &amp; menu</h1><p>Update your restaurant details and manage food names, photos and prices.</p></header>
    {error && <p className="inline-error" role="alert">{error}</p>}{notice && <p className="notice" role="status">{notice}</p>}
    <form className="panel form-grid" onSubmit={saveRestaurant}><h2>Restaurant details</h2>
      <label>Restaurant name<input required value={restaurant.name} onChange={e => setRestaurant({ ...restaurant, name: e.target.value })} /></label>
      <label>Address<input required value={restaurant.address} onChange={e => setRestaurant({ ...restaurant, address: e.target.value })} /></label>
      <label>Description<input value={restaurant.description || ''} onChange={e => setRestaurant({ ...restaurant, description: e.target.value })} /></label>
      <label>Featured restaurant image<input type="file" accept="image/*" onChange={e => chooseFeaturedImage(e.target.files?.[0])} /></label>
      {restaurant.featuredImageUrl && <div className="restaurant-featured-preview">
        <img src={restaurant.featuredImageUrl} alt="Featured restaurant preview" />
        <button type="button" className="button button-quiet" onClick={() => setRestaurant({ ...restaurant, featuredImageUrl: '' })}>Remove image</button>
      </div>}
      <button className="button button-secondary">Save restaurant details</button>
    </form>
    <form className="panel form-grid" onSubmit={saveItem}><h2>{editingId ? 'Edit menu item' : 'Add a menu item'}</h2>
      <label>Food name<input required value={form.name} onChange={e => setForm({ ...form, name: e.target.value })} /></label>
      <label>Description<input value={form.description} onChange={e => setForm({ ...form, description: e.target.value })} /></label>
      <label>Price (PHP)<input type="number" min="0.01" step="0.01" required value={form.price} onChange={e => setForm({ ...form, price: e.target.value })} /></label>
      <label>Upload food photo<input type="file" accept="image/*" onChange={e => chooseImage(e.target.files?.[0])} /></label>
      <label>Or paste an image URL <span className="optional">Optional</span><input type="url" value={form.imageUrl.startsWith('data:') ? '' : form.imageUrl} onChange={e => setForm({ ...form, imageUrl: e.target.value })} placeholder="https://…" /></label>
      {form.imageUrl && <img className="menu-photo-preview" src={form.imageUrl} alt="Menu item preview" />}
      <button className="button button-primary" disabled={busy}>{busy ? 'Saving…' : editingId ? 'Save menu item' : 'Add menu item'}</button>
      {editingId && <button type="button" className="button button-quiet" onClick={() => { setEditingId(''); setForm(emptyItem) }}>Cancel editing</button>}
    </form>
    <section className="reservation-list">{items.map(item => <article className="panel reservation-card menu-owner-card" key={item.id}>
      {item.imageUrl && <img className="menu-photo" src={item.imageUrl} alt={item.name} />}
      <div><h2>{item.name}</h2><p>{item.description} · ₱{Number(item.price).toFixed(2)}</p></div>
      <div className="card-actions"><button className="button button-secondary" onClick={() => editItem(item)}>Edit</button><button className="button button-quiet" onClick={() => removeItem(item.id)}>Remove</button></div>
    </article>)}{!items.length && <p className="panel empty-state">No menu items yet.</p>}</section>
  </main>
}
