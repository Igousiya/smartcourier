# SmartCourier Pro

SmartCourier Pro is a scalable, event-driven microservices platform designed to handle end-to-end logistics workflows, including authentication, order management, dynamic pricing, shipment lifecycle tracking, courier operations, and notifications.

The system is built using Spring Boot and Spring Cloud, following modern cloud-native architecture principles. Each service is independently deployable, loosely coupled, and communicates asynchronously using Apache Kafka, enabling high throughput and resilience under heavy load.
## Quick start

### Infrastructure (Docker)

From the repo root:

```bash
docker compose -f deployment/docker-compose.yml up -d
```

This brings up PostgreSQL, Kafka (+ Zookeeper), Redis, Zipkin, Prometheus, Eureka, Config Server, the gateway, and all business services (see `deployment/docker-compose.yml` for exact images and ports).

| Component | URL / port (host) | Notes |
|-----------|-------------------|--------|
| **API Gateway** | http://localhost:8080 | Main HTTP entry; Swagger UI aggregated here |
| **Gateway actuator** | http://localhost:18081/actuator | Management port (separate from 8080) |
| **Eureka** | http://localhost:8761 | Service registry dashboard |
| **Config Server** | http://localhost:8888 | Central config (`config-server/src/main/resources/config/`) |
| **Kafka (client)** | `localhost:29092` | Use from host apps; containers use `kafka:9092` |
| **Kafka UI** | http://localhost:8090 | Topic inspection (Provectus kafka-ui) |
| **Zipkin** | http://localhost:9411 | Distributed traces |
| **Prometheus** | http://localhost:9095 | UI (mapped from container 9090; see compose file) |
| **pgAdmin** | http://localhost:5050 | `admin@smartcourier.com` / `admin` (from compose) |
| **Redis** | localhost:6379 | Pricing cache |
| **Redis Insight** | http://localhost:5540 | Optional Redis UI |

### Optional: React API tester UI

The companion app **`smartcourier-ui`** (sibling folder next to this repo) calls this gateway. With Docker up, from `smartcourier-ui` run `npm install` and `npm run dev`, then open **http://localhost:5173** (Vite proxies `/api` to **http://localhost:8080** by default).

### Build and tests (local Maven)

```bash
./mvnw clean install
```

Integration tests that use **Testcontainers** need Docker; without Docker those tests may be skipped per module.

### Run order (typical)

1. Infrastructure: PostgreSQL, Kafka, Redis (if using pricing cache), Zipkin (optional tracing).  
2. **registry** (Eureka) → **config-server** → **gateway** + business services (`auth-service`, `order-service`, `pricing-service`, `shipment-service`, `notification-service`), or start from your IDE with the same dependency order.

Databases `auth`, `orders`, `pricing`, `shipment`, `notification` are created by `deployment/init-db.sql` when Postgres starts with that mount.

### Dev seed users (API login)

After Flyway runs on the **`auth`** database, these accounts exist for local/demo use (**same password for all**). Use `POST /api/v1/auth/login` on the gateway (`http://localhost:8080`) or auth-service directly.

| Role | Email | Password |
|------|-------|----------|
| **ADMIN** | `admin@seed.smartcourier.sc` | `SmartCourier!Dev2026` |
| **COURIER** | `courier1@seed.smartcourier.sc` | `SmartCourier!Dev2026` |
| **COURIER** | `courier2@seed.smartcourier.sc` | `SmartCourier!Dev2026` |

Seed SQL: `auth-service/src/main/resources/db/migration/V4__seed_initial_data.sql`.

If **Flyway reports a checksum or missing-migration error**, run **`./mvnw -pl auth-service flyway:repair`** or recreate the **`auth`** database (e.g. new Docker volume). If `flyway_schema_history` still lists a removed `V5__dev_seed_users` row, delete that row or wipe the DB before migrating again.

## High-level architecture

