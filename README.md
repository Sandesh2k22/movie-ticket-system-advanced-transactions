# Movie Ticket Booking System — Spring `@Transactional`  Project

A Spring Boot app whose only real purpose is to make
database transactions tangible. Every endpoint maps to a transaction
concept, and you can trigger success/failure scenarios on demand just by
changing one field in the request body.

## Quick recap: what is a transaction, and why do we care?

A **transaction** groups multiple database operations into one all-or-nothing
unit, guaranteeing **ACID**:

- **Atomicity** – all steps succeed, or none do.
- **Consistency** – the DB never ends up in a half-valid state.
- **Isolation** – concurrent transactions don't see each other's
  uncommitted changes.
- **Durability** – once committed, the result survives a crash.

For booking a movie ticket, "lock seat → create booking → take payment →
confirm booking" must be **one atomic unit**. If payment fails after the seat
is locked and the booking row is created, both of those must disappear too —
otherwise the seat is stuck as LOCKED forever and nobody can book it.

## Entity model

| Entity | Role |
|---|---|
| `Movie` | A show (title, theatre, showtime, price). |
| `Seat` | Belongs to a `Movie`. Has `status` (AVAILABLE/LOCKED/BOOKED) and a `@Version` column for optimistic locking. |
| `Customer` | Who is booking. |
| `Booking` | Links customer + movie + seat. Has `status` (PENDING/CONFIRMED/FAILED/CANCELLED). |
| `Payment` | 1:1 with `Booking`. Has `status` (PENDING/SUCCESS/FAILED). |
| `TransactionLog` | Audit trail used to demonstrate propagation (see below). |

## API endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/movies` | View movies |
| GET | `/api/movies/{movieId}/seats` | View available seats for a movie |
| POST | `/api/bookings` | Book a ticket (the main transaction demo) |
| GET | `/api/bookings/{id}` | View a booking |
| POST | `/api/bookings/{id}/cancel` | Cancel a booking and free the seat |

Seed data is created automatically on first run by `DataSeeder`: 2 movies
(ids 1 and 2), 5 seats each (ids 1–10), 2 customers (ids 1 and 2).

## The transaction flow — `BookingService.bookTicket()`

This single `@Transactional` method ([BookingService.java](src/main/java/com/movieticket/app/service/BookingService.java)) is the
heart of the project:

```
1. Check Seat Availability   -> read Seat, must be AVAILABLE
2. Lock Seat                 -> Seat.status = LOCKED   (write #1)
3. Create Booking            -> insert Booking, PENDING (write #2)
4. Process Payment           -> insert Payment          (write #3, can fail)
5. Confirm Booking            -> Booking = CONFIRMED, Seat = BOOKED
```

If step 4 throws, **writes #1 and #2 are rolled back automatically** — the
seat goes back to AVAILABLE and the booking row never really existed from the
caller's point of view. That's the whole point of wrapping all five steps in
one `@Transactional` boundary.

### Try it: a successful booking

```bash
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"movieId":1,"seatId":1,"paymentMethod":"CARD"}'
```

Expected: `200 OK`, `bookingStatus: CONFIRMED`, `paymentStatus: SUCCESS`.
Call `GET /api/movies/1/seats` afterwards — seat A1 is gone (now BOOKED).

### Try it: unchecked exception → automatic rollback

```bash
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"movieId":1,"seatId":2,"paymentMethod":"INSUFFICIENT_FUNDS"}'
```

`PaymentService.processPayment()` throws `InsufficientFundsException`, which
**extends `RuntimeException`** (unchecked). Spring's default rollback rule —
*"roll back on any unchecked exception"* — applies with **no extra config**.

Result: `402 Payment Required`. Then call `GET /api/movies/1/seats` — seat A2
is **still AVAILABLE**, and `GET /api/bookings/2` (or whatever id it tried to
create) returns 404. Steps 2 and 3 were fully undone.

### Try it: checked exception → needs `rollbackFor`

```bash
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"movieId":1,"seatId":3,"paymentMethod":"EXPIRED_CARD"}'
```

`PaymentDeclinedException` **extends `Exception`** (checked). Spring's
default rule is *"commit on checked exceptions"* — if
`@Transactional(rollbackFor = PaymentDeclinedException.class)` were removed
from `bookTicket()`, this request would leave seat A3 stuck as LOCKED and a
PENDING booking behind, even though the HTTP response says payment failed.

