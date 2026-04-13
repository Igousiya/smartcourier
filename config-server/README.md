# config-server

Spring Cloud Config — central YAML for all services (port **8888**).

## Run

```bash
./mvnw spring-boot:run
```

## Layout

- `src/main/resources/config/application.yml` — shared defaults (CORS, tracing, **`sc.api.envelope`**).
- `src/main/resources/config/<service-name>.yml` — per-service ports, datasource, Kafka, JWT, **Resilience4j**.

## Clients

Each Boot app uses `spring.config.import=optional:configserver:http://localhost:8888` (see individual service `application.yml`).
