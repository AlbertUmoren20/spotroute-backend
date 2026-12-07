# Spotroute mobile — backend API requests

**Status:** Draft contract for BE review. The paths and payloads below are proposals based on the current mobile flows; please confirm naming, required fields, and payment rules before implementation.

## Conventions

- The examples use the app's configured API base URL, currently `.../api/v1`. Paths below are relative to that base.
- Send `Authorization: Bearer <access-token>` on authenticated requests.
- JSON responses should follow the envelope already used by the app:

  ```json
  {
    "success": true,
    "message": "Request completed",
    "data": {}
  }
  ```

- Use appropriate HTTP status codes and return a useful `message` for failures. The app needs to distinguish validation errors, expired/invalid authentication, unavailable seats, insufficient wallet balance, and payment failures.
- Money amounts should be returned as numbers in NGN naira to match the current UI; please confirm if the API uses kobo instead. Dates/times should be ISO 8601 unless otherwise agreed.

## Already integrated — not requested as new endpoints

These are intentionally excluded from the endpoint requests below:

- `POST auth/login` — the app sends `{ "email", "password" }` and expects `data.token`, `data.refreshToken`, and `data.expireIn`.
- `GET v1/routes` — used by the route list. The response currently needs the additional route fields described under [Existing route-list response gap](#existing-route-list-response-gap); this is an extension to an existing integration, not a new endpoint request.
- `POST file/upload/profile-picture` — multipart upload; the app expects `data.url`.
- Destination search currently calls OpenStreetMap Nominatim directly; no Spotroute endpoint is needed for that integration.
- `POST auth/refresh` is called by the token-refresh code, but its path/body/response are explicitly marked as assumed in the app. It is not repeated as a new request here; please confirm its contract matches `{ "refreshToken": "..." }` and the existing auth-token response shape.

## 1. Registration and phone verification

The app contains a 4-digit phone verification screen and a create-password screen, but neither submits to BE yet. The signup screen does not currently expose a complete registration form, so the exact identifier and registration sequence need BE/product confirmation.

### Request a verification code

`POST auth/otp/request`

```json
{
  "phoneNumber": "+2348012345678"
}
```

Expected response:

```json
{
  "success": true,
  "message": "Verification code sent",
  "data": {
    "challengeId": "otp_challenge_123",
    "expiresIn": 300,
    "resendAfter": 60
  }
}
```

### Verify the code

`POST auth/otp/verify`

```json
{
  "challengeId": "otp_challenge_123",
  "phoneNumber": "+2348012345678",
  "code": "1234"
}
```

Expected response:

```json
{
  "success": true,
  "message": "Phone number verified",
  "data": {
    "verificationToken": "short_lived_registration_token",
    "phoneNumber": "+2348012345678",
    "verified": true
  }
}
```

### Create the account

`POST auth/register`

Proposed payload combining the password and profile details collected during onboarding. `email` is included because the existing login screen authenticates with email; please confirm whether it is required at registration.

```json
{
  "verificationToken": "short_lived_registration_token",
  "email": "rider@example.com",
  "password": "example-password",
  "firstName": "Ada",
  "lastName": "Okafor",
  "dateOfBirth": "1998-06-15",
  "gender": "female",
  "city": "Lagos",
  "referralSource": "social",
  "profilePictureUrl": "https://cdn.example.com/profiles/user-123.jpg"
}
```

Expected response:

```json
{
  "success": true,
  "message": "Account created",
  "data": {
    "token": "access-token",
    "refreshToken": "refresh-token",
    "expireIn": 3600,
    "user": {
      "id": "user-123",
      "firstName": "Ada",
      "lastName": "Okafor",
      "email": "rider@example.com",
      "phoneNumber": "+2348012345678",
      "dateOfBirth": "1998-06-15",
      "gender": "female",
      "city": "Lagos",
      "profilePictureUrl": "https://cdn.example.com/profiles/user-123.jpg"
    }
  }
}
```

## 2. Rider profile

The profile and home screens currently display mock user data; onboarding profile fields are not saved.

### Get the signed-in rider

`GET users/me`

Expected `data`:

```json
{
  "id": "user-123",
  "firstName": "Ada",
  "lastName": "Okafor",
  "email": "rider@example.com",
  "phoneNumber": "+2348012345678",
  "dateOfBirth": "1998-06-15",
  "gender": "female",
  "city": "Lagos",
  "referralSource": "social",
  "profilePictureUrl": "https://cdn.example.com/profiles/user-123.jpg"
}
```

### Update the signed-in rider

`PATCH users/me`

```json
{
  "firstName": "Ada",
  "lastName": "Okafor",
  "dateOfBirth": "1998-06-15",
  "gender": "female",
  "city": "Lagos",
  "referralSource": "social",
  "profilePictureUrl": "https://cdn.example.com/profiles/user-123.jpg"
}
```

Expected `data`: the updated user object in the same shape as `GET users/me`.

## 3. Route details (new)

The route list is integrated, but route selection/detail screens use mock route and driver data. A detail endpoint is needed to show the actual route, stops, driver, and vehicle for the selected route.

`GET routes/{routeId}`

Expected `data`:

```json
{
  "id": "route-123",
  "origin": "Victoria Island",
  "destination": "Lekki Phase 1",
  "description": "Victoria Island to Lekki Phase 1",
  "pricePerSeat": 1100,
  "departureTime": "2026-11-17T06:30:00+01:00",
  "seatsLeft": 3,
  "tag": "fastest",
  "stops": [
    {
      "id": "stop-1",
      "name": "Victoria Island",
      "latitude": 6.4281,
      "longitude": 3.4219,
      "sequenceOrder": 1
    },
    {
      "id": "stop-2",
      "name": "Lekki Phase 1",
      "latitude": 6.4474,
      "longitude": 3.43,
      "sequenceOrder": 2
    }
  ],
  "driver": {
    "id": "driver-123",
    "name": "Adewale Davis",
    "avatarUrl": "https://cdn.example.com/drivers/driver-123.jpg",
    "rating": 4.9,
    "completedTrips": 12,
    "bio": "Enjoys jazz music and a quiet ride.",
    "onTimeRate": 90,
    "verified": true,
    "vehicle": {
      "model": "Toyota Venza",
      "color": "Black",
      "doors": 4,
      "plateNumber": "KJG-123-XY",
      "photoUrl": "https://cdn.example.com/vehicles/vehicle-123.jpg"
    }
  }
}
```

## 4. Bookings and payment

The current payment and “Seat Booked” screens only navigate locally; no booking is created and no payment is processed. The server must validate the route, stop order, seat availability, and final price rather than trusting a client-calculated amount.

### Create a booking

`POST bookings`

```json
{
  "routeId": "route-123",
  "pickupStopId": "stop-1",
  "dropoffStopId": "stop-2",
  "seats": 2
}
```

Expected response:

```json
{
  "success": true,
  "message": "Booking created",
  "data": {
    "id": "booking-123",
    "status": "pending_payment",
    "routeId": "route-123",
    "pickupStop": {
      "id": "stop-1",
      "name": "Victoria Island"
    },
    "dropoffStop": {
      "id": "stop-2",
      "name": "Lekki Phase 1"
    },
    "seats": 2,
    "pricePerSeat": 1100,
    "totalAmount": 2200,
    "currency": "NGN",
    "departureTime": "2026-11-17T06:30:00+01:00",
    "createdAt": "2026-11-16T18:00:00+01:00"
  }
}
```

### Pay for a booking

`POST bookings/{bookingId}/payments`

```json
{
  "paymentMethod": "wallet"
}
```

`paymentMethod` is one of `wallet`, `cash`, or `transfer`. Expected response for a successful wallet payment:

```json
{
  "success": true,
  "message": "Payment completed",
  "data": {
    "bookingId": "booking-123",
    "bookingStatus": "confirmed",
    "payment": {
      "id": "payment-123",
      "method": "wallet",
      "status": "paid",
      "amount": 2200,
      "currency": "NGN",
      "paidAt": "2026-11-16T18:01:00+01:00"
    },
    "walletBalance": 5800
  }
}
```

For `cash`, return the booking as confirmed with a payment status such as `pay_on_ride`. For `transfer`, return the payment as `pending` with the transfer instructions/reference required to complete it. Do not report a transfer as paid until BE/payment-provider confirmation.

### List the rider's bookings

`GET bookings?status=upcoming&page=1&limit=20`

Expected `data`:

```json
{
  "items": [
    {
      "id": "booking-123",
      "status": "confirmed",
      "routeId": "route-123",
      "origin": "Victoria Island",
      "destination": "Lekki Phase 1",
      "pickupStop": { "id": "stop-1", "name": "Victoria Island" },
      "dropoffStop": { "id": "stop-2", "name": "Lekki Phase 1" },
      "seats": 2,
      "totalAmount": 2200,
      "currency": "NGN",
      "paymentMethod": "wallet",
      "departureTime": "2026-11-17T06:30:00+01:00",
      "driver": {
        "id": "driver-123",
        "name": "Adewale Davis",
        "avatarUrl": "https://cdn.example.com/drivers/driver-123.jpg"
      }
    }
  ],
  "page": 1,
  "limit": 20,
  "total": 1
}
```

### Get a booking

`GET bookings/{bookingId}`

Expected `data`: the full booking, payment, route, pickup/drop-off, and driver details needed by the booking confirmation and trip screens.

### Cancel a booking

`POST bookings/{bookingId}/cancel`

```json
{
  "reason": "Plans changed"
}
```

Expected response:

```json
{
  "success": true,
  "message": "Booking cancelled",
  "data": {
    "bookingId": "booking-123",
    "status": "cancelled",
    "cancelledAt": "2026-11-16T18:05:00+01:00",
    "refundAmount": 2200,
    "cancellationFee": 0,
    "currency": "NGN"
  }
}
```

The app currently only displays a cancel confirmation UI; cancellation rules, fees, and eligibility need BE/product confirmation.

## 5. Wallet and funding

Wallet balance, recent transactions, and bank funding details are currently hardcoded/mock data.

### Get wallet

`GET wallet`

Expected `data`:

```json
{
  "balance": 8000,
  "currency": "NGN"
}
```

### Get wallet transactions

`GET wallet/transactions?page=1&limit=20`

Expected `data`:

```json
{
  "items": [
    {
      "id": "transaction-123",
      "type": "credit",
      "title": "Wallet funded",
      "description": "By bank transfer",
      "amount": 2000,
      "currency": "NGN",
      "status": "successful",
      "createdAt": "2026-11-16T16:30:00+01:00"
    }
  ],
  "page": 1,
  "limit": 20,
  "total": 1
}
```

### Start a wallet-funding transfer

`POST wallet/funding-intents`

```json
{
  "amount": 5000
}
```

Expected response:

```json
{
  "success": true,
  "message": "Funding instructions created",
  "data": {
    "id": "funding-123",
    "status": "pending",
    "amount": 5000,
    "currency": "NGN",
    "reference": "SPOT-FUND-123",
    "bankName": "Example Bank",
    "accountName": "Spotroute/Ada Okafor",
    "accountNumber": "0123456789",
    "expiresAt": "2026-11-16T19:00:00+01:00"
  }
}
```

### Check funding status

`GET wallet/funding-intents/{fundingIntentId}`

Expected `data`:

```json
{
  "id": "funding-123",
  "status": "successful",
  "amount": 5000,
  "currency": "NGN",
  "reference": "SPOT-FUND-123",
  "completedAt": "2026-11-16T18:10:00+01:00",
  "walletBalance": 13000
}
```

The app's “I have transferred” action must not itself credit the wallet. BE should credit only after trusted payment-provider/bank confirmation; the mobile app can then check this status.

## 6. Trip tracking and driver rating

The tracking screen currently displays a fabricated driver position/status, and the rating screen does not submit its values.

### Get live trip status/location

`GET bookings/{bookingId}/tracking`

Expected `data`:

```json
{
  "bookingId": "booking-123",
  "status": "driver_arriving",
  "estimatedArrivalMinutes": 4,
  "driverLocation": {
    "latitude": 6.435,
    "longitude": 3.43,
    "updatedAt": "2026-11-17T06:20:00+01:00"
  },
  "pickupStop": {
    "id": "stop-1",
    "name": "Victoria Island",
    "latitude": 6.4281,
    "longitude": 3.4219
  },
  "dropoffStop": {
    "id": "stop-2",
    "name": "Lekki Phase 1",
    "latitude": 6.4474,
    "longitude": 3.43
  },
  "driver": {
    "id": "driver-123",
    "name": "Adewale Davis",
    "phoneNumber": "+2348012345678",
    "avatarUrl": "https://cdn.example.com/drivers/driver-123.jpg",
    "vehicle": {
      "model": "Toyota Venza",
      "color": "Black",
      "plateNumber": "KJG-123-XY"
    }
  }
}
```

Please also provide a real-time update mechanism (WebSocket, SSE, or an agreed polling interval) if the map should update live.

### Rate a completed trip

`POST bookings/{bookingId}/rating`

```json
{
  "rating": 5,
  "comment": "A smooth and comfortable ride."
}
```

Expected response:

```json
{
  "success": true,
  "message": "Rating submitted",
  "data": {
    "id": "rating-123",
    "bookingId": "booking-123",
    "driverId": "driver-123",
    "rating": 5,
    "comment": "A smooth and comfortable ride.",
    "createdAt": "2026-11-17T07:15:00+01:00"
  }
}
```

The UI currently allows submitting without selecting a star; please confirm whether rating is optional or required.

## 7. Notifications

The notifications screen is currently empty and describes booking, driver, and payment updates.

### List notifications

`GET notifications?page=1&limit=20`

Expected `data`:

```json
{
  "items": [
    {
      "id": "notification-123",
      "type": "booking_confirmed",
      "title": "Seat booked",
      "body": "Your ride to Lekki Phase 1 is confirmed.",
      "read": false,
      "createdAt": "2026-11-16T18:01:00+01:00",
      "resource": {
        "type": "booking",
        "id": "booking-123"
      }
    }
  ],
  "page": 1,
  "limit": 20,
  "total": 1,
  "unreadCount": 1
}
```

### Mark a notification as read

`PATCH notifications/{notificationId}`

```json
{
  "read": true
}
```

Expected `data`:

```json
{
  "id": "notification-123",
  "read": true,
  "readAt": "2026-11-16T18:02:00+01:00"
}
```

## Existing route-list response gap

`GET v1/routes` is already wired into the app and is intentionally not listed as a new endpoint. The app's route type marks `departureTime`, `seatsLeft`, and `tag` as `TODO(BE)`. Route matching also needs each stop's stable `id`, coordinates, and `sequenceOrder`. The route detail screen currently uses mock driver details, so either include a driver summary in this existing response or use the new `GET routes/{routeId}` endpoint above.

Please confirm that each existing route-list item can provide at least:

```json
{
  "id": "route-123",
  "origin": "Victoria Island",
  "destination": "Lekki Phase 1",
  "pricePerSeat": 1100,
  "description": "Victoria Island to Lekki Phase 1",
  "departureTime": "2026-11-17T06:30:00+01:00",
  "seatsLeft": 3,
  "tag": "fastest",
  "stops": [
    {
      "id": "stop-1",
      "name": "Victoria Island",
      "latitude": 6.4281,
      "longitude": 3.4219,
      "sequenceOrder": 1
    }
  ]
}
```

## BE decisions to confirm

1. Is registration identified by phone number, email, or both? The current login uses email, while the verification screen uses a phone number.
2. Are profile fields mandatory, and should account creation occur before or after collecting them?
3. What are the exact cancellation/refund rules and supported booking payment methods?
4. For transfer payments and wallet funding, which payment provider supplies the transfer instructions and confirms settlement?
5. Should trip tracking use polling or a real-time connection, and what trip/driver statuses should the app render?
6. Confirm the API base/path convention: `.env.example` sets a base ending in `/api/v1`, while the existing route client requests `v1/routes` (which would append an additional `/v1`).