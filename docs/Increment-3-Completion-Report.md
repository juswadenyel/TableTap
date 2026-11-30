# TableTap Increment 3 Completion Report

**Course:** IT342-G01 Systems Integration and Architecture 1  
**Increment:** Core System Features Implementation  
**SRS basis:** The full SRS text and diagram details supplied in the project request (SRS v1.0, Nov. 5, 2026). `docs/SRS.pdf` was not present in the repository.

**Scope update (Dec. 1, 2026):** Per the project owner's direction, TableTap now includes multi-restaurant applications/approval and restaurant discovery. These capabilities extend the supplied SRS scope and are listed as a scope addition rather than assigned SRS IDs that the source SRS does not define.

## Functional requirements

| Feature | SRS functional requirement IDs | Priority | Status | Notes |
|---|---|---|---|---|
| Availability and double-booking prevention | FR-1.1–FR-1.5 | Core | Completed | Search filters active tables by capacity and overlapping active reservations. Booking and modification lock the table and re-check availability in a transaction. Cancellation releases the slot. |
| Booking, modification and cancellation | FR-2.1–FR-2.4 | Core | Completed | Diners book a selected table, see only their own reservations, modify date/time/party size on the assigned table, and cancel a future BOOKED reservation. |
| Reservation email notices and reminders | FR-2.5–FR-2.7 | Additional | Partial | Resend client, after-commit confirmation/change notices, notification records and scheduled reminders are implemented. Mocked failure test confirms a failed email does not undo a booking. Live Resend delivery and sender-domain setup were not verified. |
| Deposit payment and webhook updates | FR-3.1–FR-3.5 | Additional | Partial | Pending payment rows, hosted checkout request, payment URL/status display and signed, idempotent webhook updates are implemented. Mocked tests pass; no live PayMongo test keys or public webhook endpoint were available to verify the external flow. |
| Table/floor-plan management and staff dashboard | FR-4.1–FR-4.6 | Core | Completed | Owner can create/edit/deactivate tables and persist floor-plan positions. Deactivation is blocked when future active reservations exist. Staff/owner can view daily reservations and staff actions enforce status transitions. |
| Reservation reports | FR-5.1–FR-5.5 | Additional | Completed | Owner-only date-range report returns total reservations, no-show rate and counts by start hour. |
| Login and role access | FR-6.1–FR-6.5 | Additional (supporting) | Completed | Public signup creates unverified diner accounts. Login is blocked until the single-use email link is redeemed; existing accounts remain compatible. Staff cannot self-register. |
| Email verification | Scope addition (no SRS FR ID) | Supporting security feature | Implemented | Verification tokens are random, hashed in the database, expire after 24 hours, and are single-use. SMTP sends links; users may request a rate-limited resend. |
| Restaurant owner application and admin approval | Scope addition (no SRS FR ID) | Core platform workflow | Implemented | Owner signup stores a pending application; it appears for ADMIN review only after the applicant verifies their email. Approval creates a restaurant record and changes the account to OWNER. ADMIN accounts are configured via `APP_SEED_ADMIN_EMAIL` and `APP_SEED_ADMIN_PASSWORD`. |
| Restaurant discovery, menu and floor plan visibility | Scope addition (no SRS FR ID) | Core platform workflow | Implemented | Owners edit restaurant details, menu item names/descriptions/prices and uploaded or linked images. Tables can be dragged between floor-plan cells; dropping on another table swaps positions transactionally. Diners see restaurant details, menu photos/prices, and a visual floor-plan grid. |

## API endpoints

Reservation response DTOs omit account and persistence internals. Errors raised by application validation and business rules use `{ "message", "errors", "fieldErrors" }`.