| Layer | Module | Role |
|-------|--------|------|
| Config | [config-server](config-server/README.md) | Central YAML/properties per application |
| Discovery | [registry](registry/README.md) | Eureka server |
| Edge | [gateway](gateway/README.md) | Spring Cloud Gateway: JWT filter, CORS, retry, circuit breaker on selected routes |
| Shared | [common-errors](common-errors/README.md) | API success envelope, `ServiceException`, global error JSON |
| Core | [auth-service](auth-service/README.md) | Users, JWT, `user.created` via outbox |
| Core | [order-service](order-service/README.md) | Orders, outbox (`order.created`, `order.confirmed`), pricing wait, shipment sync |
| Core | [pricing-service](pricing-service/README.md) | Tariffs, quote API, consumes `order.created`, publishes `pricing.calculated` |
| Core | [shipment-service](shipment-service/README.md) | Shipments, couriers, consumes `order.confirmed` / `user.created`, publishes `shipment.updated` |
| Core | [notification-service](notification-service/README.md) | REST notifications + Kafka consumers; relays shipment payload to `order.sync.from-shipment` |

## System overview (diagram)

```mermaid
flowchart LR
  %% External
  Client[Client / Frontend]
  %% Edge + Infra
  GW[API Gateway<br/>Spring Cloud Gateway<br/>:8080]
  Eureka[Eureka Service Registry<br/>registry :8761]
  Config[Spring Cloud Config Server<br/>classpath config/*.yml<br/>:8888]
  %% Core services
  Auth[auth-service<br/>:8081]
  Order[order-service<br/>:8082]
  Pricing[pricing-service<br/>:8083]
  Ship[shipment-service<br/>:8084]
  Notif[notification-service<br/>:8085]
  %% Data + messaging
  Kafka[(Kafka<br/>host :29092)]
  Redis[(Redis<br/>pricing cache<br/>:6379)]
  PGAuth[(Postgres<br/>auth)]
  PGOrder[(Postgres<br/>orders)]
  PGPricing[(Postgres<br/>pricing)]
  PGShip[(Postgres<br/>shipment)]
  PGNotif[(Postgres<br/>notification)]
  Zipkin[Zipkin<br/>:9411]
  Prom[Prometheus<br/>:9095]
  %% Client ingress
  Client -->|HTTP| GW
  %% Gateway routing (main paths)
  GW -->|/api/v1/auth/**| Auth
  GW -->|/api/v1/orders/**| Order
  GW -->|/api/v1/pricing/**| Pricing
  GW -->|/api/v1/shipments<br/>/api/v1/couriers| Ship
  GW -->|/api/v1/notifications/**| Notif
  %% Discovery + config
  GW -.->|register / lookup| Eureka
  Auth -.->|register / lookup| Eureka
  Order -.->|register / lookup| Eureka
  Pricing -.->|register / lookup| Eureka
  Ship -.->|register / lookup| Eureka
  Notif -.->|register / lookup| Eureka
  GW -.->|spring.config.import| Config
  Auth -.-> Config
  Order -.-> Config
  Pricing -.-> Config
  Ship -.-> Config
  Notif -.-> Config
  %% Databases + cache
  Auth --> PGAuth
  Order --> PGOrder
  Pricing --> PGPricing
  Ship --> PGShip
  Notif --> PGNotif
  Pricing --> Redis
  %% Kafka — outbox / consumers (representative group ids in labels)
  Auth -->|outbox publish<br/>user.created| Kafka
  Kafka -->|consume<br/>order-service-group| Order
  Kafka -->|consume<br/>shipment-service-group| Ship
  Order -->|outbox publish<br/>order.created| Kafka
  Kafka -->|consume<br/>pricing-service-group| Pricing
  Pricing -->|outbox publish<br/>pricing.calculated| Kafka
  Kafka -->|consume| Order
  Kafka -->|consume<br/>notification-service-group| Notif
  Order -->|outbox publish<br/>order.confirmed| Kafka
  Kafka -->|consume| Ship
  Kafka -->|consume| Notif
  Ship -->|outbox publish<br/>shipment.updated| Kafka
  Kafka -->|consume| Notif
  Notif -->|relay produce<br/>order.sync.from-shipment| Kafka
  Kafka -->|consume<br/>order-service-group| Order
  %% Observability
  Auth -.->|Micrometer traces| Zipkin
  Order -.->|Micrometer traces| Zipkin
  Pricing -.->|Micrometer traces| Zipkin
  Ship -.->|Micrometer traces| Zipkin
  Notif -.->|Micrometer traces| Zipkin
  GW -.->|Micrometer traces| Zipkin
  Prom -.->|scrape /actuator/prometheus| Auth
  Prom -.->|scrape /actuator/prometheus| Order
  Prom -.->|scrape /actuator/prometheus| Pricing
  Prom -.->|scrape /actuator/prometheus| Ship
  Prom -.->|scrape /actuator/prometheus| Notif
  Prom -.->|scrape /actuator/prometheus| GW
```


