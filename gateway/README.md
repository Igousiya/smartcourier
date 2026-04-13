# API Gateway

Spring Cloud Gateway entry point (port **8080**; actuator on **18081**).

## Features

- Eureka discovery locator, CORS, JWT global filter.
- **Retry** on transient downstream failures (default filters).
- **Resilience4j** circuit breaker + time limiter on selected routes (e.g. `orderServiceGateway` for `/api/v1/orders/**`) — see `config-server/src/main/resources/config/api-gateway.yml`.
- HTTP client connect/response timeouts.

## Run

```bash
./mvnw spring-boot:run
```

Requires Eureka (or disable discovery for static URIs), Config Server optional.

## APIs

- Clients call `http://localhost:8080/api/v1/...` — routes proxy to `auth-service`, `order-service`, `shipment-service`, `pricing-service`, `notification-service`.
- Aggregated OpenAPI: `/swagger-ui.html` with per-service docs under `/v3/api-docs/{service}`.

## Tests

```bash
../mvnw -pl gateway test
```
