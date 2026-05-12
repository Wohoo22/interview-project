# FlashSale Service

A high-performance backend service for user authentication and flash sales, built with **Java 17 + Spring Boot 3 + MySQL + Redis**.

---

## Prerequisites

- [Docker](https://www.docker.com/) & Docker Compose (recommended)
- OR: Java 17, Maven 3.8+, MySQL 8, Redis 7

---

## Quick Start (Docker)

```bash
docker compose up --build
```

The app starts on `http://localhost:8080`. MySQL and Redis are provisioned automatically. Database schema and seed data are applied via Flyway on first boot.

> On subsequent runs, use `docker compose up` (no `--build`).

---

## Manual Run (without Docker)

1. Start MySQL and create a database named `flashsale_db` with user `flashsale` / `flashsale123`.
2. Start Redis on `localhost:6379`.
3. Run the app:

```bash
./mvnw spring-boot:run
```

---

## API Reference

All responses follow the envelope:
```json
{ "success": true, "message": "...", "data": { ... } }
```

### Authentication

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/v1/auth/register` | Public | Register with email or phone |
| POST | `/api/v1/auth/verify-otp` | Public | Verify OTP sent after registration |
| POST | `/api/v1/auth/login` | Public | Login, returns JWT tokens |
| POST | `/api/v1/auth/logout` | Bearer | Invalidate access token |

**Register** — email or phone (one is required):
```json
POST /api/v1/auth/register
{
  "email": "user@example.com",
  "password": "Secret123!"
}
```

**Login** — `identifier` is email or phone:
```json
POST /api/v1/auth/login
{
  "identifier": "user@example.com",
  "password": "Secret123!"
}
```
Response includes `accessToken` and `refreshToken`.

**Verify OTP** — required before first login:
```json
POST /api/v1/auth/verify-otp
{
  "identifier": "user@example.com",
  "otpCode": "123456"
}
```
> OTP is printed to application logs (mock send).

---

### Flash Sale

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| GET | `/api/v1/flash-sale/current` | Bearer | List products in active flash sale sessions |
| POST | `/api/v1/flash-sale/purchase` | Bearer | Purchase a flash sale item |

**Purchase:**
```json
POST /api/v1/flash-sale/purchase
Authorization: Bearer <accessToken>
{
  "flashSaleItemId": 1
}
```

---

### Inventory

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| GET | `/api/v1/inventory/{productId}` | Bearer | Get inventory level for a product |

---

## Architecture & Design Decisions

### Concurrency Strategy (Flash Sale)
Stock is managed in **Redis** using an atomic Lua script (`DECRBY` with guard) to prevent overselling across multiple app instances. The DB `sold_quantity` is incremented with a conditional update (`WHERE sold_quantity < quantity`) as a secondary safety guard. This two-layer approach ensures correctness at both the cache and persistence levels.

### Per-user Daily Limit
Enforced via a DB query on `flash_sale_orders` filtered by `user_id` and current day. A Redis key is also set after a successful purchase for fast short-circuit on subsequent requests.

### Inventory Sync (Outbox Pattern)
After a purchase, an `OutboxEvent` record is written transactionally to MySQL. A scheduled processor (every 5 seconds) picks up `PENDING` events and decrements the `inventory` table. Each event has a unique `idempotency_key` to prevent duplicate processing.

### Authentication
- Passwords hashed with BCrypt (cost factor 12)
- Stateless JWT (access token: 15 min, refresh token: 7 days)
- Logout blacklists the token in Redis until expiry
- OTP (6-digit, 5 min TTL) required to verify email/phone before first login

### Multi-instance Safety
- No in-memory state; all shared state is in MySQL or Redis
- Redis Lua scripts are atomic — safe across concurrent instances
- Flyway handles DB migrations idempotently

### Assumptions
- Users start with a balance pre-loaded (no top-up API)
- Each user may purchase at most 1 flash sale item per calendar day (any item, any session)
- Flash sale sessions and products are managed directly in the DB (seed data in `V2__seed_data.sql`)
- OTP delivery is mocked via application logs