| Method and path | Authentication | Request | Success response | Main failure statuses |
|---|---|---|---|---|
| `GET /api/availability?date=&time=&partySize=` | DINER | Query parameters | Sorted array of `{ tableId, tableNumber, capacity }` | 400 invalid/past date-time or party size; 401/403 |
| `POST /api/reservations` | DINER | `{ date, time, partySize, tableId }` | 201 reservation DTO with payment status and optional `paymentUrl` | 400 validation/past date/capacity; 404 table; 409 table no longer available; 401/403 |
| `GET /api/reservations/me` | DINER | None | Current diner's reservation DTOs, including payment status | 401/403 |
| `PUT /api/reservations/{id}` | DINER, owned reservation | `{ date, time, partySize }` | Updated reservation DTO | 400 invalid input; 403 other diner's reservation; 404 missing; 409 unavailable or not BOOKED |
| `POST /api/reservations/{id}/cancel` | DINER, owned reservation | None | 204 | 403 other diner's reservation; 404 missing; 409 started or non-BOOKED reservation |
| `GET /api/reservations?date=` | STAFF or OWNER | Date query parameter | That day's reservation DTOs | 400 invalid date; 401/403 |
| `PATCH /api/reservations/{id}/status` | STAFF or OWNER | `{ status }` | Updated reservation DTO | 400 invalid status; 404 missing; 409 invalid transition; 401/403 |
| `GET /api/reports/reservations?from=&to=` | OWNER | Inclusive date range | `{ totalBookings, noShowRate, peakHours }` | 400 reversed/invalid range; 401/403 |
| `POST /api/payments/webhook` | Public; valid PayMongo signature required | Raw PayMongo event body and `Paymongo-Signature` header | 204; duplicate events are idempotent | 400 malformed event; 401 invalid/missing signature |
| `POST /api/auth/register` | Public | `{ fullName, email, phone, password, accountType?, restaurantName?, restaurantAddress?, restaurantDescription? }` | 201 message asking user to verify; owner details create an application | 400 invalid account/owner details; 409 duplicate email |
| `GET /api/auth/verify-email?token=` | Public | Verification token from the email link | Confirmation message; activates account | 400 invalid, expired or used token |
| `POST /api/auth/resend-verification` | Public | `{ email }` | Generic message to avoid account enumeration | 400 invalid email |
| `POST /api/restaurant-applications` | DINER | `{ restaurantName, address, description? }` | Application view with PENDING status | 400 invalid request; 401/403; 409 existing pending application |
| `GET /api/restaurant-applications/me` | Authenticated | None | Current account's application views | 401 |
| `GET /api/admin/restaurant-applications` | ADMIN | None | Pending application views without account secrets | 401/403 |
| `PATCH /api/admin/restaurant-applications/{id}` | ADMIN | `{ approve, note? }` | Reviewed application; approval creates restaurant and OWNER role | 401/403; 404; 409 already reviewed |
| `GET /api/restaurants` | Public | None | Approved restaurant profiles | None |
| `GET /api/restaurants/{id}/menu` | Public | None | Available menu items | 404 |
| `GET /api/restaurants/{id}/floor-plan` | Public | None | Floor plans and active table positions/capacities | 404 |
| `POST /api/restaurants/mine/menu` | OWNER | `{ name, description?, price }` | Created menu item | 400 invalid item; 401/403 |
| `DELETE /api/restaurants/mine/menu/{id}` | OWNER | None | 204 soft removal | 401/403/404 |
| `GET /api/tables?floorPlanId=` | Authenticated | Optional floor-plan ID | Array of table DTOs | 401; 404 for missing floor plan is not applicable to empty result |
| `GET /api/tables/{id}` | Authenticated | None | Table DTO | 401/404 |
| `POST /api/tables` | OWNER | `{ floorPlanId, tableNumber, capacity, positionX, positionY }` | 201 table DTO | 400 validation; 401/403/404 |
| `PUT /api/tables/{id}` | OWNER | Same table fields | Updated table DTO | 400 validation; 401/403/404 |
| `DELETE /api/tables/{id}` | OWNER | None | 204; soft-deactivates | 401/403/404; 409 future active reservations |
| `GET /api/floor-plans` and `GET /api/floor-plans/{id}` | Authenticated | None | Floor-plan DTO(s) | 401/404 |
| `POST /api/floor-plans` | OWNER | `{ name, layoutData }` | 201 floor-plan DTO | 400 validation; 401/403 |
| `PUT /api/floor-plans/{id}` | OWNER | `{ name, layoutData }` | Updated floor-plan DTO | 400 validation; 401/403/404 |

Increment 1/2 auth, profile, password reset and health endpoints remain as documented in the Increment 2 report.

## Frontend routes

