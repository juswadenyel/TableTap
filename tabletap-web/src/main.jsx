import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthProvider, useAuth } from './context/AuthContext'
import Navbar from './components/Navbar'
import ProtectedRoute, { dashboardPath } from './components/ProtectedRoute'
import LoginPage from './pages/LoginPage'
import RegisterPage from './pages/RegisterPage'
import ProfilePage from './pages/ProfilePage'
import ForgotPasswordPage from './pages/ForgotPasswordPage'
import ResetPasswordPage from './pages/ResetPasswordPage'
import DashboardPage from './pages/DashboardPage'
import UnauthorizedPage from './pages/UnauthorizedPage'
import { ReservePage, ReservationsPage, TodayPage } from './pages/ReservationPages'
import { TablesPage } from './pages/ManagementPages'
import OwnerFloorPlanPage from './pages/OwnerFloorPlanPage'
import OwnerMenuPage from './pages/OwnerMenuPage'
import ReportsPage from './pages/ReportsPage'
import RestaurantApplicationsPage from './pages/RestaurantApplicationsPage'
import RestaurantsPage from './pages/RestaurantsPage'
import RestaurantDetailPage from './pages/RestaurantDetailPage'
import VerifyEmailPage from './pages/VerifyEmailPage'
import './styles.css'

function HomeRedirect() {
  const { user, ready } = useAuth()
  if (!ready) return <div className="page-loading">Loading TableTap…</div>
  return <Navigate to={user ? dashboardPath(user.role) : '/login'} replace />
}

function AppLayout() {
  return <div className="app-shell"><Navbar /><Outlet /><footer className="site-footer"><span className="footer-brand">TableTap</span><span>Restaurant reservations, thoughtfully managed.</span><span>© {new Date().getFullYear()} TableTap</span></footer></div>
}

function StaffOrOwner({ children }) {
  const { user } = useAuth()
  return user && ['STAFF', 'OWNER'].includes(user.role) ? children : <Navigate to="/unauthorized" replace />
}

function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route element={<ProtectedRoute />}>
        <Route element={<AppLayout />}>
          <Route path="/unauthorized" element={<UnauthorizedPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/application-status" element={<RestaurantApplicationsPage />} />
          <Route element={<ProtectedRoute role="ADMIN" />}><Route path="/admin" element={<RestaurantApplicationsPage admin />} /></Route>
          <Route element={<ProtectedRoute role="DINER" />}><Route path="/restaurants" element={<RestaurantsPage />} /><Route path="/restaurants/:restaurantId" element={<RestaurantDetailPage />} /><Route path="/reserve" element={<ReservePage />} /><Route path="/reservations" element={<ReservationsPage />} /></Route>
          <Route path="/today" element={<StaffOrOwner><TodayPage /></StaffOrOwner>} />
          <Route element={<ProtectedRoute role="OWNER" />}><Route path="/floor-plan" element={<OwnerFloorPlanPage />} /><Route path="/tables" element={<TablesPage />} /><Route path="/menu" element={<OwnerMenuPage />} /><Route path="/reports" element={<ReportsPage />} /></Route>
          <Route element={<ProtectedRoute role="DINER" />}><Route path="/diner" element={<DashboardPage role="DINER" />} /></Route>
          <Route element={<ProtectedRoute role="STAFF" />}><Route path="/staff" element={<DashboardPage role="STAFF" />} /></Route>
          <Route element={<ProtectedRoute role="OWNER" />}><Route path="/owner" element={<DashboardPage role="OWNER" />} /></Route>
        </Route>
      </Route>
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  )
}

function App() {
  return <BrowserRouter><AuthProvider><AppRoutes /></AuthProvider></BrowserRouter>
}

ReactDOM.createRoot(document.getElementById('root')).render(<React.StrictMode><App /></React.StrictMode>)
