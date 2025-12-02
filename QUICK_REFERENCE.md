# Event Ticketing System - Quick Reference

## Quick Start Commands

### Start PostgreSQL (Docker)
```bash
docker-compose up -d
```

### Build Project
```bash
mvn clean install
```

### Run Application
```bash
mvn spring-boot:run
```

### Run Tests
```bash
mvn test
```

### Stop PostgreSQL
```bash
docker-compose down
```

## Common Operations

### Create a Complete Booking Flow

1. **Create User**
   ```bash
   curl -X POST http://localhost:8080/api/users -H "Content-Type: application/json" -d '{"name":"John","email":"john@test.com","phone":"1234567890"}'
   ```

2. **Create Event**
   ```bash
   curl -X POST http://localhost:8080/api/events -H "Content-Type: application/json" -d '{"name":"Concert","description":"Great show","eventDate":"2024-12-31T20:00:00","venue":"Arena","totalSeats":100,"ticketPrice":50.00}'
   ```

3. **Make Booking**
   ```bash
   curl -X POST http://localhost:8080/api/bookings -H "Content-Type: application/json" -d '{"eventId":1,"userId":1,"numberOfSeats":2}'
   ```

4. **Confirm Payment**
   ```bash
   curl -X POST "http://localhost:8080/api/payments/confirm/1?paymentReference=PAY-123"
   ```

## Concurrency Testing

### Multiple Concurrent Bookings (PowerShell)
```powershell
1..10 | ForEach-Object -Parallel {
    Invoke-RestMethod -Uri "http://localhost:8080/api/bookings" -Method Post -ContentType "application/json" -Body '{"eventId":1,"userId":1,"numberOfSeats":1}'
} -ThrottleLimit 10
```

## Monitoring

### Check Event Availability
```bash
curl http://localhost:8080/api/events/1
```

### Check User Bookings
```bash
curl http://localhost:8080/api/bookings/user/1
```

### Check Event Bookings
```bash
curl http://localhost:8080/api/bookings/event/1
```

## Configuration

### Default Settings
- **Port**: 8080
- **Payment Timeout**: 15 minutes
- **Expiration Check**: Every 5 minutes
- **Database**: PostgreSQL on localhost:5432

### Change Port
```properties
# application.properties
server.port=9090
```

## Troubleshooting

### Database Connection Error
1. Check PostgreSQL is running: `docker ps` or `pg_isready`
2. Verify credentials in application.properties
3. Check database exists: `psql -U postgres -l`

### Optimistic Lock Exception
- This is normal under high concurrency
- The system automatically retries (max 3 times)
- If persistent, check test scenarios

### Tests Failing
- Ensure H2 dependency is in pom.xml
- Check application-test.properties configuration
- Clean and rebuild: `mvn clean test`

## Key URLs

- **Application**: http://localhost:8080
- **H2 Console** (if enabled): http://localhost:8080/h2-console
- **Actuator** (if enabled): http://localhost:8080/actuator

## Project Structure

```
src/
├── main/
│   ├── java/com/ticketing/
│   │   ├── config/          # Application configuration
│   │   ├── controller/      # REST endpoints
│   │   ├── dto/             # Request/Response objects
│   │   ├── entity/          # JPA entities
│   │   ├── exception/       # Exception handling
│   │   ├── repository/      # Data access
│   │   ├── scheduler/       # Scheduled tasks
│   │   └── service/         # Business logic
│   └── resources/
│       └── application.properties
└── test/
    └── java/com/ticketing/
        ├── integration/     # Integration tests
        └── service/         # Unit tests
```

## Performance Tips

1. **Connection Pooling**: Already configured with HikariCP
2. **Indexes**: Database indexes on booking queries
3. **Caching**: Consider adding for event listings
4. **Batch Processing**: Enabled in JPA configuration

## Security Notes

This is a demo application. For production:
- Add authentication (Spring Security + JWT)
- Implement rate limiting
- Add HTTPS/TLS
- Secure database credentials
- Add CORS configuration
- Implement audit logging
