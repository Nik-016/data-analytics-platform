# Architecture — Data Automation and Integrated Analytics Platform

This document describes the current implementation of the platform, including its React frontend, Spring Boot microservices, PostgreSQL persistence, JWT security, dataset processing, analytics orchestration, and downloadable outputs.

## 1. Technology Overview

| Layer | Technology |
|---|---|
| Frontend | React 18, Vite 5, React Router, Axios, Recharts |
| Backend | Java 17 source target, Spring Boot 3, Spring Cloud |
| Database | PostgreSQL, with logical databases per service |
| Authentication | JWT using RS256 |
| Service discovery | Eureka |
| API Gateway | Spring Cloud Gateway (WebFlux) |
| File processing | Apache Commons CSV, Apache POI |
| File transfer | SFTP with local fallback |
| Build | Maven multi-module project, npm/Vite frontend |

## 2. Microservice Responsibilities

| Module | Responsibility |
|---|---|
| `shared-library` | Shared DTOs, enums, JWT verification, key loading, exception handling, and mock analytics output generation |
| `eureka-server` | Service registration and discovery |
| `api-gateway` | Single API entry point, routing, JWT filtering, and CORS |
| `auth-service` | Registration, login, JWT signing, and authentication |
| `data-service` | CSV/Excel upload, validation, PostgreSQL storage, Excel reports, and dataset export |
| `analytics-consumer` | Analytics job creation, asynchronous orchestration, adapter dispatch, output storage, and downloads |
| `knime-service` | KNIME adapter endpoint |
| `powerbi-service` | Power BI adapter endpoint |
| `tableau-service` | Tableau adapter endpoint |
| `ace-service` | ACE adapter endpoint |
| `frontend` | Dashboard, upload, datasets, analytics, results, reports, and administration UI |

## 3. High-Level Architecture

```text
                    React / Vite Frontend
                             |
                             v
                        API Gateway
                       JWT + Routing
                             |
                      Eureka Discovery
                             |
          +------------------+------------------+
          |                  |                  |
          v                  v                  v
     Auth Service       Data Service     Analytics Consumer
          |                  |                  |
       auth_db            data_db          analytics_db
                             |
                    CSV / Excel validation
                    PostgreSQL persistence
                    Excel report generation
                             |
                    Generate analytics CSV
                             |
                       SFTP / LOCAL
                             |
                 CSV bytes + metadata over HTTP
                             |
                             v
                    Analytics Consumer
                             |
              +--------------+--------------+
              |              |              |
              v              v              v
         KNIME Adapter  Power BI Adapter  Tableau Adapter
              |
              |              |
              +--------------+--------------------+
                             |
                             v
                        ACE Adapter

                 All four adapters are independent.
                    Mock output by default.
                             |
                    Output storage / download
                             |
                    React Results / Reports
```

The integration services are separate adapter microservices. The Analytics Consumer selects the appropriate adapter based on the requested platform. Their file-based execution endpoints use mock mode by default in this build. Mock execution generates structured summary output and does not contact live external analytics platforms.

## 4. Dataset Processing Flow

1. The user authenticates through the frontend and receives a JWT.
2. The user uploads a CSV or Excel file through the frontend.
3. The API Gateway routes the request to the Data Service.
4. The Data Service parses and validates the uploaded records.
5. Valid and invalid records and job metadata are persisted in PostgreSQL.
6. The user can view dataset information and generate an Excel report.
7. For analytics, the user selects a completed dataset and a target platform.

## 5. Analytics Job Flow

1. The frontend submits an analytics job request to the Analytics Consumer.
2. The consumer creates a job and initially returns `QUEUED`.
3. The asynchronous dispatcher advances the job through its processing states.
4. The consumer requests an export from the Data Service.
5. The Data Service builds a CSV from valid records stored in PostgreSQL.
6. The Data Service uploads the generated CSV through `SftpService`: SFTP when enabled, or local fallback otherwise.
7. The Data Service export endpoint returns the CSV bytes and export metadata to the Analytics Consumer over HTTP.
8. The consumer submits those returned CSV bytes to the selected adapter's `/executions` endpoint as a multipart file.
9. In mock mode, the adapter generates JSON summary information and CSV output.
10. The consumer stores the returned output and updates the job result.
11. The frontend displays the result and provides an owner-scoped download.

Typical job states:

```text
QUEUED
  -> VALIDATING
  -> UPLOADING
  -> SUBMITTED
  -> RUNNING
  -> RETRIEVING_OUTPUT
  -> COMPLETED

Any processing state can transition to FAILED.
```

The `GENERATE_REPORT` workflow uses the Data Service's Excel report generation and download endpoints rather than a platform adapter.

## 6. Mock Mode and External Integrations

The KNIME, Power BI, Tableau, and ACE adapter services default to mock mode.

In this mode:
- The adapter processes the submitted dataset using the shared mock output generator.
- It returns generated summary data and CSV output.
- The result is marked as mock output.
- No live external platform execution takes place.

Live file-based execution and output retrieval are not fully configured in this build. Platform credentials and configuration alone should not be interpreted as proof of a working live integration.

SFTP is also optional. When disabled, the Data Service uses its configured local fallback and reports the export location as `LOCAL`. When enabled, SFTP requires server configuration and host-key verification.

## 7. Security

- Auth Service signs JWTs using its RSA private key.
- The Gateway and backend services verify JWTs using the public key.
- The private signing key must not be committed to Git.
- `.env` contains local credentials and must remain untracked.
- `.env.example` should contain placeholders, not real credentials.
- Data jobs, reports, and analytics outputs use owner-scoped access.
- File uploads use allowed extensions and configured size limits.
- File storage uses safe paths to reduce path traversal risks.

## 8. Local Development

See the root `README.md` for prerequisites, environment configuration, key generation, build commands, Docker instructions, and test commands.

The application can also be run locally without Docker when PostgreSQL and the required services are configured.

## 9. Related Diagrams

- `architecture.mmd` — service and component relationships.
- `data-flow.mmd` — dataset processing and analytics data flow.
- `analytics-sequence.mmd` — analytics job request sequence.