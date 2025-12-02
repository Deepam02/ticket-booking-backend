# Event Ticketing System

A robust event ticket booking backend built with Java 17 and Spring Boot 3, featuring **event-driven architecture with Kafka** for concurrency-safe booking, rate limiting for security, and automatic booking expiration.

## 🎯 Features

- **Event-Driven Architecture**: Kafka-based async booking flow with partition ordering for concurrency safety
- **Rate Limiting**: Bucket4j-based protection (100 req/min general, 10 req/min for bookings)
- **Event Management**: Create and manage events with seat availability tracking
- **User Management**: Register and manage users
- **Booking Lifecycle**: PENDING → CONFIRMED/CANCELLED/EXPIRED states
- **Mock Payment Processing**: Simulate payment success/failure scenarios via Kafka events
- **Automatic Expiration**: Scheduled task cancels unpaid bookings and restores seats
- **RESTful APIs**: Clean REST endpoints with async responses (202 Accepted)
- **Request Tracking**: Track booking status via request ID
- **Comprehensive Testing**: Unit tests and integration tests with embedded Kafka

## 🏗️ Architecture

### Clean Layered Architecture

```
├── Controller Layer   (REST APIs)
├── Service Layer      (Business Logic + Kafka Producers)
├── Consumer Layer     (Kafka Event Processors)
├── Repository Layer   (Data Access)
└── Entity Layer       (Domain Models)
```

### Tech Stack

- **Java 17**
- **Spring Boot 3.2.0**
- **Spring Data JPA / Hibernate**
- **Apache Kafka** (event streaming)
- **PostgreSQL** (runtime database)
- **Bucket4j 8.7.0** (rate limiting)
- **H2** (testing database)
- **Maven** (build tool)
- **Lombok** (boilerplate reduction)
- **JUnit 5 + Awaitility** (testing)

## 🔒 Concurrency Strategy

The system uses **Kafka partition ordering** to ensure concurrency-safe bookings:

### Event-Driven Flow

```
1. Client → POST /api/bookings → Returns 202 Accepted with requestId
2. Service → Publishes BookingRequestEvent to Kafka
3. Kafka → Routes to partition based on eventId (same event = same partition)
4. Consumer → Processes requests sequentially per partition
5. Consumer → Creates booking or rejects if insufficient seats
6. Consumer → Publishes BookingResponseEvent
```

### Kafka Topics & Partitioning

- **booking-requests**: 3 partitions, partitioned by `eventId`
- **booking-responses**: 3 partitions, partitioned by `requestId`
- **payment-events**: 3 partitions, partitioned by `bookingId`

**Why it works:**
- All bookings for the same event go to the same partition
- Kafka guarantees ordering within a partition
- Sequential processing eliminates race conditions
- No database locks needed

### Idempotency

- Each booking request has a unique `requestId` (UUID)
- Consumer tracks processed requests in `ConcurrentHashMap`
- Duplicate requests are ignored

### Example: Concurrent Booking Flow

```
User A: POST booking for Event 1 → requestId=REQ-001 → Partition 0
User B: POST booking for Event 1 → requestId=REQ-002 → Partition 0
User C: POST booking for Event 2 → requestId=REQ-003 → Partition 1

Partition 0 Consumer:
  1. Process REQ-001 → Check seats (10 available) → Create booking → Decrement to 9
  2. Process REQ-002 → Check seats (9 available) → Create booking → Decrement to 8

Partition 1 Consumer:
  1. Process REQ-003 → (independent, processed in parallel)

✓ No race conditions due to sequential processing per event
```

## 🔐 Rate Limiting

Protects APIs from abuse using token bucket algorithm:

- **General endpoints**: 100 requests/minute per IP
- **POST /api/bookings**: 10 requests/minute per IP
- Returns `429 Too Many Requests` when limit exceeded
- Response headers: `X-Rate-Limit-Remaining`, `X-Rate-Limit-Retry-After-Seconds`

## 🚀 Getting Started

### Prerequisites