**Experiment**: open [BookingService.java](src/main/java/com/movieticket/app/service/BookingService.java), remove
`rollbackFor = PaymentDeclinedException.class`, restart, repeat this request,
then check `GET /api/movies/1/seats` — seat A3 will be missing from the
available list (it's stuck as LOCKED) even though the booking "failed". Put
the `rollbackFor` back afterwards.

## Propagation: `REQUIRED` vs `REQUIRES_NEW`

[AuditLogService.java](src/main/java/com/movieticket/app/service/AuditLogService.java) writes a row to `transaction_logs`
every time `bookTicket()` reaches "booking created" and "booking confirmed".
It's called with **`Propagation.REQUIRES_NEW`** — a brand-new, independent
transaction that commits on its own, regardless of what happens to the
caller's transaction.

**Experiment**:
1. Run the `INSUFFICIENT_FUNDS` request above.
2. Query the `transaction_logs` table — you'll see a `BOOKING_CREATED` row
   for that attempt, **even though the booking and seat-lock were rolled
   back**. That's `REQUIRES_NEW` in action: it ran in its own transaction and
   committed independently.
3. Now edit `BookingService.bookTicket()` to call
   `auditLogService.logWithinCallerTransaction(...)` instead (which uses the
   default `Propagation.REQUIRED`, joining the caller's transaction). Repeat
   the failing request — this time the audit row **disappears too**, because
   it rolled back together with the booking.

This is also why `AuditLogService` is a **separate Spring bean**. If
`BookingService` had a private `@Transactional(REQUIRES_NEW)` method and
called it via `this.method(...)`, Spring's proxy would never see that call —
the annotation would be silently ignored. This is the classic
**self-invocation pitfall** with `@Transactional`. Calling a method on a
different bean (as we do here) goes through the proxy correctly.

## Isolation levels & concurrency

`bookTicket()` is annotated with `@Transactional(isolation = Isolation.READ_COMMITTED)`.
Combined with the `@Version` field on `Seat`, this gives you **optimistic
locking**:

- Two requests both read seat A4 as AVAILABLE.
- Both try to update it to LOCKED.
- The first `save()` to commit wins and bumps the seat's `version`.
- The second `save()` detects the stale `version` and throws
  `OptimisticLockingFailureException` → mapped to `409 Conflict` by
  `GlobalExceptionHandler`.

**Experiment**: fire two booking requests for the same `seatId` at nearly the
same time (e.g. two terminals running the `curl` command for `seatId: 4`
back-to-back). One should succeed with `CONFIRMED`; the other should get
`409 Conflict` — "Seat was just booked by someone else."

## Why @Transactional belongs in the SERVICE layer

- **Controller**: HTTP concerns only (status codes, request/response
  mapping). No transaction boundary here.
- **Repository**: each `save()`/`findById()` is one mini-transaction by
  default — too fine-grained for a multi-step business operation.
- **Service**: this is where a business use case ("book a ticket", "cancel a
  booking") is defined end-to-end, so it's the natural transaction boundary.
  See `bookTicket()` and `cancelBooking()` in
  [BookingService.java](src/main/java/com/movieticket/app/service/BookingService.java).

## Common `@Transactional` mistakes this project deliberately avoids

1. **Self-invocation** — calling a `@Transactional` method on `this` from
   within the same class bypasses the Spring proxy, so the annotation does
   nothing. `AuditLogService` is a separate bean specifically to avoid this.
2. **Putting `@Transactional` on the controller** — defeats the purpose of
   layering and couples HTTP concerns to persistence.
3. **Forgetting `rollbackFor` on checked exceptions** — `PaymentDeclinedException`
   would otherwise commit a half-finished booking. See the "checked exception"
   experiment above.
4. **No isolation/locking strategy for shared resources** — without
   `@Version` on `Seat`, two customers could both "successfully" book the
   same seat.

## Setup

1. Create a MySQL database `movie_ticket_db` (see
   [application.properties](src/main/resources/application.properties) for credentials —
   adjust as needed).
2. `mvn spring-boot:run`
3. Swagger UI: `http://localhost:8080/swagger-ui.html`
