# Courier Management API

A REST API for a courier business: customers, offices, managers, shipments with **tracking numbers and a validated status lifecycle**, per-shipment delivery history and payments. Built with Spring Boot 3, Spring Data JPA and MySQL, documented with OpenAPI (Swagger UI).

## Run it

Requires Docker.

```bash
cp .env.example .env        # set JWT_SECRET and ADMIN_PASSWORD
docker compose up --build
```

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI document: http://localhost:8080/v3/api-docs

To run the app from source instead, start MySQL (`docker compose up -d db`) and run `./mvnw spring-boot:run` (Java 17).

### Try it

```bash
# 1. a customer
curl -s -X POST localhost:8080/api/customers -H 'Content-Type: application/json' \
  -d '{"name":"Alice","email":"alice@example.com"}'

# 2. a shipment for that customer (the response contains the tracking number)
curl -s -X POST localhost:8080/api/shipments -H 'Content-Type: application/json' \
  -d '{"description":"Books","destination":"Berlin","customerId":1}'

# 3. move it along
curl -s -X PATCH localhost:8080/api/shipments/1/status -H 'Content-Type: application/json' \
  -d '{"status":"IN_TRANSIT","note":"Left Cairo hub"}'

# 4. track it publicly by tracking number
curl -s localhost:8080/api/shipments/track/CMS-XXXXXXXXXX
```

### Carrier webhook

With `CARRIER_WEBHOOK_SECRET` set, a carrier can report status changes with `POST /api/webhooks/carrier`. The body is JSON (`eventId`, `trackingNumber`, `status`, optional `note`) and must be signed: `X-Signature: sha256=<hex HMAC-SHA256 of the raw body>`. Events are idempotent by `eventId`, go through the same lifecycle rules (an illegal transition is `409`) and are written to the delivery history. Without the secret the endpoint answers `503`.

### Authentication

The API uses stateless JWT (HS256). Log in with the admin created from `ADMIN_USERNAME` / `ADMIN_PASSWORD`:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<ADMIN_PASSWORD>"}' | jq -r .accessToken)
curl -s localhost:8080/api/customers -H "Authorization: Bearer $TOKEN"
```

Public: `POST /api/auth/login`, `GET /api/shipments/track/{trackingNumber}`, Swagger UI and the OpenAPI document (use **Authorize** in Swagger UI for the rest). `STAFF` users can read, create and update; only `ADMIN` can delete or manage users (`POST /api/auth/users`). `CUSTOMER` users are linked to one customer and can only call `GET /api/me/shipments`. Changing a password or calling `POST /api/auth/logout` revokes all of that user's earlier tokens. In the examples below, add the `Authorization` header.

## Shipment lifecycle

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> IN_TRANSIT
    CREATED --> CANCELLED
    IN_TRANSIT --> OUT_FOR_DELIVERY
    IN_TRANSIT --> CANCELLED
    OUT_FOR_DELIVERY --> DELIVERED
    OUT_FOR_DELIVERY --> IN_TRANSIT : failed attempt
    DELIVERED --> [*]
    CANCELLED --> [*]
```

Every status change is written to the shipment's delivery history, and any transition outside the diagram is rejected with `409 Conflict`. Payments follow `PENDING -> PAID -> REFUNDED` and carry an ISO 4217 `currency` (default `EUR`).

## API

| Resource | Endpoints |
|---|---|
| Customers | `POST/GET /api/customers`, `GET/PUT/DELETE /api/customers/{id}` |
| Offices | `POST/GET /api/offices`, `GET/PUT/DELETE /api/offices/{id}` |
| Managers (belong to an office) | `POST/GET /api/managers`, `GET/PUT/DELETE /api/managers/{id}` |
| Shipments | `POST /api/shipments`, `GET /api/shipments?status=&page=&size=`, `GET/DELETE /api/shipments/{id}`, `PATCH /api/shipments/{id}/status`, `GET /api/shipments/track/{trackingNumber}` |
| Delivery history | `GET /api/shipments/{id}/deliveries` |
| Auth | `POST /api/auth/login`, `POST /api/auth/password`, `POST /api/auth/logout`, `POST /api/auth/users` and `POST /api/auth/users/{id}/password` (ADMIN) |
| Customer account | `GET /api/me/shipments` (CUSTOMER users only see their own) |
| Carrier webhook | `POST /api/webhooks/carrier` (HMAC-signed, see below) |
| Payments | `POST /api/payments`, `GET /api/payments/{id}`, `GET /api/payments?shipmentId=`, `PATCH /api/payments/{id}/status` |

Lists are paginated (`page`, `size`, max 100). Errors use RFC 7807 problem details: `400` with a per-field `errors` map for validation, `404` for unknown records, `409` for duplicate emails, invalid status transitions and records that are still referenced (for example a customer that has shipments).

## Data model

```mermaid
erDiagram
    CUSTOMER ||--o{ SHIPMENT : sends
    OFFICE ||--o{ SHIPMENT : "origin of"
    OFFICE ||--o{ MANAGER : employs
    SHIPMENT ||--o{ DELIVERY : "history of"
    SHIPMENT ||--o{ PAYMENT : "paid by"
```

Indexes: `tracking_number` (unique), `(status, created_at)` for the filtered and newest-first shipment list, `customer_id`, plus `(shipment_id, occurred_at)` on deliveries and `shipment_id` on payments. List endpoints fetch related customers and offices in the same query instead of one query per row.

## Tests

```bash
./mvnw verify
```

- The status rules, and the whole API through MockMvc on an in-memory H2 database (lifecycle and tracking, validation, 404/409 behaviour, payments and currency, pagination, OpenAPI document), plus authentication tests (401 without a token, wrong credentials, roles).
- The same Flyway migrations run in the tests and Hibernate validates the entities against them.
- CI also builds the Docker image, starts the stack with MySQL, runs `e2e/smoke.sh` against it (including login, 401 and 403 checks), checks that the indexes exist and that a tracked shipment is still there after the app restarts.

## Configuration

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/courier_management?...` |
| `DB_USERNAME` | `courier` |
| `DB_PASSWORD` | `courier` |
| `JWT_SECRET` | required, at least 32 characters |
| `JWT_TTL_MINUTES` | `60` |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | create the first ADMIN at startup if it does not exist |
| `CARRIER_WEBHOOK_SECRET` | optional; enables the carrier webhook |

`docker-compose.yaml` reads these from `.env` (see `.env.example`). The schema is managed by Flyway migrations in `src/main/resources/db/migration`; Hibernate only validates it. A database created by an earlier version is adopted as migration 1.

## Limitations

- A token is checked against the user's current token version on every request (one extra lookup), so passwords changes and logouts take effect immediately; there is no refresh-token flow, tokens simply expire.
- Roles are coarse (ADMIN, STAFF, CUSTOMER). There is no self-registration or email-based password reset; an admin creates users and can reset passwords.
- The carrier webhook trusts one shared secret and only maps carrier statuses onto this API's own lifecycle; it does not receive scan locations or carrier-specific codes.
- Payments record an amount, currency and status only; there is no payment provider.