| Route | Access | Function |
|---|---|---|
| `/diner` | DINER | Loads upcoming reservation count from the dashboard API and links to booking/list pages |
| `/reserve` | DINER | Searches live availability, selects a table, books and redirects to checkout when a payment URL is returned |
| `/reservations` | DINER | Shows owned reservations, payment state, modify and cancel actions |
| `/staff` | STAFF | Loads today's reservation count and cover count |
| `/today` | STAFF, OWNER | Selects date and status filter; shows table, party, time, state and payment; provides valid staff actions |
| `/owner` | OWNER | Loads active table count, today's reservations and table utilization |
| `/tables` | OWNER | Creates, edits and deactivates tables using the API |
| `/floor-plan` | OWNER | Creates floor plans and saves table positions from the placement grid; positions reload from the API |
| `/reports` | OWNER | Generates date-range reservation reports |
| `/profile`, `/forgot-password`, `/reset-password` | Existing access rules | Increment 2 account flows |

Unused placeholder routes (staff management and table status) were removed from the route tree and navbar because they are not required by the supplied SRS. Staff and owner dashboards link to implemented pages.

## Database changes

Hibernate `ddl-auto=update` remains enabled.

- Added `reservations`: UUID primary key; user and table foreign keys; date, start/end times, party size, status, created/updated timestamps. Indexed by date/table/status.
- Added `payments`: UUID primary key; reservation foreign key; amount, method, `PENDING`/`PAID`/`FAILED`, PayMongo reference, checkout session ID/URL, and paid timestamp.
- Added `email_notifications`: UUID primary key; reservation foreign key; `CONFIRMATION`/`CHANGE_NOTICE`/`REMINDER` type; `SENT`/`FAILED`/`LOGGED` status; sent timestamp.
- Existing `floor_plans` and `restaurant_tables` remain in use. Table and floor-plan API responses now use DTOs. Tables are soft-deactivated through the existing active flag.

## Business rules and validation

- Reservation slot length is configurable with `app.reservation.duration-minutes` (default 90). An overlap is `existing.start < requested.end && requested.start < existing.end` on the same table/date, for BOOKED or SEATED reservations.
- Available tables must be active and have capacity at least the party size. Results are ordered by capacity ascending.
- Booking and modification lock the table row pessimistically and re-check availability inside a transaction. Conflicts return 409 with “Table is no longer available.” Slots that wrap past midnight are rejected.
- Dates/times must be in the future and party size must be at least one and fit the selected table. Modification retains the assigned table and validates its capacity/availability while excluding the reservation itself.
- Diner cancellation is limited to owned, future BOOKED reservations. It changes status to CANCELLED and pending deposits to FAILED. Staff transitions are BOOKED → SEATED/NO_SHOW/CANCELLED and SEATED → COMPLETED.
- Table removal is a soft deactivation and is blocked while future BOOKED or SEATED reservations exist.
- No card details are collected or stored. The deposit amount is configurable (`PAYMENT_DEPOSIT_AMOUNT`, default PHP 500). PayMongo checkout creation failure is recorded as FAILED without rolling back the reservation.
- Email events run after the reservation transaction commits. Delivery failures are recorded without changing reservation state. In `dev` without a Resend key, notice content is logged and stored as LOGGED.
- Reports count all reservation records in the inclusive date range. No-show rate is `NO_SHOW / totalBookings`, or zero when the range is empty. Peak hours count reservation start hours.

## Security and authorization

- JWT subject supplies the diner identity for booking/list/update/cancel. Request bodies cannot select a user. Service ownership checks prevent access to another diner's reservation.
- Public registration creates unverified DINER accounts and sends a verification link. An email must be verified before login. Selecting Owner also stores a restaurant application; unverified applications are hidden from the admin queue. Only ADMIN may review applications, and only approval changes the account to OWNER. ADMIN credentials are configured server-side and cannot be publicly registered.
- Availability and diner reservation routes require DINER. Daily operations/status routes require STAFF or OWNER. Table/floor-plan writes and reports require OWNER.
- PayMongo webhook route is public only so PayMongo can reach it; the handler verifies HMAC-SHA256 over `timestamp + "." + raw body`, checks the mode-specific `te`/`li` signature using constant-time comparison, and rejects stale timestamps.
- Resend and PayMongo credentials are environment configuration. `application.properties` remains gitignored; new integration settings are documented in `application.properties.example`.

## Automated verification

