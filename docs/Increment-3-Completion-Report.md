# TableTap Increment 3 Completion Report

**Course:** IT342-G01 Systems Integration and Architecture 1  
**Increment:** Core System Features Implementation  
**SRS basis:** The full SRS text and diagram details supplied in the project request (SRS v1.0, Nov. 5, 2026). `docs/SRS.pdf` was not present in the repository.

## Functional requirements

| Feature | SRS functional requirement IDs | Priority | Status | Notes |
|---|---|---|---|---|
| Availability and double-booking prevention | FR-1.1–FR-1.5 | Core | Completed | Search filters active tables by capacity and overlapping active reservations. Booking and modification lock the table and re-check availability in a transaction. Cancellation releases the slot. |
| Booking, modification and cancellation | FR-2.1–FR-2.4 | Core | Completed | Diners book a selected table, see only their own reservations, modify date/time/party size on the assigned table, and cancel a future BOOKED reservation. |
| Reservation email notices and reminders | FR-2.5–FR-2.7 | Additional | Partial | Resend client, after-commit confirmation/change notices, notification records and scheduled reminders are implemented. Mocked failure test confirms a failed email does not undo a booking. Live Resend delivery and sender-domain setup were not verified. |
| Deposit payment and webhook updates | FR-3.1–FR-3.5 | Additional | Partial | Pending payment rows, hosted checkout request, payment URL/status display and signed, idempotent webhook updates are implemented. Mocked tests pass; no live PayMongo test keys or public webhook endpoint were available to verify the external flow. |
| Table/floor-plan management and staff dashboard | FR-4.1–FR-4.6 | Core | Completed | Owner can create/edit/deactivate tables and persist floor-plan positions. Deactivation is blocked when future active reservations exist. Staff/owner can view daily reservations and staff actions enforce status transitions. |
| Reservation reports | FR-5.1–FR-5.5 | Additional | Completed | Owner-only date-range report returns total reservations, no-show rate and counts by start hour. |
| Login and role access | FR-6.1–FR-6.5 | Additional (supporting) | Completed | Increment 1/2 auth flows remain in place and pass regression tests. Registration offers Diner by default and invite-code-gated Owner signup; Staff cannot self-register. |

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
| `POST /api/auth/register` | Public | `{ fullName, email, phone, password, accountType?, ownerSignupCode? }`; account type defaults to DINER | 201 auth response and JWT | 400 validation/unsupported account type; 403 missing/invalid owner code; 409 duplicate email |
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
- Public registration supports diner accounts by default. OWNER registration requires the server-configured `OWNER_SIGNUP_CODE`; clients cannot self-assign STAFF or OWNER by sending an arbitrary role.
- Availability and diner reservation routes require DINER. Daily operations/status routes require STAFF or OWNER. Table/floor-plan writes and reports require OWNER.
- PayMongo webhook route is public only so PayMongo can reach it; the handler verifies HMAC-SHA256 over `timestamp + "." + raw body`, checks the mode-specific `te`/`li` signature using constant-time comparison, and rejects stale timestamps.
- Resend and PayMongo credentials are environment configuration. `application.properties` remains gitignored; new integration settings are documented in `application.properties.example`.

## Automated verification

| Suite/check | Result |
|---|---|
| `./mvnw clean test` in `tabletap/` | Passed: 24 tests, 0 failures, 0 errors |
| Increment 1/2 auth/dashboard regressions | Passed: `AuthAndDashboardTests`, `Increment2Tests`, `TabletapApplicationTests` |
| Reservation integration | Passed: availability capacity/overlap, booking conflicts, past-date rejection, modification self-exclusion, cancellation release, ownership, future-reservation table deactivation protection, staff transitions and concurrent double-booking (exactly one succeeds) |
| Reports integration | Passed: totals, no-show rate, peak hour counts, reversed range and role restrictions |
| Email integration | Passed: mocked Resend failure leaves booking committed and records FAILED |
| Payment integration | Passed: mocked checkout response; valid signature updates payment; invalid signature rejected; duplicate event is idempotent |
| Owner signup integration | Passed: valid invite creates OWNER, invalid code is rejected, and STAFF self-registration is rejected |
| `npm run build` in `tabletap-web/` | Passed: Vite production build |

The tests use the configured in-memory H2 database. No live Supabase, Resend or PayMongo calls were made for verification.

## Manual browser checklist

- [ ] Configure a local database, JWT secret, and optional owner/staff seed accounts; start backend and frontend.
- [ ] Register a diner, log in, and verify diner dashboard count and navbar access.
- [ ] Configure an owner signup code; verify Owner registration succeeds with it and fails with an incorrect code.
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
- The hosted checkout methods displayed depend on the merchant's PayMongo account capabilities. The implementation requests card, GCash and Maya; provider acceptance was not verified.
- This project stores configuration in local `application.properties` for backend development; configure all secrets outside Git before use.
