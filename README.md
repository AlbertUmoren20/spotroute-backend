# SpotRoute Backend — Spring Boot

**What Is SpotRoute**

SpotRoute is a carpooling and shared-mobility technology platform developed to address the daily transportation needs of Lagos commuters. The platform connects private vehicle owners with commuters travelling along the same route, converting unused vehicle capacity into an affordable, comfortable, and reliable mode of transport.

SpotRoute occupies the space between costly private ride-hailing services and overcrowded public transit: it offers the comfort and safety of a private vehicle, shared among passengers travelling the same route, at a fixed and transparent price agreed in advance.

## Stack

| Layer | Technology |
|---|---|
| Framework | Spring Boot 3.2 |
| Language | Java 17 |
| Build | Maven |
| Database | MySQL 8 |
| ORM | Spring Data JPA / Hibernate |
| Auth | Spring Security + JWT (jjwt 0.12.5) |
| Payments | Flutterwave v3 REST API |
| HTTP Client | Spring WebFlux WebClient |

---

## Prerequisites

- Java 17+
- Maven 3.9+
- MySQL 8+

---

## Setup

```bash
cd spotroute-backend

# 1. Copy env file
cp .env.example .env
# Edit .env and fill in your DB credentials, JWT secret, Flutterwave keys

# 2. Create the MySQL database
mysql -u root -p -e "CREATE DATABASE spotroute CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 3. Run — schema is auto-created by Hibernate, routes are seeded on first boot
./mvnw spring-boot:run
```

The server starts on **http://localhost:8080/api**.

---

## Environment Variables

| Variable | Description | Default |
|---|---|---|
| `DB_HOST` | MySQL host | `localhost` |
| `DB_PORT` | MySQL port | `...` |
| `DB_NAME` | Database name | `spotroute` |
| `DB_USER` | MySQL user | `root` |
| `DB_PASSWORD` | MySQL password | _(empty)_ |
| `JWT_SECRET` | HS256 signing secret (32+ chars) | see `.env.example` |
| `JWT_EXPIRATION_MS` | Token lifetime in ms | `86400000` (24h) |
| `FLUTTERWAVE_SECRET_KEY` | Flutterwave secret key | — |
| `FLUTTERWAVE_PUBLIC_KEY` | Flutterwave public key | — |
| `TWILIO_ACCOUNT_SID` | Twilio account SID used for Verify | _(empty)_ |
| `TWILIO_AUTH_TOKEN` | Twilio auth token used for Verify | _(empty)_ |
| `TWILIO_VERIFY_SERVICE_SID` | Twilio Verify service SID for registration OTP | _(empty)_ |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed origins | `http://localhost:3000,http://localhost:5000` |
| `SUPPORT_WHATSAPP` | WhatsApp support number or link returned in account profile | _(empty)_ |
| `SUPPORT_EMAIL` | Support email returned in account profile | _(empty)_ |
| `SUPPORT_INSTAGRAM` | Instagram support profile returned in account profile | _(empty)_ |

---

## API Reference

All responses follow the envelope:
```json
{ "success": true, "message": "...", "data": { ... } }
```

### Auth — `/api/auth`

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/otp/request` | Public | Send a registration verification code |
| POST | `/auth/otp/verify` | Public | Verify the code and return a short-lived registration token |
| POST | `/auth/register` | Public | Create an account with a verified phone |
| POST | `/auth/login` | Public | Login, returns JWT |
| GET | `/auth/me` | Bearer | Current user profile |

Request a code with `{"phoneNumber":"+2348012345678"}`, then verify using the
returned `challengeId`, phone number, and code. Pass the resulting
`verificationToken` with the account details to `/auth/register`. Configure Twilio
Verify credentials before enabling this flow; set its code length to match the
mobile screen's four-digit entry.

**Register body:**
```json
{
  "firstName": "Ada",
  "lastName": "Lovelace",
  "email": "ada@example.com",
  "password": "Passw0rd!",
  "phoneNumber": "+2348012345678",
  "verificationToken": "<short-lived-token>",
  "dateOfBirth": "1998-06-15",
  "gender": "female",
  "city": "Lagos",
  "referralSource": "social"
}
```

Profile photo upload is public for pre-registration. `POST /api/file/upload/profile-picture`
accepts multipart field `file` and returns base64 image data. Pass that value as
`profilePictureUrl` in the registration body.

---

### Rides — `/api/rides`

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/rides/available` | Public | All upcoming scheduled rides |
| POST | `/rides` | DRIVER | Publish a new ride |
| GET | `/rides/my` | DRIVER | Driver's own rides |

**Create ride body:**
```json
{
  "routeId": "<uuid>",
  "departureTime": "2025-06-01T08:00:00",
  "totalSeats": 4
}
```

---

### Routes — `/api/routes`

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/routes` | Public | All available routes |

Default seeded routes (inserted on first boot):
- Gbagada → Victoria Island — ₦1,000
- Yaba → Lekki — ₦1,500
- Surulere → Ikoyi — ₦800
- Ikeja → Marina — ₦1,200

---

### Bookings — legacy non-versioned reference

The mobile booking API is available at `/api/v1/bookings`. Booking creation
requires `rideId` because a route can have multiple scheduled departures. The
request accepts `routeId`, `rideId`, `pickupStopId`, `dropoffStopId`, and `seats`;
the backend checks route/stop membership, stop order, and availability, then
calculates the total from the server's route price. New bookings reserve seats and
begin as `pending_payment`.

The mobile API supports `GET /v1/bookings?status=upcoming&page=1&limit=20`,
`GET /v1/bookings/{id}`, `POST /v1/bookings/{bookingId}/payments`,
`POST /v1/bookings/{bookingId}/payments/verify`, and
`POST /v1/bookings/{bookingId}/cancel`. Wallet payment debits and confirms
atomically; cash confirms with `pay_on_ride`; transfer remains pending until
Flutterwave verification confirms settlement. Only unpaid bookings can currently
be cancelled. Refund and paid-booking cancellation rules still require product
confirmation.

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/bookings` | Bearer | Create a booking |
| GET | `/bookings/user/me` | Bearer | Current user's bookings |
| GET | `/bookings/{id}` | Bearer | Single booking |

