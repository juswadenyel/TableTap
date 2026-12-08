import React, { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import client from '../api/client'

export default function RestaurantDetailPage() {
  const { restaurantId } = useParams()
  const [restaurant, setRestaurant] = useState(null)
  const [menu, setMenu] = useState([])
  const [loading, setLoading] = useState(true)
  const [menuLoading, setMenuLoading] = useState(true)
  const [error, setError] = useState('')
  const [menuError, setMenuError] = useState('')

  useEffect(() => {
    let active = true
    setLoading(true)
    setMenuLoading(true)
    setError('')
    setMenuError('')

    Promise.allSettled([
      client.get(`/api/restaurants/${restaurantId}`),
      client.get(`/api/restaurants/${restaurantId}/menu`),
    ]).then(([restaurantResult, menuResult]) => {
      if (!active) return
      if (restaurantResult.status === 'fulfilled') setRestaurant(restaurantResult.value.data)
      else setError('This restaurant could not be loaded. Please try again.')
      if (menuResult.status === 'fulfilled') setMenu(menuResult.value.data)
      else setMenuError('The menu could not be loaded right now.')
      setLoading(false)
      setMenuLoading(false)
    })

    return () => { active = false }
  }, [restaurantId])

  if (loading) return <main className="restaurant-detail-page"><p className="restaurant-page-state" role="status">Loading restaurant...</p></main>
  if (error || !restaurant) return <main className="restaurant-detail-page">
    <Link className="restaurant-back-link" to="/restaurants">← All restaurants</Link>
    <p className="inline-error" role="alert">{error || 'Restaurant not found.'}</p>
  </main>

  const mapUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(restaurant.address)}`

  return <main className="restaurant-detail-page">
    <Link className="restaurant-back-link" to="/restaurants">← All restaurants</Link>
    <section className="restaurant-detail-hero">
      <div className="restaurant-detail-copy">
        <span className="restaurant-detail-kicker">WELCOME TO</span>
        <h1>{restaurant.name}</h1>
        <p>{restaurant.description || 'A welcoming place to share good food and good company.'}</p>
        <div className="restaurant-detail-actions">
          <Link className="button button-primary" to={`/reserve?restaurantId=${restaurant.id}`}>Reserve a table</Link>
          <a className="restaurant-menu-link" href="#restaurant-menu">Explore the menu <span aria-hidden="true">↓</span></a>
        </div>
        <a className="restaurant-detail-address" href={mapUrl} target="_blank" rel="noreferrer">{restaurant.address} <span aria-hidden="true">↗</span></a>
      </div>
      <div className="restaurant-detail-image">
        {restaurant.featuredImageUrl
          ? <img src={restaurant.featuredImageUrl} alt={`${restaurant.name} featured`} />
          : <div className="restaurant-detail-image-placeholder" aria-hidden="true"><span>{restaurant.name.slice(0, 1)}</span></div>}
        <span className="restaurant-image-caption">A PLACE AT THE TABLE</span>
      </div>
    </section>

    <section className="restaurant-about-section" id="about">
      <div>
        <span className="eyebrow">ABOUT THE RESTAURANT</span>
        <h2>Good food brings us together.</h2>
      </div>
      <p>{restaurant.description || `${restaurant.name} welcomes you to enjoy a relaxed dining experience. Browse the menu and reserve a table for your next visit.`}</p>
    </section>

    <section className="restaurant-menu-section" id="restaurant-menu">
      <header className="restaurant-section-heading">
        <div><span className="eyebrow">MADE TO BE SHARED</span><h2>Explore the menu</h2></div>
        <span className="restaurant-section-name">{restaurant.name}</span>
      </header>
      {menuError && <p className="inline-error" role="alert">{menuError}</p>}
      {menuLoading ? <p className="restaurant-page-state" role="status">Loading the menu...</p>
        : menu.length ? <div className="restaurant-menu-grid">
          {menu.map(item => <article className="restaurant-menu-card" key={item.id}>
            {item.imageUrl
              ? <img className="restaurant-menu-image" src={item.imageUrl} alt={item.name} />
              : <div className="restaurant-menu-image-placeholder" aria-hidden="true"><span>{item.name.slice(0, 1)}</span></div>}
            <div className="restaurant-menu-card-copy">
              <div><h3>{item.name}</h3><span className="restaurant-menu-price">₱{Number(item.price).toFixed(2)}</span></div>
              {item.description && <p>{item.description}</p>}
            </div>
          </article>)}
        </div> : <p className="restaurant-page-state">The menu is coming soon.</p>}
    </section>

    <section className="restaurant-reserve-banner">
      <div><span className="eyebrow">YOUR TABLE IS WAITING</span><h2>Make a moment of it.</h2></div>
      <Link className="button button-primary" to={`/reserve?restaurantId=${restaurant.id}`}>Reserve a table</Link>
    </section>
  </main>
}