## Tech stack 

| Area | Choice |
|------|--------|
| **Java** | 17 |
| **Spring Boot** | 3.3.4 |
| **Spring Cloud** | 2023.0.3 |
| **Discovery** | Netflix Eureka |
| **Gateway** | Spring Cloud Gateway (WebFlux) |
| **Messaging** | Apache Kafka (Spring Kafka); transactional outbox publishers in several services |
| **Persistence** | PostgreSQL + **jOOQ** (services) + **Flyway** migrations |
| **Cache** | Redis (pricing-service) |
| **Security** | JWT (jjwt in some services; gateway validates JWT for protected routes) |
| **API docs** | Springdoc OpenAPI; gateway aggregates `/v3/api-docs/{service}` |
| **Resilience** | Resilience4j (gateway + service defaults) |
| **Observability** | Micrometer tracing → Zipkin; Prometheus scrape endpoints (`/actuator/prometheus`) |

## Repository layout

```
smartcourier-pro/
├── config-server/          # Config Server (:8888)
├── registry/               # Eureka (:8761)
├── gateway/                # API Gateway (:8080, actuator :18081)
├── common-errors/          # Shared library (envelope, errors)
├── auth-service/           # :8081 (direct; via gateway /api/v1/auth/**)
├── order-service/          # :8082
├── pricing-service/        # :8083
├── shipment-service/       # :8084 (orders + couriers REST)
├── notification-service/   # :8085
├── deployment/
│   ├── docker-compose.yml  # Full stack
│   ├── init-db.sql         # Postgres databases
│   └── prometheus.yml      # Scrape config when using compose Prometheus
└── pom.xml                 # Parent POM (multi-module)
```

## Configuration and runtime

### Config Server

- Search locations: `config-server/src/main/resources/config/` (native / classpath in this repo).
- Services import config with `spring.config.import=configserver:http://localhost:8888` (or `config-server:8888` in Docker).

### Eureka

- Default client zone: `http://localhost:8761/eureka/` (override with `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE`).

### Gateway routing (summary)

Defined in `config-server/src/main/resources/config/api-gateway.yml` (discovery locator also enabled):

| Path pattern | Target |
|--------------|--------|
| `/api/v1/auth/login`, `register`, `refresh`, `logout` | `auth-service` (public) |
| `/api/v1/auth/**` (other) | `auth-service` (JWT) |
| `/api/v1/orders/**` | `order-service` (circuit breaker) |
| `/api/v1/shipments/**`, `/api/v1/couriers/**` | `shipment-service` |
| `/api/v1/pricing/calculate` | `pricing-service` (public quote) |
| `/api/v1/pricing/**` | `pricing-service` (JWT) |
| `/api/v1/notifications/**` | `notification-service` |
| `/v3/api-docs/{auth,order,shipment,pricing,notification}` | Per-service OpenAPI through gateway |

Swagger UI on the gateway: **http://localhost:8080/swagger-ui.html** (aggregated service URLs).

### JWT model

- **Issuer / validation**: shared secret (`jwt.secret`), aligned across gateway and services that validate the same token format.
- **Subject**: typically the authenticated user’s **UUID** (string).
- **Authorities**: role names (e.g. `ADMIN`, `COURIER`, `CUSTOMER`) as granted authorities for `@PreAuthorize` where used.

## Implementation notes (current repo snapshot)

- **Gateway JWT (`GatewayJwtAuthenticationGlobalFilter`)**  
  Validates signature and expiry for non-public routes, then forwards a normalized **`Authorization: Bearer …`** and a raw **`X-Access-Token`** copy. It also adds convenience headers **`X-User-Id`** (JWT `sub`) and **`X-User-Roles`** (comma-separated roles from `roles` / `authorities` claims).  
  **Downstream services do not rely on the gateway for authorization:** each servlet service parses the JWT from **`Authorization`** again (e.g. `JwtAuthenticationFilter`) and builds its own Spring Security context for **`@PreAuthorize`**. Treat `X-*` headers as hints only, not a substitute for service-side checks.

- **Customer visibility for orders**  
**order-service** decides whether a customer “exists” for ordering using its own **`customers`** table, populated from the **`user.created`** Kafka event (`CustomerService` / inbox processor). Callers still use a normal JWT to act as that user when creating orders.

