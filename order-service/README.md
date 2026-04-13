# order-service

Order lifecycle, Kafka integration with pricing, admin/customer APIs (port **8082**).

## Run

- PostgreSQL database `orders`, Kafka, Eureka/Config as per environment.
- `./mvnw spring-boot:run` from this module.

**Shipment status on orders:** by default, `order-service` listens on `orders.shipment-sync-topic` (`order.sync.from-shipment`). `notification-service` forwards `shipment.updated` there; the legacy direct `shipment.updated` consumer on `order-service` is not used.

## APIs

- `/api/v1/orders` — create, list (customer/admin), status, confirm, cancel.
- Swagger: `http://localhost:8082/swagger-ui.html` or through the gateway.

## Resilience

- Resilience4j **circuit breaker**, **retry**, **time limiter** for `pricingService` (see Config Server `order-service.yml`). Annotate Feign or HTTP clients when introduced.

## Tests

```bash
../mvnw -pl order-service test
```

`OrderControllerAdminListIntegrationTest` uses Testcontainers PostgreSQL + Embedded Kafka (Docker required).
