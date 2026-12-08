import React, { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import client from '../api/client'

function message(error) { return error.response?.data?.message || 'This restaurant could not be loaded.' }

export default function RestaurantDetailPage() {
  const { restaurantId } = useParams()
  const [restaurant, setRestaurant] = useState(null)
  const [menu, setMenu] = useState([])
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    Promise.all([
      client.get(`/api/restaurants/${restaurantId}`),
      client.get(`/api/restaurants/${restaurantId}/menu`),
      client.get(`/api/restaurants/${restaurantId}/floor-plan`),
    ])
      .then(([restaurantResponse, menuResponse, planResponse]) => {
        if (!active) return
        setRestaurant(restaurantResponse.data)
        setMenu(menuResponse.data)
        setPlans(planResponse.data)
      })
      .catch((requestError) => { if (active) setError(message(requestError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [restaurantId])

  if (loading) return <main className="page-shell"><p className="panel empty-state">Loading restaurant...</p></main>
  if (error || !restaurant) return <main className="page-shell">
    <p className="inline-error" role="alert">{error || 'Restaurant not found.'}</p>
    <Link className="button button-secondary" to="/restaurants">Back to restaurants</Link>
  </main>

  const locationUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(restaurant.address)}`

  return <main className="page-shell restaurant-detail-page">
    <Link className="restaurant-back-link" to="/restaurants">Back to restaurants</Link>
    {restaurant.featuredImageUrl
      ? <img className="restaurant-detail-image" src={restaurant.featuredImageUrl} alt={restaurant.name} />
      : <div className="restaurant-detail-placeholder" aria-hidden="true"><span>{restaurant.name}</span></div>}
    <section className="content-card restaurant-detail-card">
      <span className="eyebrow">Restaurant</span>
      <h1>{restaurant.name}</h1>
      <p className="restaurant-detail-address">{restaurant.address}</p>
      <div className="restaurant-detail-actions">
        <a className="button button-secondary" href={locationUrl} target="_blank" rel="noreferrer">View location</a>
        <Link className="button button-primary" to={`/reserve?restaurantId=${restaurant.id}`}>Reserve a table</Link>
      </div>
      {restaurant.description && <section className="restaurant-detail-section">
        <h2>About</h2>
        <p>{restaurant.description}</p>
      </section>}
      <section className="restaurant-detail-section">
        <h2>Menu</h2>
        {menu.length ? <div className="restaurant-menu-list">
          {menu.map((item) => <article className="diner-menu-item" key={item.id}>
            {item.imageUrl && <img className="menu-photo" src={item.imageUrl} alt={item.name} />}
            <div>
              <strong>{item.name} · PHP {Number(item.price).toFixed(2)}</strong>
              {item.description && <p>{item.description}</p>}
            </div>
          </article>)}
        </div> : <p className="muted">Menu coming soon.</p>}
      </section>
      <section className="restaurant-detail-section">
        <h2>Floor plan</h2>
        {plans.length ? plans.map((plan) => <div className="public-floorplan" key={plan.id}>
          <strong>{plan.name}</strong>
          <div className="floor-grid public-floor-grid">
            {Array.from({ length: 48 }, (_, index) => {
              const x = index % 8
              const y = Math.floor(index / 8)
              const table = plan.tables.find((item) => item.x === x && item.y === y)
              return <div className="floor-cell" key={index}>
                {table && <span className={`floor-table table-shape-${(table.shape || 'SQUARE').toLowerCase()}`}>
                  {table.tableNumber}<small>{table.capacity} seats</small>
                </span>}
              </div>
            })}
          </div>
        </div>) : <p className="muted">Floor plan coming soon.</p>}
      </section>
    </section>
  </main>
}