- **Notification “delivery”**  
 `NotificationService.dispatchStub` marks rows **`SENT`** in PostgreSQL after enqueue; **no real email is sent** and there is no hard-coded recipient inbox—templates store `EMAIL` / `IN_APP` channel metadata for future or external dispatch.

- **Logging**  
  Services use **SLF4J** (`@Slf4j` / `LoggerFactory`) for HTTP boundaries, Kafka consumers/outbox publishers, security helpers, and domain operations (e.g. **order-service**, **shipment-service**, **notification-service**, **pricing-service**, **auth-service**, **gateway**).

## Kafka topics (domain overview)

| Topic | Produced by | Consumed by (examples) |
|-------|-------------|-------------------------|
| `user.created` | auth-service (outbox) | order-service, shipment-service |
| `order.created` | order-service (outbox) | pricing-service |
| `order.confirmed` | order-service (outbox) | shipment-service, notification-service |
| `pricing.calculated` | pricing-service (outbox) | order-service, notification-service |
| `shipment.updated` | shipment-service (outbox) | notification-service |
| `order.sync.from-shipment` | **notification-service** (relay of `shipment.updated` payload) | order-service |


## Services (responsibilities and ports)

Ports below match **Docker Compose** service mappings; local IDE defaults are aligned in each module’s config.

### auth-service — **8081**

- Register/login/refresh/logout; JWT issuance.
- Publishes **`user.created`** (outbox pattern) for downstream sync.

### order-service — **8082**

- Customer orders; coordinates **pricing** (waits for `pricing.calculated` on create).
- Outbox: **`order.created`**, **`order.confirmed`**.
- Consumes **`user.created`**, **`pricing.calculated`**, **`order.sync.from-shipment`** (shipment-driven order status).

### pricing-service — **8083**

- Tariffs and **public** quote endpoint `POST /api/v1/pricing/calculate` (gateway: no JWT).
- Consumes **`order.created`**; publishes **`pricing.calculated`**.
- Uses **Redis** for caching where configured.

### shipment-service — **8084**

- Shipments lifecycle; courier profile/assignment REST under `/api/v1/shipments/**`, `/api/v1/couriers/**`.
- Consumes **`order.confirmed`** (create shipment + `customer_id` when present), **`user.created`** (courier rows).
- Publishes **`shipment.updated`** via outbox.

### notification-service — **8085**

- **REST**: list notifications, list by order (`GET /api/v1/notifications/for-order/{orderId}`), mark read, admin send, templates (see module README / OpenAPI).
- **Kafka**: `order.confirmed`, `pricing.calculated`, `shipment.updated` → persists notifications from templates; **relays** shipment payloads to **`order.sync.from-shipment`** for order-service.
- Notification dispatch in dev is effectively a **stub** (status updated in DB); templates define channel/subject/body.

## API contract (success and errors)

- **Success envelope** (servlet services): when `sc.api.envelope.enabled=true`, responses include `status`, `code`, `timestamp`, `data`, and optionally `message` (`sc.api.envelope.include-message` can be set per app, e.g. false on notification-service).
- **Errors**: structured JSON via **common-errors** (`code`, `message`, `traceId`, `details`, HTTP status).

## Resilience

- **Gateway**: Spring Cloud Gateway **Retry** + Resilience4j **CircuitBreaker** / **TimeLimiter** on selected routes (e.g. orders). See `config-server/.../api-gateway.yml`.
- **Services**: Resilience4j defaults in service YAML for outbound HTTP (`@CircuitBreaker` / `@Retry` / `@TimeLimiter` where applied).

## Observability

- **Micrometer**: metrics; **Prometheus** scrape via `/actuator/prometheus` on each app (see `management.endpoints.web.exposure.include` in shared config).
- **Tracing**: Brave/Micrometer → **Zipkin** (`management.zipkin.tracing.endpoint`).
- Generate traces by calling APIs **through the gateway** (8080), then inspect http://localhost:9411.

## Testing

Per module (from repo root):

```bash
./mvnw -pl auth-service test
./mvnw -pl order-service test
./mvnw -pl pricing-service test
./mvnw -pl shipment-service test
./mvnw -pl notification-service test
./mvnw -pl gateway test
./mvnw -pl common-errors test
```

Full reactor:

```bash
./mvnw clean install
```

