import React, { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import AuthLayout from '../components/AuthLayout'
import client from '../api/client'

export default function VerifyEmailPage() {
  const [params] = useSearchParams(); const token = params.get('token'); const [state, setState] = useState({ loading: true, message: '', error: '' })
  useEffect(() => {
    if (!token) { setState({ loading: false, message: '', error: 'This verification link is incomplete.' }); return }
    client.get('/api/auth/verify-email', { params: { token } }).then(({ data }) => setState({ loading: false, message: data.message, error: '' })).catch((e) => setState({ loading: false, message: '', error: e.response?.data?.message || 'This verification link is invalid or expired.' }))
  }, [token])
  return <AuthLayout title="Verify your email" subtitle={state.loading ? 'Checking your verification link…' : state.message || state.error} footer={<Link to="/login">Go to sign in</Link>}>
    {state.error && <p className="form-alert" role="alert">{state.error}</p>}
    {state.message && <p className="success-alert" role="status">{state.message}</p>}
  </AuthLayout>
}