**Create booking body:**
```json
{
  "rideId": "<uuid>",
  "seatCount": 2,
  "pickupPoint": "Gbagada Phase 1"
}
```

---

### Payments — legacy reference (use the booking payment endpoints above)

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/payments/initialize` | Bearer | Get Flutterwave payment link |
| POST | `/payments/verify` | Bearer | Verify transaction after redirect |
| POST | `/payments/webhook` | Public | Flutterwave webhook receiver |

**Initialize body:**
```json
{
  "bookingId": "<uuid>",
  "redirectUrl": "http://localhost:5000/payment/callback"
}
```

**Verify body:**
```json
{
  "transactionId": "1234567",
  "paymentReference": "SPR-XXXXXXXXXXXX"
}
```

On successful verification the booking status → `CONFIRMED`, driver wallet is credited automatically.

---

### Wallet — `/api/wallet` _(DRIVER only)_

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/wallet` | DRIVER | Balance + transaction history |
| POST | `/wallet/payout` | DRIVER | Request a payout |

**Payout body:**
```json
{
  "amount": 5000.00,
  "accountNumber": "0123456789",
  "bankCode": "044",
  "accountName": "Ada Lovelace"
}
```

---

### User Account — `/api/v1/users/me`

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/v1/users/me` | User | Rider profile plus support contacts, emergency contact, wallet balance and funding history |
| PATCH | `/v1/users/me` | User | Update rider profile fields |
| POST | `/v1/users/me/emergency-contact` | User | Add or update emergency contact |
| POST | `/v1/users/me/wallet/fund` | User | Start Flutterwave wallet funding |
| POST | `/v1/users/me/wallet/verify` | User | Verify payment and credit wallet |

`GET /v1/users/me` includes the profile fields at the top level and retains the
existing account metadata (`profile`, `support`, `emergencyContact`, and `wallet`).
`PATCH /v1/users/me` accepts any subset of `firstName`, `lastName`, `dateOfBirth`,
`gender`, `city`, `referralSource`, and `profilePictureUrl`; email and phone number
are read-only. The response `data` contains the updated profile.

Emergency contact body:
```json
{
  "fullName": "Grace Hopper",
  "phoneNumber": "+2348012345678",
  "relationship": "Sister"
}
```

Wallet funding body:
```json
{
  "amount": 5000.00,
  "redirectUrl": "https://example.com/payment/callback"
}
```

After payment, verify with the provider's transaction ID and the `paymentReference`
returned by the funding endpoint. The wallet is credited only after the provider
confirms the matching reference, amount, and currency. Account-profile support values
are configured through `SUPPORT_WHATSAPP`, `SUPPORT_EMAIL`, and `SUPPORT_INSTAGRAM`.

---

### Health

| Method | Path | Auth |
|---|---|---|
| GET | `/health` | Public |

---

## Quick Test (curl)

```bash
# Register a user
curl -s -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Ada","email":"ada@example.com","password":"Passw0rd!","phone":"+2348012345678","role":"USER"}' | jq .

# Login and capture token
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"ada@example.com","password":"Passw0rd!"}' | jq -r '.data.token')

# Get available rides
curl -s http://localhost:8080/api/rides/available | jq .

# Register a driver
curl -s -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Chidi","email":"chidi@example.com","password":"Passw0rd!","phone":"+2348099999999","role":"DRIVER","carModel":"Toyota Camry","carPlate":"LND-001AB","carColor":"Black"}' | jq .

DRIVER_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"chidi@example.com","password":"Passw0rd!"}' | jq -r '.data.token')

# Get routes
ROUTE_ID=$(curl -s http://localhost:8080/api/routes | jq -r '.data[0].id')

# Create a ride
RIDE_ID=$(curl -s -X POST http://localhost:8080/api/rides \
  -H "Authorization: Bearer $DRIVER_TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"routeId\":\"$ROUTE_ID\",\"departureTime\":\"2026-12-01T08:00:00\",\"totalSeats\":4}" | jq -r '.data.id')

# Book the ride
curl -s -X POST http://localhost:8080/api/bookings \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"rideId\":\"$RIDE_ID\",\"seatCount\":1,\"pickupPoint\":\"Gbagada Phase 1\"}" | jq .
```

---

## Project Structure

```
src/main/java/com/spotroute/
├── SpotRouteApplication.java
├── config/
│   ├── DataSeeder.java          # Seeds default routes on first boot
│   └── SecurityConfig.java      # Spring Security + CORS
├── controller/
│   ├── AuthController.java
│   ├── BookingController.java
│   ├── HealthController.java
│   ├── PaymentController.java
│   ├── RideController.java
│   ├── RouteController.java
│   └── WalletController.java
├── dto/
│   ├── request/                 # Validated inbound payloads
│   └── response/                # Outbound API shapes
├── entity/                      # JPA entities (MySQL tables)
├── exception/                   # Custom exceptions + GlobalExceptionHandler
├── middleware/
│   ├── CustomUserDetailsService.java
│   └── JwtAuthFilter.java
├── repository/                  # Spring Data JPA repositories
├── service/                     # Business logic
└── util/
    └── JwtUtil.java
```

---

## Frontend Integration

The React frontend expects `REACT_APP_API_URL=http://localhost:8080/api`.