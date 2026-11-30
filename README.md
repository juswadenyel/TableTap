# TableTap

Restaurant reservation and table management system for IT342-G01 Systems Integration and Architecture 1.

## Requirements

- Java 25
- Node.js and npm
- PostgreSQL (the supplied configuration is set up for Supabase)

## Backend setup

1. In `tabletap/`, copy `src/main/resources/application.properties.example` to `src/main/resources/application.properties`. The latter is gitignored.
2. Set your PostgreSQL JDBC URL, database username and password, and an `APP_JWT_SECRET` of at least 32 characters. Keep credentials out of Git.
3. Start the API from PowerShell:

   ```powershell
   cd tabletap
   .\mvnw.cmd spring-boot:run
   ```

The API listens on `http://localhost:8080`. Hibernate uses `ddl-auto=update`.

## Frontend setup

```powershell
cd tabletap-web
npm ci
npm run dev
```

Vite serves the app at `http://localhost:5173`. Set `VITE_API_URL` in `tabletap-web/.env` only when the backend is hosted elsewhere; the default is `http://localhost:8080`.

## Configuration

Required backend settings are the database URL/username/password and `APP_JWT_SECRET` (minimum 32 characters). `app.cors.allowed-origin` should match the frontend origin.

Optional environment variables:

| Variable | Purpose |
|---|---|
| `APP_SEED_OWNER_EMAIL`, `APP_SEED_OWNER_PASSWORD` | Create an OWNER account at startup when both are set |
| `APP_SEED_STAFF_EMAIL`, `APP_SEED_STAFF_PASSWORD` | Create a STAFF account at startup when both are set |
| `OWNER_SIGNUP_CODE` | Enables Owner selection on registration; only users with this code can create an OWNER account |
| `APP_RESERVATION_DURATION_MINUTES` | Reservation slot length; defaults to 90 |
| `RESEND_API_KEY`, `RESEND_FROM` | Resend email delivery; configure a verified sender for real delivery |
| `APP_RESERVATION_REMINDER_LEAD_MINUTES` | Reminder lead time; defaults to 60 minutes |
| `PAYMENT_DEPOSIT_AMOUNT` | Deposit in PHP; defaults to 500.00 |
| `PAYMONGO_SECRET_KEY` | Server-side PayMongo secret key; never expose this to the browser |
| `PAYMONGO_WEBHOOK_SECRET` | Secret for verifying the `Paymongo-Signature` webhook header |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` | SMTP for the existing forgot-password flow |

For local development, the `dev` Spring profile logs reservation email content when `RESEND_API_KEY` is absent. Otherwise, email delivery is attempted only when a Resend key is configured. A PayMongo secret and webhook secret are required for a live or test-mode checkout and webhook flow. Configure the PayMongo webhook to send `checkout_session.payment.paid` events to `/api/payments/webhook` over a publicly reachable HTTPS endpoint.

## Demo accounts

There are no hard-coded demo credentials. Configure the owner and staff seed variables above with your own local-only email addresses and strong passwords. Diner accounts can be created through `/register`.

The registration page also offers **Owner** signup. Set a private `OWNER_SIGNUP_CODE` in the backend process or `app.auth.owner-signup-code` in your ignored local `application.properties`, then restart the backend. Give the code only to intended restaurant owners. Without it, owner signup is disabled; clients cannot self-assign STAFF.

## Tests and build

```powershell
cd tabletap
./mvnw clean test
cd ..\tabletap-web
npm run build
```

See [docs/Increment-3-Completion-Report.md](docs/Increment-3-Completion-Report.md) for implemented functional requirements, API routes, test evidence, manual checks and known limitations.
