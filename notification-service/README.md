# notification-service

Email/SMS style notifications driven by Kafka topics (port **8085**).

## Run

- PostgreSQL `notification`, Kafka, Eureka/Config.
- `./mvnw spring-boot:run`

**Shipment → order sync:** this service consumes `shipment.updated` and relays the same JSON to Kafka topic `order.sync.from-shipment` (configurable via `notification.relay.order-shipment-topic`). `order-service` applies shipment-driven status updates from that topic, so **notification-service must be running** for orders to track shipment lifecycle when using the default wiring.

## API envelope

Success responses omit the outer `message` field (`sc.api.envelope.include-message: false`); use `status`, `code`, `timestamp`, and `data` only.

## APIs

- `/api/v1/notifications/**` — secured REST; see Swagger UI.

## Resilience

- Resilience4j `defaultOutbound` in `notification-service.yml` for outbound integrations.

## Tests

```bash
../mvnw -pl notification-service test
```