| Suite/check | Result |
|---|---|
| `./mvnw clean test` in `tabletap/` | Passed: 23 tests, 0 failures, 0 errors after the scope change |
| Increment 1/2 auth/dashboard regressions | Passed: `AuthAndDashboardTests`, `Increment2Tests`, `TabletapApplicationTests` |
| Reservation integration | Passed: availability capacity/overlap, booking conflicts, past-date rejection, modification self-exclusion, cancellation release, ownership, future-reservation table deactivation protection, staff transitions and concurrent double-booking (exactly one succeeds) |
| Reports integration | Passed: totals, no-show rate, peak hour counts, reversed range and role restrictions |
| Email integration | Passed: mocked Resend failure leaves booking committed and records FAILED |
| Payment integration | Passed: mocked checkout response; valid signature updates payment; invalid signature rejected; duplicate event is idempotent |
| Owner application integration | Checks applicant stays DINER until approval and that signup cannot request ADMIN |
| Email verification integration | Checks new signup cannot sign in before verification and succeeds after redeeming the emailed token |
| Email verification integration | Checks signup is unverified, login is denied before verification, and login succeeds after redeeming the email token |
| `npm run build` in `tabletap-web/` | Passed: Vite production build |

The tests use the configured in-memory H2 database. No live Supabase, Resend or PayMongo calls were made for verification.

## Manual browser checklist

- [ ] Configure a local database, JWT secret, ADMIN seed credentials and SMTP; start backend and frontend. For local testing without SMTP, run with the `dev` Spring profile and use the logged verification link.
- [ ] Configure SMTP delivery, register a diner, follow the verification link, then log in and verify diner dashboard and navbar access.
- [ ] Choose Restaurant owner at signup; verify admin cannot see the application until its email is verified.
- [ ] Sign in as ADMIN at `/admin`, approve the application, then sign out and back in as the applicant to verify owner access.
- [ ] As the approved owner, create a restaurant menu and floor plan, then add and position tables.
- [ ] As a diner, browse restaurants and verify the restaurant address, menu, floor plan and restaurant-scoped availability.
- [ ] Search availability with different dates/times/party sizes; book a table; verify the reservation appears under My Reservations.
- [ ] With PayMongo test credentials, follow the checkout URL and verify the signed webhook changes the displayed payment status.
- [ ] Modify a reservation's date/time/party size; attempt a conflicting time; verify the error and table assignment behavior.
- [ ] Cancel before start; verify the slot reappears. Attempt cancellation after start and verify rejection.
- [ ] Log in as STAFF; filter today's reservations; seat, complete and no-show valid bookings; verify invalid transitions are rejected.
- [ ] Log in as OWNER; create a floor plan and tables, place/reload positions, edit a table, and try deactivating a table with a future reservation.
- [ ] Generate reports for a range with bookings and an empty range.
- [ ] Configure Resend test sender; verify confirmation, change and scheduled reminder delivery and corresponding notification records.
- [ ] Verify DINER cannot access daily operations/reports, STAFF cannot write tables/reports, and only OWNER sees table/floor-plan/report routes.
- [ ] Check diner pages at desktop and mobile viewport widths.

## Known limitations

- The repo does not contain `docs/SRS.pdf`; this report uses the complete SRS text supplied in the task.
- Supabase connectivity and a real browser journey were not exercised in this environment. The manual checklist remains to be completed against the configured application.
- Resend delivery requires an API key and verified sender. Live delivery was not tested; dev mode logs the message instead.
- PayMongo checkout and webhook handling were verified with mocked checkout responses and locally generated signatures only. A test-mode key, configured webhook endpoint, and publicly reachable HTTPS backend are needed to complete provider verification. Payment failures do not roll back a reservation; a canceled reservation with an already PAID deposit does not currently trigger an automated refund.
- The hosted checkout methods displayed depend on the merchant's PayMongo account capabilities. The implementation requests card, GCash and QR Ph; GoTyme is available to pay through QR Ph rather than as a separate PayMongo checkout method. Live provider acceptance still requires account activation, credentials and a publicly reachable webhook.
- This project stores configuration in local `application.properties` for backend development; configure all secrets outside Git before use.
- Existing floor plans without a restaurant association are kept working as legacy plans. New multi-restaurant plans are associated with an approved owner's restaurant. Existing reservation operations and reports have not yet been fully partitioned by restaurant, so the expanded multi-restaurant workflow should be considered a first functional pass rather than complete tenant isolation.
