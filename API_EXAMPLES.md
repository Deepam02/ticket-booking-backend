# Event Ticketing System - API Usage Examples

This document provides curl commands to test the API endpoints.

## 1. Create Users

```bash
# Create User 1
curl -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{
    "name": "John Doe",
    "email": "john@example.com",
    "phone": "1234567890"
  }'

# Create User 2
curl -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Jane Smith",
    "email": "jane@example.com",
    "phone": "0987654321"
  }'

# Get all users
curl http://localhost:8080/api/users
```

## 2. Create Events

```bash
# Create Event 1 - Rock Concert
curl -X POST http://localhost:8080/api/events \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Rock Concert 2024",
    "description": "An amazing rock concert featuring top bands",
    "eventDate": "2024-12-31T20:00:00",
    "venue": "Madison Square Garden",
    "totalSeats": 100,
    "ticketPrice": 75.00
  }'

# Create Event 2 - Jazz Night
curl -X POST http://localhost:8080/api/events \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Jazz Night",
    "description": "Smooth jazz evening with live performances",
    "eventDate": "2024-12-25T19:00:00",
    "venue": "Blue Note Jazz Club",
    "totalSeats": 50,
    "ticketPrice": 45.00
  }'

# Get all events
curl http://localhost:8080/api/events

# Get upcoming events
curl http://localhost:8080/api/events/upcoming

# Get available events
curl http://localhost:8080/api/events/available

# Get specific event (replace 1 with actual ID)
curl http://localhost:8080/api/events/1
```

## 3. Create Bookings

```bash
# Create booking for User 1, Event 1 (2 seats)
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": 1,
    "userId": 1,
    "numberOfSeats": 2
  }'

# Create booking for User 2, Event 1 (3 seats)
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": 1,
    "userId": 2,
    "numberOfSeats": 3
  }'

# Get booking by ID (replace 1 with actual ID)
curl http://localhost:8080/api/bookings/1

# Get bookings for a user (replace 1 with user ID)
curl http://localhost:8080/api/bookings/user/1

# Get bookings for an event (replace 1 with event ID)
curl http://localhost:8080/api/bookings/event/1
```

## 4. Process Payments

```bash
# Confirm payment (successful)
curl -X POST "http://localhost:8080/api/payments/confirm/1?paymentReference=PAY-123456789"

# Fail payment
curl -X POST "http://localhost:8080/api/payments/fail/2?reason=Insufficient%20funds"

# Generic payment processing (success)
curl -X POST http://localhost:8080/api/payments/process \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": 1,
    "success": true,
    "paymentReference": "PAY-STRIPE-123456"
  }'

# Generic payment processing (failure)
curl -X POST http://localhost:8080/api/payments/process \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": 2,
    "success": false,
    "paymentReference": "Card declined"
  }'
```

## 5. Cancel Booking

```bash
# Cancel a booking (only pending bookings can be cancelled)
curl -X POST "http://localhost:8080/api/bookings/1/cancel?reason=User%20cancelled"
```

## 6. Test Concurrency (Bash Script)

```bash
#!/bin/bash
# Test concurrent booking - 10 users trying to book 5 available seats

EVENT_ID=1
BASE_USER_ID=1

for i in {1..10}; do
  curl -X POST http://localhost:8080/api/bookings \
    -H "Content-Type: application/json" \
    -d "{
      \"eventId\": $EVENT_ID,
      \"userId\": $((BASE_USER_ID + i - 1)),
      \"numberOfSeats\": 1
    }" &
done

wait
echo "All concurrent requests completed"
```

## 7. Test Concurrency (PowerShell Script)

```powershell
# Test concurrent booking - 10 users trying to book 5 available seats

$eventId = 1
$baseUserId = 1
$jobs = @()

for ($i = 1; $i -le 10; $i++) {
    $userId = $baseUserId + $i - 1
    $body = @{
        eventId = $eventId
        userId = $userId
        numberOfSeats = 1
    } | ConvertTo-Json

    $jobs += Start-Job -ScriptBlock {
        param($body)
        Invoke-RestMethod -Uri "http://localhost:8080/api/bookings" `
            -Method Post `
            -ContentType "application/json" `
            -Body $body
    } -ArgumentList $body
}

$jobs | Wait-Job | Receive-Job
$jobs | Remove-Job

Write-Host "All concurrent requests completed"
```

## Expected Responses

### Successful Booking
```json
{
  "id": 1,
  "userId": 1,
  "userName": "John Doe",
  "eventId": 1,
  "eventName": "Rock Concert 2024",
  "numberOfSeats": 2,
  "totalAmount": 150.00,
  "status": "PENDING",
  "paymentDeadline": "2024-12-02T12:30:00",
  "createdAt": "2024-12-02T12:15:00"
}
```

### Error Response (Insufficient Seats)
```json
{
  "timestamp": "2024-12-02T12:15:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Only 3 seats available for this event"
}
```

### Error Response (Validation)
```json
{
  "timestamp": "2024-12-02T12:15:00",
  "status": 400,
  "error": "Validation Failed",
  "message": "Input validation failed",
  "validationErrors": {
    "numberOfSeats": "Must book at least 1 seat"
  }
}
```

## Quick Start Script

```bash
#!/bin/bash
# Complete flow: Create users, create event, make bookings, process payment

echo "1. Creating users..."
USER1=$(curl -s -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"John Doe","email":"john@example.com","phone":"1234567890"}' \
  | jq -r '.id')

USER2=$(curl -s -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Jane Smith","email":"jane@example.com","phone":"0987654321"}' \
  | jq -r '.id')

echo "Created users: $USER1, $USER2"

echo "2. Creating event..."
EVENT=$(curl -s -X POST http://localhost:8080/api/events \
  -H "Content-Type: application/json" \
  -d '{
    "name":"Test Concert",
    "description":"Test",
    "eventDate":"2024-12-31T20:00:00",
    "venue":"Test Venue",
    "totalSeats":10,
    "ticketPrice":50.00
  }' | jq -r '.id')

echo "Created event: $EVENT"

echo "3. Creating booking..."
BOOKING=$(curl -s -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d "{\"eventId\":$EVENT,\"userId\":$USER1,\"numberOfSeats\":2}" \
  | jq -r '.id')

echo "Created booking: $BOOKING"

echo "4. Confirming payment..."
curl -X POST "http://localhost:8080/api/payments/confirm/$BOOKING?paymentReference=PAY-TEST-123"

echo -e "\n5. Getting booking details..."
curl -s http://localhost:8080/api/bookings/$BOOKING | jq

echo -e "\nFlow completed!"
```

## Notes

- Replace IDs in URLs with actual IDs from responses
- Use `jq` for JSON formatting: `curl ... | jq`
- For Windows PowerShell, use `Invoke-RestMethod` instead of curl
- The scheduled task runs every 5 minutes to expire unpaid bookings