- Java 17 or higher
- PostgreSQL 12 or higher
- Docker & Docker Compose (for Kafka)
- Maven 3.6+

### Infrastructure Setup (Docker Compose)

The system requires Kafka and PostgreSQL. Use Docker Compose:

```bash
docker-compose up -d
```

This starts:
- **PostgreSQL** on port 5432
- **Zookeeper** on port 2181
- **Kafka** on ports 9092 (external) and 29092 (internal)
- **Kafka UI** on port 8090 (http://localhost:8090)

### Database Setup

Database is auto-created by Docker Compose. Default credentials:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/event_ticketing
spring.datasource.username=postgres
spring.datasource.password=postgres
```

### Running the Application

1. Start infrastructure:

```bash
docker-compose up -d
```

3. Run the application:
```bash
mvn spring-boot:run
```

The application will start on `http://localhost:8080`

### Running Tests

Run all tests including concurrency scenarios:
```bash
mvn test
```

Run specific test class:
```bash
mvn test -Dtest=ConcurrentBookingIntegrationTest
```

## 📚 API Documentation

### Base URL
```
http://localhost:8080/api
```

### Users API

#### Create User
```http
POST /api/users
Content-Type: application/json

{
  "name": "John Doe",
  "email": "john@example.com",
  "phone": "1234567890"
}
```

#### Get User by ID
```http
GET /api/users/{id}
```

#### Get All Users
```http
GET /api/users
```

### Events API

#### Create Event
```http
POST /api/events
Content-Type: application/json

{
  "name": "Rock Concert 2024",
  "description": "An amazing rock concert",
  "eventDate": "2024-12-31T20:00:00",
  "venue": "Madison Square Garden",
  "totalSeats": 1000,
  "ticketPrice": 75.00
}
```

#### Get Event by ID
```http
GET /api/events/{id}
```

#### Get All Events
```http
GET /api/events
```

#### Get Upcoming Events
```http
GET /api/events/upcoming
```

#### Get Available Events (with seats)
```http
GET /api/events/available
```

### Bookings API

#### Create Booking (Async)

```http
POST /api/bookings
Content-Type: application/json

{
  "eventId": 1,
  "userId": 1,
  "numberOfSeats": 2
}

Response: 202 Accepted
{
  "eventId": 1,
  "userId": 1,
  "numberOfSeats": 2,
  "status": "PROCESSING",
  "paymentReference": "550e8400-e29b-41d4-a716-446655440000",  // requestId for tracking
  "createdAt": "2024-12-02T12:15:00"
}
```

**Note:** Booking is processed asynchronously via Kafka. Use the `paymentReference` (requestId) to track status.

#### Track Booking Status

```http
GET /api/bookings/request/{requestId}

Response:
{
  "id": 1,
  "userId": 1,
  "userName": "John Doe",
  "eventId": 1,
  "eventName": "Rock Concert 2024",
  "numberOfSeats": 2,
  "totalAmount": 150.00,
  "status": "PENDING",  // or CONFIRMED, CANCELLED, EXPIRED
  "paymentReference": "550e8400-e29b-41d4-a716-446655440000",
  "paymentDeadline": "2024-12-02T12:30:00",
  "createdAt": "2024-12-02T12:15:01"
}
```

#### Get Booking by ID

```http
GET /api/bookings/{id}
```

#### Get User Bookings

```http
GET /api/bookings/user/{userId}
```

#### Get Event Bookings

```http
GET /api/bookings/event/{eventId}
```

#### Cancel Booking

```http
POST /api/bookings/{id}/cancel?reason=User%20requested
```

**Note:** Cancellation also goes through Kafka for consistency.

### Payment API

#### Process Payment (Generic)
```http
POST /api/payments/process
Content-Type: application/json

{
  "bookingId": 1,
  "success": true,
  "paymentReference": "PAY-123456789"
}
```

#### Confirm Payment
```http
POST /api/payments/confirm/{bookingId}?paymentReference=PAY-123456789
```

#### Fail Payment
```http
POST /api/payments/fail/{bookingId}?reason=Insufficient%20funds
```

## 🔄 Booking Lifecycle

```
PENDING ──────────────────────────────────────┐
   │                                           │
   │ Payment Success                           │ Timeout (15 min)
   │ /api/payments/confirm                     │ Scheduled Task
   ↓                                           ↓
CONFIRMED                                   EXPIRED
   │                                           
   │ (Cannot cancel)                           
   
PENDING ────────────────────────────────────→
   │ Payment Failure
   │ /api/payments/fail
   ↓
CANCELLED
```

## ⚙️ Configuration

Key configuration properties in `application.properties`:

```properties
# Payment timeout (minutes)
booking.payment.timeout.minutes=15

# Expiration check interval (cron: every 5 minutes)
booking.expiration.check.cron=0 */5 * * * *

# Database pool
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=5
```

## 🧪 Testing Concurrency

The project includes comprehensive concurrency tests:

### Test Scenarios
1. **Double Booking Prevention**: 20 threads booking 10 available seats
2. **Multi-Seat Booking**: 10 threads booking 2 seats each from 10 available
3. **Invalid State Transition**: Concurrent attempts to cancel confirmed bookings

Run concurrency tests:
```bash
mvn test -Dtest=ConcurrentBookingIntegrationTest
```

### Expected Results
- Only the exact number of available seats can be booked
- No double booking occurs even under high concurrency
- Failed bookings receive clear error messages
- Final seat count matches expected value

## 📊 Database Schema

### Tables
- **users**: User information
- **events**: Event details with seat tracking
- **bookings**: Booking records with status

### Key Indexes
- `idx_booking_user`: Fast user booking queries
- `idx_booking_event`: Fast event booking queries
- `idx_booking_status`: Status-based filtering
- `idx_booking_created_status`: Efficient expiration queries

## 🔍 Error Handling

The system provides clear error messages:

- **400 Bad Request**: Validation errors, business rule violations
- **404 Not Found**: Resource doesn't exist
- **409 Conflict**: Optimistic locking failure (automatically retried)
- **500 Internal Server Error**: Unexpected errors

Example error response:
```json
{
  "timestamp": "2024-12-02T12:15:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Only 5 seats available for this event"
}
```

## 🎓 Design Decisions

### Why Optimistic Locking?
- **Performance**: No database locks, better throughput
- **Scalability**: Works well with horizontal scaling
- **Retry-Friendly**: Natural fit with retry mechanisms
- **Trade-off**: Accepts occasional conflicts over blocking

### Why Not Pessimistic Locking?
- Would require database row locks
- Reduces concurrency and throughput
- Risk of deadlocks in complex scenarios
- Not suitable for distributed systems

### Alternatives Considered
1. **Database Row Locking**: Too restrictive, performance impact
2. **Distributed Locks (Redis)**: Adds complexity, external dependency
3. **Queue-Based**: Over-engineered for this use case

## 🛠️ Development

### Project Structure
```
src/main/java/com/ticketing/
├── config/              # Configuration classes
├── controller/          # REST controllers
├── dto/                 # Data transfer objects
├── entity/              # JPA entities
├── exception/           # Custom exceptions & handlers
├── repository/          # Data repositories
├── scheduler/           # Scheduled tasks
└── service/             # Business logic
```

### Building for Production
```bash
mvn clean package -DskipTests
java -jar target/event-ticketing-system-1.0.0.jar
```

## 📝 Future Enhancements

- Seat selection (specific seat numbers)
- Payment gateway integration (Stripe, PayPal)
- Email notifications
- Booking history and analytics
- Admin dashboard
- Rate limiting per user
- WebSocket for real-time seat availability

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch
3. Write tests for new functionality
4. Ensure all tests pass
5. Submit a pull request

## 📄 License

This project is created for educational and demonstration purposes.

## 👨‍💻 Author

Built with ❤️ using Spring Boot and clean architecture principles.

---

**Need Help?** Check the test files for usage examples or review the comprehensive JavaDoc in the code.
