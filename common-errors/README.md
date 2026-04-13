# common-errors

Shared library for servlet-based REST services.

## Features

- **ApiSuccessResponse** — standard success envelope (`message`, `status`, `code`, `timestamp`, `data`), applied via `SuccessEnvelopeResponseBodyAdvice` when `sc.api.envelope.enabled=true`.
- **ApiErrorResponse** + **GlobalExceptionHandler** — consistent validation, security, and domain errors.
- **JsonUnauthorizedAuthenticationEntryPoint** / **JsonAccessDeniedHandler** — JSON 401/403 for Spring Security.

## Configuration

```yaml
sc:
  api:
    envelope:
      enabled: true   # set false for tests or legacy clients
      include-message: true   # notification-service sets false (omit outer `message`; use `code` only)
```

## Tests

```bash
../mvnw -pl common-errors test
```
