# payment-service

Payment Service for the Java Advanced Internship (JAC-20 ... JAC-28, JAC??).

## Stack

- Java 21, Spring Boot 3.4.1
- MongoDB 7 + Spring Data MongoDB
- Liquibase MongoDB extension (`liquibase-mongodb`)
- Apache Kafka (Spring Kafka)
- Spring Security OAuth2 Resource Server (JWT)
- MapStruct, Jakarta Validation, Actuator
- Testcontainers (MongoDB, Kafka) + WireMock + Awaitility

## API

Base path: `/api/payments` (exposed through API Gateway at `/api/payments/**`).

| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/payments` | USER, ADMIN | Creates a `PENDING` payment for `user_id` from JWT and returns `202 Accepted`. Async processing resolves `SUCCESS` (even random number) or `FAILED` (odd number / external API error). |
| `GET` | `/api/payments/{id}` | owner, ADMIN | Returns a payment document. |
| `GET` | `/api/payments?orderId=&status=&userId=&page=&size=` | USER, ADMIN | Dynamic filter. For USER the `userId` filter is always overridden with the JWT user id. |
| `GET` | `/api/payments/users/{user_id}/summary?from=&to=` | owner, ADMIN | MongoDB aggregation: sum of `SUCCESS` payments for the user in the date range. |
| `GET` | `/api/payments/summary?from=&to=` | ADMIN | MongoDB aggregation: sum of `SUCCESS` payments across all users. |

`from` / `to` are optional ISO-8601 instants, e.g. `2026-01-01T00:00:00Z`.

### Request / response contract

`POST /api/payments` request:

```json
{
  "order_id": 105,
  "payment_amount": 150.50
}
```

Payment response:

```json
{
  "id": "65a1f0c2e4b0a1b2c3d4e5f6",
  "order_id": 105,
  "user_id": 7,
  "status": "PENDING",
  "timestamp": "2026-01-15T10:00:00Z",
  "payment_amount": 150.50
}
```

## Payment processing

1. `POST /api/payments` saves the document with `status = PENDING` and returns `202 Accepted` immediately.
2. `PaymentProcessingService` runs asynchronously (`paymentTaskExecutor`), calls the external random number API and sets `SUCCESS` for an even number, otherwise `FAILED`.
3. A `CREATE_PAYMENT` event is published to Kafka topic `payment-events` with the final status:

```json
{
  "eventType": "CREATE_PAYMENT",
  "paymentId": "65a1f0c2e4b0a1b2c3d4e5f6",
  "orderId": 105,
  "userId": 7,
  "status": "SUCCESS",
  "paymentAmount": 150.50,
  "timestamp": "2026-01-15T10:00:00Z"
}
```

Order Service consumes the event (`PaymentEventConsumer`): `SUCCESS -> OrderStatus.PAID`, `FAILED -> OrderStatus.FAILED`.

## Security

`payment-service` is configured as an OAuth2 Resource Server with stateless JWT authentication.

- `security.jwt.jwk-set-uri` (`JWK_SET_URI`) — JWKS endpoint of Auth Service (`/.well-known/jwks.json`), default `http://localhost:8082/.well-known/jwks.json`. JWT signatures are validated locally with `NimbusJwtDecoder.withJwkSetUri(...)`.
- `security.jwt.secret` (`JWT_SECRET`) — legacy fallback for Base64 HMAC secret (at least 32 bytes), used only when `JWK_SET_URI` is empty.
- Only tokens with `type = ACCESS` are accepted; refresh tokens are rejected.
- `role` claim is mapped to `ROLE_<role>`.
- `sub` claim is used as `user_id`.

Auth Service signs tokens with RS256 and publishes its public key at `GET /.well-known/jwks.json`. In the full platform Docker Compose `JWK_SET_URI` is set to `http://auth-service:8082/.well-known/jwks.json`; in the standalone `payment-service/docker-compose.yml` it is `http://host.docker.internal:8082/.well-known/jwks.json` (Auth Service running on the host, e.g. via its own compose file).

## MongoDB schema (Liquibase)

Changelog: `src/main/resources/db/changelog/db.changelog-master.yaml`.

- Collection `payments`: `_id`, `order_id`, `user_id`, `status`, `timestamp`, `payment_amount`.
- Indexes: `order_id`, `user_id`, `status`, `timestamp`, `(user_id, status, timestamp)`, `(status, timestamp)`.

Migrations run on startup via `MongoLiquibaseConfig` (Spring Boot JDBC Liquibase auto-configuration is excluded). Disable with `LIQUIBASE_ENABLED=false` if needed.

## Environment variables

See `.env.example`.

| Variable | Default | Description |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017/payment_db` | MongoDB connection URI |
| `MONGODB_DATABASE` | `payment_db` | MongoDB database |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka bootstrap servers |
| `KAFKA_PAYMENT_TOPIC` | `payment-events` | Kafka topic for payment events |
| `JWK_SET_URI` | `http://localhost:8082/.well-known/jwks.json` | Auth Service JWKS endpoint |
| `JWT_ISSUER` | empty | Optional expected `iss` claim |
| `JWT_SECRET` | empty | Legacy HMAC fallback when `JWK_SET_URI` is empty |
| `RANDOM_API_URL` | `https://www.randomnumberapi.com/api/v1.0/random` | External random number API |

## Run

### Local

```bash
docker compose up -d payment-mongo kafka
./mvnw spring-boot:run
```

### Docker Compose (service + MongoDB + Kafka)

```bash
docker compose up --build
```

Requires Auth Service to be reachable on host port 8082 (for example
`docker compose up -d` in `../auth-service`), because this compose file
validates RS256 tokens via `http://host.docker.internal:8082/.well-known/jwks.json`.

The full platform composition (all services, PostgreSQL, Redis, MongoDB, Kafka) is in `../api-gateway/docker-compose.yml`.

## Tests

```bash
./mvnw test
```

- Unit tests: `PaymentServiceTest`, `PaymentProcessingServiceTest`, `RandomNumberClientTest`, `PaymentMapperTest`, `MongoChangelogTest`.
- Integration test: `PaymentIntegrationTest` (Testcontainers MongoDB + Kafka + WireMock, full `POST -> 202 PENDING -> SUCCESS/FAILED -> Kafka CREATE_PAYMENT` flow, ownership, filters, aggregations, security). It is skipped automatically when Docker is unavailable (`@Testcontainers(disabledWithoutDocker = true)`).

## CI

`.github/workflows/ci.yml`: build, test, JaCoCo report, optional SonarQube analysis, Docker image build and artifact.
