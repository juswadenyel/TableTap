import React, { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import client from '../api/client'

export default function RestaurantsPage() {
  const [restaurants, setRestaurants] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    client.get('/api/restaurants')
      .then(({ data }) => { if (active) setRestaurants(data) })
      .catch(() => { if (active) setError('Restaurants could not be loaded. Please try again.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  return <main className="restaurant-discovery-page">
    <header className="restaurant-discovery-heading">
      <span className="eyebrow">DISCOVER TABLETAP</span>
      <h1>Find your next favorite table.</h1>
      <p>Explore local restaurants, see what is on the menu, and choose a place to gather.</p>
    </header>
    {error && <p className="inline-error" role="alert">{error}</p>}
    {loading ? <p className="restaurant-page-state" role="status">Finding restaurants...</p>
      : !restaurants.length ? <p className="restaurant-page-state">No restaurants are available yet. Check back soon.</p>
        : <div className="restaurant-card-grid">
          {restaurants.map(restaurant => <Link className="restaurant-card" key={restaurant.id} to={`/restaurants/${restaurant.id}`}>
            <div className="restaurant-card-image">
              {restaurant.featuredImageUrl
                ? <img src={restaurant.featuredImageUrl} alt={`${restaurant.name} featured`} />
                : <div className="restaurant-image-placeholder" aria-hidden="true"><span>{restaurant.name?.slice(0, 1) || 'T'}</span></div>}
              <span className="restaurant-card-image-label">DISCOVER</span>
            </div>
            <div className="restaurant-card-copy">
              <span className="restaurant-card-kicker">A TABLETAP RESTAURANT</span>
              <h2>{restaurant.name}</h2>
              <p>{restaurant.description || restaurant.address}</p>
              <span className="restaurant-card-link">Explore restaurant <span aria-hidden="true">→</span></span>
            </div>
          </Link>)}
        </div>}
  </main>
}
