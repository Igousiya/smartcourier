# pricing-service

Tariffs, order pricing, **public** `GET /api/v1/pricing/calculate`, Redis-backed route cache, Kafka consumers (port **8083**).

## Run

- PostgreSQL (`pricing`), **Redis**, Kafka, JWT secret aligned with auth/gateway.
- `./mvnw spring-boot:run`

## APIs

- Public: `GET /api/v1/pricing/calculate` (rate-limited; can disable with `sc.pricing.rate-limit.enabled=false` for tests).
- Protected: tariffs, order pricing — Bearer JWT (see OpenAPI).

## Resilience

- Resilience4j defaults in `pricing-service.yml` (`defaultOutbound`) for future outbound calls.

## Tests

```bash
../mvnw -pl pricing-service test
```

`PricingCalculatePublicIntegrationTest` uses PostgreSQL + Redis Testcontainers + Embedded Kafka when Docker is available.
