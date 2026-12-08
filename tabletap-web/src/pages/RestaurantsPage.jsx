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
      .catch(() => { if (active) setError('Restaurants could not be loaded.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  return <main className="page-shell">
    <header className="page-heading">
      <span className="eyebrow">Discover</span>
      <h1>Restaurants</h1>
      <p>Find a place you love, explore its menu, and reserve a table.</p>
    </header>
    {error && <p className="inline-error" role="alert">{error}</p>}
    {loading ? <p className="panel empty-state">Loading restaurants...</p>
      : !restaurants.length && !error ? <p className="panel empty-state">No restaurants are available yet.</p>
        : <section className="restaurant-grid" aria-label="Available restaurants">
          {restaurants.map((restaurant) => <Link className="restaurant-card" to={`/restaurants/${restaurant.id}`} key={restaurant.id}>
            {restaurant.featuredImageUrl
              ? <img className="restaurant-card-image" src={restaurant.featuredImageUrl} alt={restaurant.name} />
              : <div className="restaurant-card-placeholder" aria-hidden="true"><span>TableTap</span></div>}
            <div className="restaurant-card-body">
              <span className="eyebrow">Restaurant</span>
              <h2>{restaurant.name}</h2>
              <p>{restaurant.address}</p>
              {restaurant.description && <p className="restaurant-card-description">{restaurant.description}</p>}
              <span className="restaurant-card-link">View restaurant</span>
            </div>
          </Link>)}
        </section>}
  </main>
}
