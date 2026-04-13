# shipment-service

Shipments, courier assignment, Kafka event consumption (port **8084**).

## Run

- PostgreSQL `shipment`, Kafka, Eureka/Config.
- `./mvnw spring-boot:run`

## APIs

- `/api/v1/shipments/**`, `/api/v1/couriers/**` — see OpenAPI at `/swagger-ui.html`.

## Resilience

- Resilience4j `defaultOutbound` instances in Config Server (`shipment-service.yml`) for timeouts/retries on outbound HTTP when added.

## Tests

```bash
../mvnw -pl shipment-service test
```
