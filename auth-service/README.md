# auth-service

User registration, login, refresh, JWT issuance (port **8081** by default).

## Run

- Requires: PostgreSQL, Kafka (optional for some flows), Config Server (optional), Eureka (optional).
- Local: `./mvnw spring-boot:run` from this module, or run `AuthServiceApplication` with `SPRING_DATASOURCE_*` and `SPRING_KAFKA_BOOTSTRAP_SERVERS` set.

## APIs

- Base path: `/api/v1/auth`
- **OpenAPI**: `http://localhost:8081/swagger-ui.html` (or via gateway `/swagger-ui.html` with aggregated docs).
- Main endpoints: `POST /register`, `POST /login`, `POST /refresh`, `POST /logout`, admin user APIs under `/api/v1/auth/users`.

## Dev seed users (Flyway)

Applied by `V4__seed_initial_data.sql`. **Password is the same for every seed account:** `SmartCourier!Dev2026`.

| Role | Email |
|------|--------|
| ADMIN | `admin@seed.smartcourier.sc` |
| COURIER | `courier1@seed.smartcourier.sc` |
| COURIER | `courier2@seed.smartcourier.sc` |

### Flyway: “Migration checksum mismatch for migration version 4”

By default, **auth-service** runs `flyway.repair()` before `migrate()` on startup (`sc.flyway.repair-before-migrate`, overridable with env **`SC_FLYWAY_REPAIR_BEFORE_MIGRATE`**). That realigns checksums when a script changed after it was applied. Set **`SC_FLYWAY_REPAIR_BEFORE_MIGRATE=false`** if you do not want automatic repair (e.g. strict production policy).

Manual fix without that behavior:

From the **repo root** (Postgres must match `jdbc:postgresql://localhost:5432/auth`, user `smartcourier`, password `smartcourier123`, or override as below):

```bash
./mvnw -pl auth-service flyway:repair
```

Custom JDBC URL / credentials:

```bash
./mvnw -pl auth-service flyway:repair \
  -Dflyway.url=jdbc:postgresql://localhost:5432/auth \
  -Dflyway.user=YOUR_USER \
  -Dflyway.password=YOUR_PASSWORD
```

Then start **auth-service** again. Alternatively, drop and recreate the **`auth`** database (or the Docker volume) for a clean migrate.

## Tests

```bash
../mvnw -pl auth-service test
```

Integration tests use **Testcontainers** (PostgreSQL) and **Embedded Kafka**; Docker must be available or `@Testcontainers(disabledWithoutDocker = true)` skips them.
