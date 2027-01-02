<div align="center">

# SkyLine — Flight Booking System

**A full-stack multi-airline online travel agency (OTA) built with Spring Boot Modular Monolith, Next.js, PostgreSQL, and an AI Booking Assistant.**

[![CI](https://github.com/NguyenHungCuongg/flight-booking-system/actions/workflows/ci.yml/badge.svg)](https://github.com/NguyenHungCuongg/flight-booking-system/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Modulith](https://img.shields.io/badge/Spring%20Modulith-2.1-6DB33F?style=flat-square&logo=spring&logoColor=white)](https://spring.io/projects/spring-modulith)
[![Next.js](https://img.shields.io/badge/Next.js-16-000000?style=flat-square&logo=nextdotjs&logoColor=white)](https://nextjs.org/)
[![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5-3178C6?style=flat-square&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-4-06B6D4?style=flat-square&logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Python](https://img.shields.io/badge/Python-3.12%2B-3776AB?style=flat-square&logo=python&logoColor=white)](https://www.python.org/)
[![Playwright](https://img.shields.io/badge/Playwright-E2E-2EAD33?style=flat-square&logo=playwright&logoColor=white)](https://playwright.dev/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](https://www.docker.com/)

[Overview](#overview) · [Features](#key-features) · [Architecture](#architecture) · [Tech Stack](#tech-stack) · [Getting Started](#getting-started) · [Testing & CI](#testing-performance--ci)

</div>

---

## Overview

**SkyLine** is an end-to-end online flight booking platform developed as a software engineering course project at the **University of Information Technology (UIT — VNU-HCM)**. It simulates a complete multi-airline ticket agency covering flight discovery, seat holds, VNPay payment and e-ticket issuance, post-booking refunds and rescheduling, flight disruption handling, dynamic RBAC, 3-layer OTA financial reconciliation, and a conversational AI booking assistant.

> **Disclaimer:** SkyLine does not connect to live airline reservation systems (GDS/NDC). Flight inventory, seat allocations, fare families, and prices are simulated and managed by administrators. Airline names in the dev seed are sample data only.

### Highlights

- **Zero overselling & safe concurrency:** Seat holds and releases use atomic SQL `UPDATE` queries (`Q-01`–`Q-03`) with a strict global lock order and advisory locks to prevent deadlocks and overlapping passenger itineraries.
- **Full payment & after-sales lifecycle:** Integrated with **VNPay Sandbox** (HMAC-SHA512 signed payment URL, IPN & Return URL idempotency, Refund API) with automated email notifications via SMTP / Mailpit.
- **Real-world OTA economics:** Immutable `financial_entries` ledger separates agency commission, service fees, agency-funded vs. airline-funded vouchers, and airline payables so every report reconciles to the exact VND.
- **Dynamic RBAC:** Permission-based access control (`@RequirePermission`) evaluated against PostgreSQL on every request—role and permission changes take effect immediately without forcing re-login.
- **Single-source-of-truth policies:** Customer policy pages (`/chinh-sach/*`) and the AI assistant read the same Markdown files (`frontend/content/chinh-sach/`), dynamically interpolating live system settings from `GET /api/settings/public`.
- **Hardened AI Booking Assistant:** FastAPI + LangChain service with SSE streaming, grounded policy lookup, booking inspection, approval cards for state-changing actions, SQLite persistence with TTL, loop caps, and atomic proposal claiming for multi-worker safety.

> All 21 plans of the core [roadmap](docs/superpowers/plans/2026-10-09-00-roadmap.md), the OTA & dynamic RBAC upgrade (`V2`–`V5`), and the AI booking assistant (including hardening waves 1–4) are implemented.

---

## Key Features

### Customer Portal

- **Flight search & discovery (`/`, `/flights`):** One-way, two-step round-trip (enforcing return departure after outbound arrival), direct and single-stop same-airline connecting flights, client-side filtering and sorting, airport-timezone display.
- **Checkout & booking management (`/checkout`, `/bookings`, `/bookings/[code]`):** Multi-passenger support (adults, children, infants), automatic name normalization, identity document validation (CCCD, passport with expiry checks, birth certificate) with schedule-overlap prevention, baggage add-ons, agency & airline-scoped vouchers, live server-side quoting, timed seat holds with countdown, VNPay payment, e-ticket numbering, and self-service cancellation.
- **After-sales (`/bookings/[code]/refund/[direction]`, `/bookings/[code]/reschedule/[direction]`):** Direction-level refund quote and request, direction-level rescheduling with fare difference + fee checkout and automatic expiry handling.
- **Account & security (`/login`, `/register`, `/forgot-password`, `/reset-password`, `/account`):** Registration, session login, password reset links via email, profile and booking history.
- **Dynamic policy pages (`/chinh-sach/*`):** Terms of service, privacy policy, and refund/reschedule/baggage policies hydrated with active admin settings.

### AI Booking Assistant (`/assistant`)

- Natural-language flight search with multi-passenger, round-trip, cabin class, airline, nonstop, departure-window, refundable/changeable fare, and per-direction baggage constraints.
- Read-only booking tools (`list_my_bookings`, `get_booking`, `refund_quote`, `reschedule_options`) and human-in-the-loop approval cards for holding a booking or cancelling a `PENDING_PAYMENT` hold.
- Grounded policy Q&A (`read_policy`, `airline_rules`) with inline citations linking to exact sections of `/chinh-sach/*`.
- Real-time SSE tool-step streaming, persistent chat history in SQLite (24h chat TTL, 15m proposal TTL), stop/reset controls, and multi-worker hardening (canonicalized loop detection, structured context compaction, atomic proposal claiming).

### Operations Staff Portal (`/staff/*`)

- **Booking lookup (`/staff/bookings`, `/staff/bookings/[code]`):** Fast search by booking code, contact, or passenger identity document (including diacritic-insensitive search), read-only detail view, and e-ticket email resend.
- **Refund queue (`/staff/refunds`, `/staff/refunds/[id]`):** Review customer, `INVALID_PAYMENT`, and `FLIGHT_CANCELLED` refund requests; approve via VNPay Refund API, reject, retry partial failures, or mark as manually refunded.
- **Flight manifest (`/staff/flights`, `/staff/flights/[id]/passengers`):** View passenger manifests and flight details.

### Admin Console (`/admin/*`)

- **Catalog management:** Airports, airlines (with commission rates), dynamic cabin classes & base-price multipliers, fare families, and baggage options (`/admin/airports`, `/admin/airlines`, `/admin/cabin-classes`, `/admin/fare-families`).
- **Flight operations (`/admin/flights`, `/admin/flights/new`, `/admin/flights/[id]`):** Single and recurring bulk flight creation, seat inventory tracking, schedule updates (with customer email alerts), and flight cancellation that automatically cancels unpaid holds, releases vouchers, and queues 100% fee-free refunds for issued tickets.
- **Promotions & vouchers (`/admin/vouchers`):** `PERCENT` and `FIXED` vouchers with `AGENCY` or `AIRLINE` funding scopes, usage limits, and validity windows.
- **Users, groups & dynamic RBAC (`/admin/users`, `/admin/groups`, `/admin/permissions`):** Account locking, role groups (including sample `ACCOUNTANT` group), and live permission matrix.
- **System settings (`/admin/settings`):** Runtime configuration (e.g., hold minutes, fees, policy thresholds) validated by range and immediately reflected in new bookings and policy pages.
- **3-layer OTA reports (`/admin/reports`):** Agency net revenue (commission + service fee − agency voucher), airline reconciliation payables (reconciling exactly against settled GMV), route sales, payment gateway cashflow (`CHARGE` − `REFUND`), and flight load factors.

---

## Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>(Customer / Staff / Admin)"]
    FE["Next.js 16 Frontend<br/>:3000 (rewrites /api, /agent)"]
    BE["Spring Boot 4 Backend<br/>Modular Monolith :8080"]
    AG["AI Booking Agent<br/>FastAPI + LangChain :8000"]
    DB[("PostgreSQL 18<br/>Flyway V1–V5")]
    SQLITE[("SQLite<br/>Chat & Proposals")]
    POL["Policy Markdown<br/>(read-only mount)"]
    MAIL["Mailpit / SMTP<br/>:1025 / :8025"]
    VNP["VNPay Sandbox<br/>Payment & Refund API"]
    LLM["OpenAI-compatible<br/>LLM Provider"]

    Browser --> FE
    FE -->|"/api/*"| BE
    FE -->|"/agent/* (SSE)"| AG
    BE --> DB
    BE --> MAIL
    BE --> VNP
    AG --> BE
    AG --> SQLITE
    AG --> POL
    AG --> LLM
```

### Backend Modules (`vn.edu.uit.flightbooking`)

The backend is a **Spring Modulith** monolith. Each module exposes its public API from its root package and keeps `web`, `domain`, and `infra` internal. `ModularityTest` enforces strict boundaries and rejects cyclic dependencies.

| Module         | Responsibility                                                                                                                                         |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `common`       | Open module: `ErrorCode`, `BusinessException`, `GlobalExceptionHandler` (RFC 9457), `SecurityConfig`, `@RequirePermission`, `SettingsApi`, `LockRetry` |
| `identity`     | Accounts, session auth, password reset, dynamic roles/groups, permission matrix, `AccessControlInterceptor`                                            |
| `catalog`      | Airports, airlines (commission rates), dynamic cabin classes, fare families, baggage options                                                           |
| `flight`       | Flight admin, recurring generation, `SeatInventory`, `FlightSearch` (direct & 1-stop), cancellation events                                             |
| `promotion`    | Voucher management (`AGENCY` / `AIRLINE` funded), atomic usage reservation & release                                                                   |
| `booking`      | Live quoting, passenger rules & overlap prevention, atomic holds, expiry job, manifest & booking lookup                                                |
| `payment`      | VNPay charge signing, IPN & Return URL handling, e-ticket issuance, Refund API integration, ledger entries                                             |
| `aftersales`   | Refund quotes/requests/queue, rescheduling flow & expiry job, flight cancellation listeners                                                            |
| `report`       | 3-layer OTA revenue reports, airline reconciliation, route sales, GMV cashflow, load factors                                                           |
| `notification` | Post-commit async email delivery via Thymeleaf templates (account, ticket, refund, reschedule, disruption)                                             |

### Engineering Conventions

- **Money:** Stored and calculated as integer `BIGINT` / `long` VND (no floating-point currency).
- **Time:** Persisted as `timestamptz` / `Instant`; exposed by the API as `OffsetDateTime` in each airport's local timezone.
- **Locking order:** Global deadlock-prevention order `flights → payments → bookings → refund_requests/reschedules → flight_cabins → vouchers`, plus ascending advisory locks for passenger `(id_type, id_number)`.
- **Security:** Server-side session cookies (`HttpOnly`, configurable `Secure`) paired with SPA CSRF protection (`GET /api/auth/csrf`).
- **Errors:** Consistent RFC 9457 `ProblemDetail` payloads containing a machine-readable `code` and user-friendly message.
- **Schema migrations:** Hibernate runs with `ddl-auto=validate`; all DDL changes go through Flyway (`V1__init.sql`–`V5__ota_economics_vouchers_ledger.sql`). Dev seeds (`V100`–`V107`) load only under the `dev` profile.

---

## Tech Stack

| Layer            | Technologies                                                                                                                              |
| ---------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| **Frontend**     | Next.js `16.5`, React `19.3`, TypeScript `5`, Tailwind CSS `4`, GSAP `3.15`, `marked`, `openapi-typescript`                               |
| **Backend**      | Java `21`, Spring Boot `4.1`, Spring Modulith `2.1`, Spring Security, Spring Data JPA, Flyway, Thymeleaf, SpringDoc OpenAPI `3.1`, Lombok |
| **AI Agent**     | Python `3.12+`, FastAPI, Uvicorn, LangChain, OpenAI / Google GenAI SDKs, HTTPX, Pydantic, SQLite, `uv`                                    |
| **Database**     | PostgreSQL `18`                                                                                                                           |
| **Integrations** | VNPay Sandbox (Payment & Refund API), Mailpit / SMTP                                                                                      |
| **Testing**      | JUnit 5, MockMvc, Testcontainers (PostgreSQL 18), Playwright `1.64`, `pytest`                                                             |
| **DevOps & CI**  | Docker, Docker Compose, GitHub Actions (JDK 21 + Node.js 24)                                                                              |

---

## Repository Layout

```text
.
├── agent/                  # Python FastAPI AI booking assistant (LangChain, SQLite, evals)
├── backend/                # Spring Boot 4 modular monolith (vn.edu.uit.flightbooking)
│   └── src/main/resources/db/
│       ├── migration/      # Flyway schema migrations (V1–V5)
│       └── seed/           # Dev-only seed data (V100–V107)
├── frontend/               # Next.js 16 App Router UI (36 routes)
│   ├── content/chinh-sach/ # Policy Markdown shared by web pages and the AI agent
│   ├── e2e/                # Playwright E2E and unit-level specs (22 spec files)
│   └── scripts/perf.mjs    # NFR-01 p95 latency benchmark script
├── docs/                   # PRD, TDD, APP_FLOW, BACKEND_SCHEMA, DEMO, plans & specs
├── report/                 # Course project report chapters (Vietnamese)
├── DESIGN.md               # "SkyLine" design system tokens, typography & component rules
├── PRODUCT.md              # Product positioning, roles & constraints
├── docker-compose.yml      # Full 5-service stack definition
└── .env.example            # Root environment variable template
```

---

## Getting Started

### Prerequisites

- **Docker Desktop** (running — also required for backend tests using Testcontainers)
- **JDK 21** (for local backend development)
- **Node.js 24** (for local frontend development)
- **Python 3.12+ & [`uv`](https://docs.astral.sh/uv/)** (optional — for local AI agent development)

### 1. Configure Environment Variables

```bash
cp .env.example .env
```

Key settings in `.env`:

- Change `DB_PORT` and the port in `DB_URL` if port `5432` is already in use on your machine.
- Add `VNPAY_TMN_CODE` and `VNPAY_HASH_SECRET` from the [VNPay Sandbox Portal](https://sandbox.vnpayment.vn/devreg/) to test payments and refunds.
- _(Optional)_ To enable the AI booking assistant, copy `agent/.env.example` to `agent/.env` and set `OPENAI_API_KEY`, `OPENAI_BASE_URL`, and `OPENAI_MODEL` (any OpenAI-compatible endpoint, including Gemini).

### Option A — Full Stack with Docker Compose (Recommended)

```bash
docker compose up -d --build
```

This builds and starts all 5 services: `postgres`, `mailpit`, `backend`, `agent`, and `frontend`.

```bash
docker compose ps
```

> **Note:** `BACKEND_URL` and `AGENT_URL` are baked into the Next.js build inside `frontend/Dockerfile` (`http://backend:8080` and `http://agent:8000`). The flight seed (`V106`) generates flights for 60 days from first initialization—run `docker compose down -v && docker compose up -d --build` to refresh stale seed data before a demo.

### Option B — Local Development

1. **Start infrastructure:**

   ```bash
   docker compose up -d postgres mailpit
   ```

2. **Run the backend** (`dev` profile reads `../.env` and loads seed data):

   ```bash
   cd backend
   ./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
   ```

3. **Run the frontend** (proxies `/api/*` → `:8080` and `/agent/*` → `:8000`):

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

4. _(Optional)_ **Run the AI booking assistant:**

   ```bash
   cd agent
   uv sync
   uv run uvicorn flight_agent.app:create_app --factory --port 8000
   ```

### Service Endpoints

| Service                     | URL                                   |
| --------------------------- | ------------------------------------- |
| Web Application             | http://localhost:3000                 |
| AI Booking Assistant        | http://localhost:3000/assistant       |
| Backend REST API            | http://localhost:8080                 |
| Swagger UI (`dev` profile)  | http://localhost:8080/swagger-ui.html |
| Health Check                | http://localhost:8080/actuator/health |
| Mailpit Web UI (dev emails) | http://localhost:8025                 |
| Agent OpenAPI               | http://localhost:8000/openapi.json    |

### Demo Accounts

Seeded automatically under the `dev` profile (`V105`). Password for all accounts: **`Demo@1234`**.

| Role       | Email                   | Access Scope                                                     |
| ---------- | ----------------------- | ---------------------------------------------------------------- |
| Admin      | `admin@demo.local`      | Full administrative access + all staff capabilities              |
| Staff      | `staff@demo.local`      | Booking lookup, refund queue, flight manifests                   |
| Accountant | `accountant@demo.local` | Dynamic RBAC sample group: `REPORT_VIEW` & `BOOKING_MANAGE` only |
| Customer   | `customer@demo.local`   | Search, booking, VNPay checkout, refunds & rescheduling          |

- **Sample vouchers:** `WELCOME10` (agency-funded), `VN150K` (Vietnam Airlines), `VJ100K` (Vietjet Air).
- **VNPay Sandbox test card:** NCB `9704198526191432198`, holder `NGUYEN VAN A`, issue date `07/15`, OTP `123456`.

---

## Testing, Performance & CI

### Backend (JUnit 5 + Testcontainers)

89 Java test files covering module boundaries (`ModularityTest`), Flyway migrations, dynamic RBAC, concurrent seat booking, payment idempotency, refunds, rescheduling, and flight cancellation.

```bash
cd backend
./mvnw verify                          # full test suite (requires Docker)
./mvnw test -Dtest=SecurityConfigTest  # run a single test class
```

### Frontend (Lint, Build, Playwright E2E & Perf)

22 Playwright spec files covering smoke tests, customer search/booking/after-sales flows, staff & admin consoles, dynamic permissions, policy pages, AI assistant streaming, and the D1–D11 demo scenarios.

```bash
cd frontend
npm run lint
npm run build                                    # includes TypeScript type-checking
npx playwright install chromium                  # first time only
E2E_BASE_URL=http://localhost:3000 npm run e2e   # runs against live stack
node scripts/perf.mjs                            # NFR-01 p95 latency benchmark
```

When changing any backend API contract, start the backend on port `8080` and regenerate the frontend OpenAPI types (never edit `src/lib/api-types.ts` by hand):

```bash
cd frontend
npm run gen:api
```

### AI Booking Assistant

```bash
cd agent
uv run pytest                          # 8 offline test files (mocked LLM & backend)
uv run python -m evals.run             # live-model evaluation (requires agent/.env)
```

### Continuous Integration

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs on every push and pull request:

- **Backend job:** `./mvnw -B verify` on Temurin JDK 21.
- **Frontend job:** `npm ci`, `npm run lint`, and `npm run build` on Node.js 24.

---

## License

Licensed under the [MIT License](LICENSE) © 2026 Nguyễn Hùng Cường.
