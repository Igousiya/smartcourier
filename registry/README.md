# registry

Netflix Eureka service registry (default port **8761**).

## Run

```bash
./mvnw spring-boot:run
```

Business services register with `eureka.client.service-url.defaultZone` (see Config Server `application.yml`).

## Tests

```bash
../mvnw -pl registry test
```
