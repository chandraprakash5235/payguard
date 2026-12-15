# PayGuard

**Production-Oriented Wallet-to-Wallet Payment Processing & Fraud Detection Platform**

> [!NOTE]
> **Implementation Status:** PayGuard is currently at **Phase 0 (Project Foundation)**. Only the Git repository foundation (`master` branch, `README.md`, an empty `.gitignore`, and the `docs/architecture`, `docs/database`, and `docs/decisions` directories) exists today. All application modules, database migrations, fraud pipelines, tests, and deployment manifests described below are **Planned** unless explicitly marked **Implemented**.

---

## Table of Contents

- [Project Overview](#project-overview)
- [Implementation Status Summary](#implementation-status-summary)
- [Objectives](#objectives)
- [Core Features](#core-features)
- [Technology Stack](#technology-stack)
- [Modular Monolith Architecture](#modular-monolith-architecture)
- [Double-Entry Ledger Accounting](#double-entry-ledger-accounting)
- [Planned Directory Structure](#planned-directory-structure)
- [Development Roadmap](#development-roadmap)
- [Development Workflow](#development-workflow)
- [Project Disclaimer](#project-disclaimer)

---

## Project Overview

**PayGuard** is a planned backend platform designed for secure, auditable, wallet-to-wallet payment processing paired with near-real-time fraud detection. It models the core mechanics of modern financial infrastructure: strict idempotency, immutable double-entry ledger accounting, distributed concurrency control, asynchronous event streaming, and automated risk evaluation.

Rather than introducing premature microservice sprawl at the outset, PayGuard is architected as a **Modular Monolith** built on **Java 25** and **Spring Boot 4.x**. Domain capabilities (Identity, Wallet, Transfer, Ledger, Fraud, Notification, and Audit) are isolated behind explicit module boundaries and persistent transactional guarantees, enabling deterministic local development while keeping future service extraction straightforward.

---

## Implementation Status Summary

| Area | Status | Notes |
| :--- | :--- | :--- |
| Git Repository & Documentation Foundation | **Implemented** | `master` branch initialized with `README.md`, `.gitignore` (empty), and `docs/{architecture,database,decisions}` directories. |
| Spring Boot 4.x / Java 25 Application Skeleton | **Planned** | Maven/Gradle build configuration, application entry point, and profiles. |
| Authentication & Authorization (Spring Security + JWT) | **Planned** | Stateless JWT issuance, refresh/revocation strategy, and RBAC. |
| Wallet, Transfer & Refund Engine | **Planned** | Wallet lifecycle, idempotent transfers, refunds, and PostgreSQL row-level locking. |
| Double-Entry Ledger & Flyway Migrations | **Planned** | Immutable debit/credit journal tables and balance reconciliation. |
| Redis Caching & Rate Limiting | **Planned** | Velocity counters, rate limiting, token revocation, and read caching (not used for financial correctness). |
| Kafka Event Streaming & Fraud Detection | **Planned** | Outbox publishing, risk scoring rules, and transaction flagging. |
| Transaction Notifications & Audit Logging | **Planned** | Kafka-driven user notifications and immutable operational/security audit trail. |
| Integration & Contract Testing (Testcontainers) | **Planned** | Ephemeral PostgreSQL, Redis, and Kafka test suites. |
| Observability (Prometheus & Grafana) | **Planned** | Micrometer metrics, custom financial/fraud KPIs, and dashboards. |
| CI/CD & Cloud Deployment (Docker, Jenkins, Kubernetes, AWS) | **Planned** | Containerization, pipeline automation, and EKS/RDS/MSK manifests. |

---

## Objectives

PayGuard is designed around the following engineering and operational objectives:

1. **Financial Correctness & Zero Silent Drift**
   Guarantee that every balance movement is backed by balanced, immutable double-entry ledger records persisted atomically within ACID database transactions.
2. **Idempotent & Concurrency-Safe Transfers**
   Prevent double-spending and duplicate processing under retries, network timeouts, or concurrent requests via PostgreSQL row-level locking (`SELECT ... FOR UPDATE`), database-persisted idempotency keys, and ACID transactions.
3. **Proactive Fraud Detection**
   Evaluate transfer velocity, behavioral anomalies, and threshold rules asynchronously and inline without degrading core transaction throughput.
4. **Clean Domain Modularity**
   Enforce strict separation between modules inside a modular monolith so domain invariants remain encapsulated and testable.
5. **Production-Grade Operability**
   Provide full-stack observability (Prometheus metrics, Grafana dashboards, structured logs, health probes), reproducible containerized testing with Testcontainers, and automated CI/CD delivery targeting Kubernetes on AWS.

---

## Core Features

### Implemented

- **Repository Foundation:** Initialized Git repository structure on `master` with `README.md`, an empty `.gitignore`, and the `docs/architecture`, `docs/database`, and `docs/decisions` directories.

### Planned

- **Identity & Access Management (`auth`)**
  - User registration, credential hashing, and stateless **JWT** authentication via **Spring Security**.
  - Role-based access control (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`) and token revocation tracking in **Redis**.
- **Wallet Management (`wallet`)**
  - Multi-wallet support per user or currency scope, wallet status lifecycle (`ACTIVE`, `FROZEN`, `CLOSED`), and balance projection queries.
- **Wallet-to-Wallet Payment Processing (`transfer`)**
  - Atomic peer-to-peer transfers (without platform fees in the initial scope) with mandatory `Idempotency-Key` enforcement.
  - Validation of wallet state, available funds, transfer limits, and self-transfer guards.
  - PostgreSQL row-level locking to preserve financial consistency and prevent double-spending, combined with deterministic lock ordering to reduce database deadlock risk during concurrent bidirectional transfers.
- **Refund Management (`transfer` / `ledger`)**
  - Full and partial transfer refunds modeled as explicit compensating double-entry ledger transactions linked to the original transfer, preserving ledger immutability.
- **Double-Entry Ledger (`ledger`)**
  - Append-only journal and ledger entry tables enforcing `SUM(debits) == SUM(credits)` per transaction.
  - Complete audit history for user wallets and settlement/clearing accounts (without platform fee accounts in the initial transfer scope).
- **Fraud Detection & Risk Scoring (`fraud`)**
  - Synchronous pre-checks (blocklists, frozen accounts, hard transaction caps) and asynchronous **Kafka**-driven risk evaluation.
  - Sliding-window velocity checks (transactions per minute/hour, cumulative daily amount) powered by **Redis**.
  - Risk score generation (`APPROVED`, `REVIEW`, `REJECTED`) with automated wallet freeze triggers and compliance alert events.
- **Transactional Outbox & Event Streaming (`messaging`)**
  - Reliable event publication from **PostgreSQL** to **Kafka** using the transactional outbox pattern to prevent dual-write inconsistencies.
- **Transaction Notifications (`notification`)**
  - Asynchronous **Kafka**-driven user notifications for completed transfers, incoming funds, refund processing, and fraud/security alerts.
- **Audit Logging (`audit`)**
  - Immutable, structured audit trail capturing authentication events, wallet status changes, fraud review decisions, and financial transactions.
- **Observability & Auditing (`observability`)**
  - Actuator endpoints, **Prometheus** metric scraping (transfer latency, failure rates, fraud hit rates, ledger lag), and **Grafana** operational dashboards.

---

## Technology Stack

All runtime, data, testing, and infrastructure components below are **Planned** for implementation across upcoming phases:

| Category | Technology | Planned Role in PayGuard |
| :--- | :--- | :--- |
| **Language** | **Java 25** | Primary backend runtime leveraging modern language features, records, pattern matching, and virtual threads. |
| **Framework** | **Spring Boot 4.x** | Application foundation, dependency injection, configuration, REST APIs, and Actuator health/metrics. |
| **Security** | **Spring Security & JWT** | Stateless request authentication, filter chain enforcement, and role/scope authorization. |
| **Primary Database** | **PostgreSQL** | ACID-compliant system of record for accounts, wallets, transfers, outbox events, and double-entry ledger entries. |
| **Persistence** | **JPA (Spring Data JPA / Hibernate)** | Entity mapping, repository abstractions, PostgreSQL row-level pessimistic locking (`PESSIMISTIC_WRITE`), and custom query execution. |
| **Schema Migrations** | **Flyway** | Versioned, deterministic SQL schema evolution and constraint management across environments. |
| **In-Memory Store** | **Redis** | Velocity counters for fraud rules, rate limiting, token revocation tracking, and read caching. Redis is not responsible for financial correctness or double-spending prevention. |
| **Event Streaming** | **Apache Kafka** | Asynchronous domain event backbone (`transfer.completed`, `fraud.flagged`, `wallet.frozen`, `audit.logged`). |
| **Testing** | **Testcontainers** | Ephemeral Docker-backed PostgreSQL, Redis, and Kafka instances for realistic integration tests. |
| **Containerization** | **Docker** | Reproducible multi-stage application images and local dependency orchestration via Compose. |
| **CI/CD** | **Jenkins** | Declarative build, test, static analysis, container image publishing, and deployment pipelines. |
| **Orchestration** | **Kubernetes** | Container scheduling, horizontal autoscaling, liveness/readiness probes, and rolling deployments. |
| **Cloud Platform** | **AWS** | Managed cloud hosting target (e.g., EKS for Kubernetes, RDS for PostgreSQL, ElastiCache for Redis, MSK for Kafka, ECR for images). |
| **Metrics** | **Prometheus** | Time-series collection of JVM, HTTP, PostgreSQL, Kafka consumer, and custom payment/fraud metrics. |
| **Visualization** | **Grafana** | Operational dashboards and alerting for latency percentiles, throughput, ledger integrity, and fraud anomalies. |

---

## Modular Monolith Architecture

PayGuard follows a **Modular Monolith** architecture. All domain modules run within a single Spring Boot deployable unit while maintaining strict logical boundaries:

- **No cross-module table joins or direct repository access:** Modules communicate via well-defined internal service interfaces or asynchronous domain events.
- **Single ACID transaction boundary for money movement:** Wallet state updates, double-entry ledger postings, and outbox event writes commit together in PostgreSQL.
- **Asynchronous decoupling for secondary workflows:** Fraud analysis, compliance alerting, and notifications consume events from Kafka without adding tail latency to the critical transfer path.

```text
                        +---------------------------------------+
                        |      Clients / API Consumers          |
                        +-------------------+-------------------+
                                            | HTTPS / JSON (JWT + Idempotency-Key)
                                            v
+---------------------------------------------------------------------------------------+
|                        PayGuard Modular Monolith (Java 25 / Spring Boot 4.x)          |
|                                                                                       |
|  +------------------------+   +------------------------+   +-----------------------+  |
|  |   API & Security       |   |   Transfer & Refund    |   |   Wallet Module       |  |
|  |  - Spring Security     |-->|  - Idempotency Guard   |-->|  - Account Lifecycle  |  |
|  |  - JWT Filter & RBAC   |   |  - Limit Validation    |   |  - Row-Level Locks    |  |
|  +------------------------+   +-----------+------------+   +-----------+-----------+  |
|                                           |                            |              |
|                                           v                            v              |
|  +------------------------+   +----------------------------------------------------+  |
|  |   Fraud Module         |   |   Double-Entry Ledger Module                       |  |
|  |  - Pre-Auth Rules      |<--|  - Immutable Journal & Debit/Credit Entries        |  |
|  |  - Velocity Scoring    |   |  - Transactional Outbox Writer                     |  |
|  +-----------+------------+   +-------------------------+--------------------------+  |
|              |                                          |                             |
|              |   +----------------------------------+   |                             |
|              |   |  Notification & Audit Modules    |   |                             |
|              |   |  - Kafka Event Consumers         |   |                             |
|              |   +----------------------------------+   |                             |
+--------------|------------------------------------------|-----------------------------+
               |                                          |
               v                                          v
    +---------------------+                   +-----------------------+
    |       Redis         |                   |   PostgreSQL + JPA    |
    | - Velocity Windows  |                   |   (Flyway Managed)    |
    | - Rate Limits       |                   | - Wallets & Row Locks |
    | - Token/Read Cache  |                   | - Transfers & Refunds |
    +---------------------+                   | - Ledger & Outbox     |
                                              +-----------+-----------+
                                                          | Outbox Relay
                                                          v
    +---------------------+                   +-----------------------+
    | Prometheus/Grafana  |<---- Metrics -----|     Apache Kafka      |
    | - Dashboards/Alerts |                   | - transfer.events     |
    +---------------------+                   | - fraud.alerts        |
                                              | - audit/notifications |
                                              +-----------------------+
```

---

## Double-Entry Ledger Accounting

In PayGuard, **balances are never updated by arbitrary overwrites alone**; every financial movement is governed by **double-entry bookkeeping** so every cent is traceable and mathematically verifiable.

### Core Accounting Invariants

1. **Zero-Sum Transactions:** Every ledger transaction consists of two or more immutable `ledger_entries` (at least one `DEBIT` and one `CREDIT`) whose signed amounts sum to exactly `0` within a given currency.
2. **Append-Only Immutability:** Ledger rows are never updated or deleted. Corrections, refunds, or reversals are modeled as explicit compensating ledger transactions referencing the original transaction ID.
3. **PostgreSQL Row-Level Locking & Lock Ordering:** Financial consistency and double-spending prevention are enforced in PostgreSQL via row-level pessimistic locking (`SELECT ... FOR UPDATE`). When transferring between Wallet A and Wallet B, database row locks are acquired in ascending canonical wallet ID order (`min(id)` then `max(id)`) to reduce deadlock risk under concurrent bidirectional transfers.
4. **Idempotent Execution:** Every transfer request requires a client-supplied `Idempotency-Key` persisted in PostgreSQL. Duplicate submissions return the original transfer outcome without posting duplicate ledger entries.

### Example Wallet-to-Wallet Transfer Flow

Suppose **Alice (`wallet_101`)** transfers **150.00 USD** to **Bob (`wallet_205`)** (the initial wallet-to-wallet transfer scope has no platform fees):

| Entry ID | Transaction ID | Account / Wallet | Entry Type | Amount (USD) | Balance Impact |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `le_001` | `txn_9001` | `wallet_101` (Alice) | `DEBIT` | `150.00` | `-150.00` |
| `le_002` | `txn_9001` | `wallet_205` (Bob) | `CREDIT` | `150.00` | `+150.00` |

- **Total Debits:** `150.00`
- **Total Credits:** `150.00`
- **Net Ledger Delta:** `0.00`

Both entries, the transfer record, updated wallet balance projections, and the outbox event commit in a **single PostgreSQL ACID transaction**.

---

## Planned Directory Structure

The repository currently contains only root foundation files (`README.md` and an empty `.gitignore`) and the empty `docs/architecture`, `docs/database`, and `docs/decisions` directories. The planned structure below illustrates the target modular monolith layout:

```text
payguard/
|-- .gitignore                                   # [Implemented] Git ignore rules (currently empty)
|-- README.md                                    # [Implemented] Project documentation
|-- pom.xml                                      # [Planned] Maven build (Java 25, Spring Boot 4.x)
|-- Jenkinsfile                                  # [Planned] Jenkins CI/CD pipeline definition
|-- compose.yaml                                 # [Planned] Local Docker Compose (Postgres, Redis, Kafka, Prometheus, Grafana)
|-- Dockerfile                                   # [Planned] Multi-stage production container build
|-- docs/                                        # [Implemented] Existing documentation directory structure
|   |-- architecture/                            # [Implemented] Architecture diagrams & specs (content planned)
|   |-- database/                                # [Implemented] Schema design & ledger ERDs (content planned)
|   \-- decisions/                               # [Implemented] Architecture Decision Records (ADRs) (content planned)
|-- docker/                                      # [Planned] Local container configuration overrides
|-- monitoring/                                  # [Planned] Observability configuration
|   |-- prometheus/
|   |   \-- prometheus.yml
|   \-- grafana/
|       \-- dashboards/
|-- k8s/                                         # [Planned] Kubernetes manifests / Helm charts for AWS EKS
|   |-- base/
|   \-- overlays/
|       |-- staging/
|       \-- prod/
\-- src/
    |-- main/
    |   |-- java/com/payguard/
    |   |   |-- PayGuardApplication.java         # [Planned] Spring Boot application entry point
    |   |   |-- common/                          # [Planned] Shared exceptions, idempotency, clock, & value objects
    |   |   |-- auth/                            # [Planned] Spring Security, JWT provider, & user identity
    |   |   |-- wallet/                          # [Planned] Wallet accounts, statuses, & PostgreSQL row-level locking
    |   |   |-- transfer/                        # [Planned] Wallet-to-wallet transfer & refund orchestration & REST API
    |   |   |-- ledger/                          # [Planned] Double-entry journal, entries, & reconciliation queries
    |   |   |-- fraud/                           # [Planned] Rule engine, Redis velocity checks, & risk scoring
    |   |   |-- messaging/                       # [Planned] Transactional outbox relay & Kafka producers/consumers
    |   |   |-- notification/                    # [Planned] Kafka-driven transaction & security notifications
    |   |   \-- audit/                           # [Planned] Immutable audit logging for security & financial actions
    |   \-- resources/
    |       |-- application.yml                  # [Planned] Base configuration
    |       |-- application-local.yml            # [Planned] Local development profile
    |       \-- db/migration/                    # [Planned] Flyway SQL migrations (V1__init_schema.sql, ...)
    \-- test/
        \-- java/com/payguard/
            |-- unit/                            # [Planned] Pure domain & ledger invariant unit tests
            \-- integration/                     # [Planned] Testcontainers suites (PostgreSQL, Redis, Kafka)
```

---

## Development Roadmap

- **Phase 0 - Project Foundation (`Implemented`)**
  - Initialize Git repository on `master` with `README.md`, an empty `.gitignore`, and the `docs/architecture`, `docs/database`, and `docs/decisions` directories.
- **Phase 1 - Core Skeleton & Database Foundation (`Planned`)**
  - Bootstrap Java 25 + Spring Boot 4.x build, Docker Compose local dependencies, and initial Flyway migrations for users, wallets, transfers, ledger entries, audit logs, and outbox tables.
- **Phase 2 - Security, Wallets, Transfers & Double-Entry Ledger (`Planned`)**
  - Implement Spring Security + JWT authentication, wallet lifecycle endpoints, atomic wallet-to-wallet transfers (no platform fees in initial scope), refund management, database-persisted idempotency keys, PostgreSQL row-level locking, and double-entry ledger verification.
- **Phase 3 - Redis Caching, Kafka Fraud Engine, Notifications & Audit Logging (`Planned`)**
  - Add Redis rate limiting and velocity windows, transactional outbox publishing to Kafka, asynchronous fraud risk scoring (`APPROVED`, `REVIEW`, `REJECTED`), automated wallet freeze workflows, transaction notifications, and structured audit logging.
- **Phase 4 - Comprehensive Testing (`Planned`)**
  - Build unit test coverage for ledger invariants and full end-to-end integration tests with Testcontainers (PostgreSQL, Redis, Kafka), including concurrent transfer race-condition tests.
- **Phase 5 - Observability (`Planned`)**
  - Expose Prometheus metrics (custom business/fraud/ledger gauges and histograms) and provision Grafana dashboards and alert rules.
- **Phase 6 - CI/CD & Cloud Deployment (`Planned`)**
  - Author multi-stage Dockerfile, Jenkins CI/CD pipeline, and Kubernetes manifests configured for AWS (EKS, RDS, ElastiCache, MSK).

---

## Development Workflow

Once application scaffolding begins in Phase 1, development is planned to follow a disciplined engineering workflow:

1. **Branching Strategy**
   - `master` serves as the primary integration branch (branch protection rules are not currently configured/verified and should be enabled when remote repository hosting is set up).
   - All changes are developed on short-lived branches (`feat/<scope>`, `fix/<scope>`, `docs/<scope>`, `chore/<scope>`).
2. **Commit Convention**
   - Follow [Conventional Commits](https://www.conventionalcommits.org/) (e.g., `feat(ledger): enforce balanced debit-credit invariant`, `fix(transfer): order wallet locks deterministically`).
3. **Database Migration Discipline**
   - Schema changes are introduced exclusively through immutable, forward-only Flyway migrations (`V<version>__<description>.sql`). Existing applied migrations are never edited retroactively.
4. **Verification Gate (Planned)**
   - Local changes must pass unit tests and Testcontainers-backed integration tests before opening a pull request.
   - Jenkins CI will execute compilation, static analysis, unit/integration test suites, Docker image builds, and staged Kubernetes deployments.

---

## Project Disclaimer

PayGuard is a **software engineering portfolio and reference architecture project** created to demonstrate production-oriented payment processing, double-entry accounting, fraud detection patterns, and cloud-native operational practices.

- It is **not** a licensed payment processor, bank, money transmitter, or PCI-DSS / SOC 2 / AML / KYC-certified financial product.
- Do **not** deploy or use this platform to process real monetary funds or sensitive financial data in production without full legal licensing, regulatory compliance programs, external security audits, and certified payment gateway integrations.

## Continuous Integration

PayGuard uses Jenkins for automated continuous integration.

The pipeline performs:

- GitHub source code checkout
- Java, Git, Docker and Maven environment verification
- Automated Maven compilation and testing
- PostgreSQL integration testing using Testcontainers
- JUnit test report publishing
- JAR artifact archiving and fingerprinting

Jenkins uses SCM polling every two minutes to detect source code changes.

Automated security scanning and quality gates will be integrated incrementally.
