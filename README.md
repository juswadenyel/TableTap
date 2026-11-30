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
| `APP_SEED_ADMIN_EMAIL`, `APP_SEED_ADMIN_PASSWORD` | Create an ADMIN account for reviewing restaurant applications |
| `APP_RESERVATION_DURATION_MINUTES` | Reservation slot length; defaults to 90 |
| `RESEND_API_KEY`, `RESEND_FROM` | Resend email delivery; configure a verified sender for real delivery |
| `APP_RESERVATION_REMINDER_LEAD_MINUTES` | Reminder lead time; defaults to 60 minutes |
| `PAYMENT_DEPOSIT_AMOUNT` | Deposit in PHP; defaults to 500.00 |
| `PAYMONGO_SECRET_KEY` | Server-side PayMongo secret key; never expose this to the browser |
| `PAYMONGO_WEBHOOK_SECRET` | Secret for verifying the `Paymongo-Signature` webhook header |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` | SMTP for signup verification, password resets and reservation notices |

For local development, the `dev` Spring profile logs reservation email content when `RESEND_API_KEY` is absent. Otherwise, email delivery is attempted only when a Resend key is configured. Deposits are disabled by default for the school project. To enable the existing PayMongo checkout later, set `PAYMENT_ENABLED=true`, configure PayMongo credentials, and set up its publicly reachable webhook. Checkout requests GCash and QR Ph (including GoTyme through QR Ph), plus cards when enabled on the merchant account.

## Demo accounts

There are no hard-coded demo credentials. Configure the staff and admin seed variables above with your own local-only email addresses and strong passwords. Signup sends an email verification link; users must verify before signing in. Configure SMTP credentials for delivery, or use the `dev` profile to log the link locally. Selecting **Restaurant owner** submits the restaurant name and address with signup. The application becomes reviewable after the applicant verifies their email. Sign in as ADMIN and open `/admin` to approve or reject applications. Approval creates the restaurant and changes the applicant's role to OWNER. Approved owners can edit their restaurant details, add menu items with uploaded photos or image URLs and prices, and drag tables around their floor-plan grid. Diners can browse approved restaurants and check table availability on the floor plan for a selected date and time. New reservation requests wait for owner acceptance; accepted bookings are automatically marked no-show 20 minutes after the scheduled time if staff has not seated the diner.

## Tests and build

```powershell
cd tabletap
./mvnw clean test
cd ..\tabletap-web
npm run build
```

See [docs/Increment-3-Completion-Report.md](docs/Increment-3-Completion-Report.md) for implemented functional requirements, API routes, test evidence, manual checks and known limitations.
