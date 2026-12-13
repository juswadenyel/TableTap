import React from 'react'
import { Link, useSearchParams } from 'react-router-dom'

export default function PaymentResultPage() {
  const [searchParams] = useSearchParams()
  const status = searchParams.get('status')

  const result = status === 'success'
    ? {
        title: 'Payment successful',
        message: 'Your payment was completed. Your reservation will be updated shortly.'
      }
    : status === 'failed'
      ? {
          title: 'Payment unsuccessful',
          message: 'Your payment was not completed. You can try again from your reservations.'
        }
      : {
          title: 'Payment status unavailable',
          message: 'We could not determine the result of your payment.'
        }

  return (
    <main className="message-page">
      <span className="eyebrow">Payment result</span>
      <h1>{result.title}</h1>
      <p role="status">{result.message}</p>
      <Link className="button button-primary" to="/reservations">Back to My Reservations</Link>
    </main>
  )
}