Use **JUnit 5**, **Mockito**, and **Spring Boot Test** / **Testcontainers** / **Embedded Kafka** where modules define integration tests.

## Happy path sequences (API-level)

Below, **`http://localhost:8080`** is the **gateway** base URL (adjust host/scheme for your environment). Unless noted, endpoints require **`Authorization: Bearer <JWT>`** after login. **Kafka** steps happen **asynchronously** after the HTTP response may already have returned.

### A — Register a user (customer or courier)

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| A1 | `POST /api/v1/auth/register` | auth-service | Validates input, persists **users** row, queues **`user.created`** via outbox. |
| A2 | *(no extra HTTP)* | order-service / shipment-service | Consumers process **`user.created`**: **order-service** upserts **`customers`**; **shipment-service** creates **courier** row when role is courier. |

### B — Login (get JWT)

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| B1 | `POST /api/v1/auth/login` | auth-service | Returns **JWT** (plain string body in this API); use it on subsequent calls. |

### C — Public price quote (optional, no JWT)

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| C1 | `GET /api/v1/pricing/calculate?…` | pricing-service | Gateway route is **public** (no bearer). Computes a quote from query parameters per OpenAPI. |

### D — Create order (customer)

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| D1 | `POST /api/v1/orders` + body | order-service | Persists order; outbox emits **`order.created`**. Handler may **wait up to ~15s** for **`pricing.calculated`** before responding. |
| D2 | *(Kafka)* | pricing-service → Kafka → order-service | **`order.created`** consumed → price computed → **`pricing.calculated`** published. |
| D3 | *(Kafka)* | notification-service | May insert **pricing** notification if **`customerId`** is on the event. |
| D4 | *(optional poll)* | `GET /api/v1/orders/{id}` or `GET /api/v1/orders/{id}/status` | Customer verifies **PRICED** (or current) state if the create response returned before pricing finished. |

### E — Confirm order (customer) → shipment + notifications

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| E1 | `PATCH /api/v1/orders/{orderId}/confirm` | order-service | Business rules must allow confirm (typically **PRICED**). Writes **`order.confirmed`** to outbox. |
| E2 | *(Kafka)* | shipment-service | Consumes **`order.confirmed`**, **creates shipment** (stores **`customer_id`** when payload includes **`customerId`**), starts assignment / state machine. |
| E3 | *(Kafka)* | notification-service | Consumes **`order.confirmed`**, may insert **order confirmed** notification linked to **`orderId`**. |

### F — Courier advances shipment (each call → one `shipment.updated`)

All use **courier JWT** and paths under **`/api/v1/shipments`** (via gateway). **Valid transitions** are enforced in **shipment-service** (e.g. cannot skip **IN_TRANSIT** to **DELIVERED**).

| Step | HTTP | Typical next shipment status | Kafka |
|------|------|------------------------------|--------|
| F1 | `GET /api/v1/shipments/assigned` | *(read)* | — |
| F2 | `POST /api/v1/shipments/{id}/accept` | ACCEPTED | **`shipment.updated`** |
| F3 | `POST /api/v1/shipments/{id}/pickup` | PICKED_UP | **`shipment.updated`** |
| F4 | `POST /api/v1/shipments/{id}/transit` | IN_TRANSIT | **`shipment.updated`** |
| F5 | `POST /api/v1/shipments/{id}/deliver` | DELIVERED | **`shipment.updated`** |

After **each** `shipment.updated`, **notification-service** may write **notifications** and **relays** to **`order.sync.from-shipment`**; **order-service** then maps e.g. **DELIVERED** → order **DELIVERED** (see [Kafka topics](#kafka-topics-domain-overview)).

### G — Read notifications for one order (customer)

| Step | HTTP | Service | What happens |
|------|------|---------|----------------|
| G1 | `GET /api/v1/notifications/for-order/{orderId}?page=0&size=20` | notification-service | Returns **your** notifications for that **orderId**, **newest first** (`created_at` desc). **ADMIN** sees all recipients for that order. |

For **admin** order lists, **`GET /api/v1/orders`** (JWT with **ADMIN**) supports filters described in OpenAPI. For **cancel** flows, use **`POST /api/v1/orders/{id}/cancel`** (customer) or shipment/courier cancel endpoints per Swagger.

## Further reading

- Per-module details: each directory’s **README.md** (linked in the architecture table above).
- Flyway: `src/main/resources/db/migration/` inside each service module.
