# Architecture — Data Automation and Integrated Analytics Tool

This document is the canonical architecture reference. It is expanded in each
phase as new services/capabilities are added. The same diagram (ASCII + Mermaid)
also appears in the top-level `README.md`.

## Diagram

```text
                         REACT FRONTEND  (Phase 5 — not yet built)
                               |
                         API GATEWAY  (WebFlux; validates JWT; routes via Eureka)
                               |
          +--------------------+------------------------+
          |                    |                        |
      AUTH SERVICE        DATA SERVICE            ANALYTICS CONSUMER
      (PostgreSQL)        (PostgreSQL)            (PostgreSQL)
          |                    |                        |
          +---- shared-library (JWT verify, DTOs, exceptions) ----+
                               |
                         EUREKA SERVER  (service registry / discovery)

   KNIME SERVICE   POWER BI SERVICE   TABLEAU SERVICE   ACE SERVICE
   (Phase 4 skeletons: build, register with Eureka, enforce JWT)
```

```mermaid
flowchart TD
    FE[React Frontend<br/>Phase 5] --> GW
    GW[API Gateway<br/>WebFlux + JWT filter] -->|lb://| EUR[(Eureka Server)]
    GW --> AUTH[Auth Service<br/>PostgreSQL auth_db]
    GW --> DATA[Data Service<br/>PostgreSQL data_db]
    GW --> AC[Analytics Consumer<br/>PostgreSQL analytics_db]
    GW --> KNIME[KNIME Service]
    GW --> PBI[Power BI Service]
    GW --> TAB[Tableau Service]
    GW --> ACE[ACE Service]
    AUTH -. signs .- PRIV[(RSA private key)]
    AUTH & DATA & AC & KNIME & PBI & TAB & ACE -. verify .- PUB[(RSA public key<br/>in shared-library)]
    AUTH & DATA & AC --> PG[(PostgreSQL<br/>auth_db / data_db / analytics_db)]
    AUTH & DATA & AC & KNIME & PBI & TAB & ACE --> EUR
```

## Service responsibilities (Phase 1 state)

| Service | Role | Phase 1 capability |
|---------|------|--------------------|
| **React Frontend** | UI | Not built (Phase 5) |
| **API Gateway** | Single entry point | JWT validation + routing to every service via Eureka |
| **Auth Service** | Authentication | Users, BCrypt, RSA-signed JWT, login/register/me/validate, RBAC, bootstrap admin |
| **Eureka Server** | Registry | Service registration + discovery |
| **Data Service** | Data automation | Skeleton + PostgreSQL/Flyway connectivity (Phase 2 adds CSV processing) |
| **Analytics Consumer** | Orchestration | Skeleton + PostgreSQL/Flyway connectivity (Phase 3 adds job dispatch) |
| **KNIME / Power BI / Tableau / ACE Services** | Integration | Skeletons that build, register and enforce JWT (Phase 4 adds platform adapters) |
| **Shared Library** | Reusable code (JAR, not a service) | JWT verifier, servlet JWT filter, JSON error handlers, global exception handler, DTOs, enums |
| **PostgreSQL** | Persistence | One instance, three logical databases (auth_db, data_db, analytics_db) |

## Request flow (Phase 1)

1. Client calls `POST /api/auth/login` on the Gateway (public route).
2. Gateway forwards to `auth-service`; credentials validated; JWT signed.
3. Client calls a protected route with `Authorization: Bearer <jwt>`.
4. Gateway `GlobalFilter` verifies the JWT (public key); on success forwards via
   `lb://` to the target service.
5. The target service’s `JwtAuthFilter` verifies the JWT **again**, sets the
   security context, and serves the request.

## Security boundaries

- The private signing key never leaves the Auth Service.
- The public key is bundled in the shared library; every service verifies
  independently — the Gateway rejecting a token is an optimization, not the
  only check.
- Services do not trust the `X-User-Name` header the Gateway adds.
- External analytics platforms (KNIME/Power BI/Tableau/ACE) are never contacted
  by the frontend; they will only be reached by their dedicated integration
  services in Phase 4.
