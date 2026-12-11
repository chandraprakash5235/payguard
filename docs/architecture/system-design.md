# PayGuard - High-Level System Design

## 1. Introduction

### 1.1 Purpose

PayGuard is a production-oriented wallet-to-wallet payment processing and fraud detection platform designed to demonstrate secure, reliable, and scalable financial transaction processing.

### 1.2 Design Objectives

- Financial consistency
- Secure payment processing
- Prevention of double-spending
- Idempotent transaction execution
- Immutable financial ledger
- Fraud detection and prevention
- Scalability and maintainability
- System observability

### 1.3 Project Scope

#### In Scope

- User registration and authentication
- Wallet creation and management
- Wallet-to-wallet money transfers
- Transaction history
- Double-entry ledger accounting
- Idempotency management
- Full and partial refunds
- Fraud detection
- API rate limiting
- Transaction notifications
- Audit logging
- Wallet freezing and unfreezing

#### Out of Scope

- Real banking integration
- UPI integration
- Credit and debit card processing
- International money transfers
- Currency conversion
- Platform fees
- Real money processing

## 2. Functional Requirements

| ID | Requirement |
| :--- | :--- |
| FR-01 | User registration and login |
| FR-02 | JWT authentication and RBAC |
| FR-03 | Wallet creation and management |
| FR-04 | Wallet balance enquiry |
| FR-05 | Wallet-to-wallet transfers |
| FR-06 | Duplicate transaction prevention |
| FR-07 | Double-spending prevention |
| FR-08 | Double-entry ledger accounting |
| FR-09 | Transaction history |
| FR-10 | Full and partial refunds |
| FR-11 | Fraud detection |
| FR-12 | API rate limiting |
| FR-13 | Transaction notifications |
| FR-14 | Audit logging |
| FR-15 | Wallet freezing and unfreezing |

## 3. Non-Functional Requirements

| ID | Category | Requirement |
| :--- | :--- | :--- |
| NFR-01 | Performance | Low-latency API responses |
| NFR-02 | Availability | Minimize service downtime |
| NFR-03 | Consistency | Strong financial consistency |
| NFR-04 | Durability | Preserve committed financial records |
| NFR-05 | Security | Authentication, authorization and encryption |
| NFR-06 | Scalability | Support horizontal application scaling |
| NFR-07 | Reliability | Prevent duplicate financial transactions |
| NFR-08 | Observability | Centralized logs, metrics and tracing |
| NFR-09 | Maintainability | Clearly defined module boundaries |
| NFR-10 | Testability | Unit, integration and concurrency testing |
| NFR-11 | Recoverability | Database backup and recovery |
| NFR-12 | Auditability | Traceable financial and security operations |

## 4. Proposed System Design Targets

The following targets are provisional and must be validated through performance and load testing.

| Metric | Proposed Target |
| :--- | :--- |
| API response time | p95 under 300 ms |
| Transfer throughput | 100 transactions per second |
| System availability | 99.9% |
| API rate limit | 100 requests per minute per authenticated user |
| Financial consistency | Strong consistency |
| Duplicate financial postings | Zero |
| Unbalanced ledger transactions | Zero |

## 5. Open Design Decisions

- Initial simulated wallet funding mechanism (TBD)
- Supported currencies (TBD)
- Maximum transaction amount (TBD)
- Daily transfer limits (TBD)
- Fraud review and approval workflow (TBD)
- Idempotency key retention period (TBD)
- Database recovery objectives (TBD)

## 6. High-Level Architecture

### 6.1 Modular Monolith Architecture and Justification

PayGuard uses a **Modular Monolith** architecture implemented on **Java 25** and **Spring Boot 4.x**. Domain capabilities are organized into cohesive internal modules within a single deployable runtime rather than distributed microservices.

**Justification:**

1. **Strong ACID Financial Consistency:** Wallet balance projections, double-entry ledger postings, database-persisted idempotency records, audit entries, and transactional outbox events commit together within a single PostgreSQL ACID transaction without distributed two-phase commit overhead.
2. **Reduced Operational Complexity:** A single Spring Boot deployable simplifies local development, Flyway schema management, observability wiring, and CI/CD pipelines during the initial phases while still supporting horizontal scaling behind a load balancer.
3. **Deterministic Testing:** Integration and concurrency tests can validate end-to-end payment invariants against real PostgreSQL, Redis, and Kafka instances using Testcontainers in one cohesive test suite.
4. **Future Service Extraction Path:** Strict logical boundaries between modules (`auth`, `wallet`, `transfer`, `ledger`, `fraud`, `messaging`, `notification`, `audit`) allow high-throughput or independently scaling workloads (such as `fraud` or `notification`) to be extracted into standalone services later without rewriting core domain logic.

### 6.2 System Architecture Diagram

```mermaid
flowchart TB
    Client["Clients and API Consumers (HTTPS / JSON, JWT, Idempotency-Key)"]

    subgraph App["PayGuard Modular Monolith (Java 25, Spring Boot 4.x)"]
        direction TB
        Security["API Layer and Auth Module (JWT Filter, RBAC, Rate Limit Filter)"]
        Transfer["Transfer Module (Payment Transfers, Refunds, Idempotency Guard)"]
        Wallet["Wallet Module (Lifecycle, Balance Projection, Row Locks)"]
        Ledger["Ledger Module (Authoritative Double-Entry Journal)"]
        Fraud["Fraud Module (Pre-Checks and Velocity Scoring)"]
        Messaging["Messaging Module (Outbox Relay and Kafka Clients)"]
        Notification["Notification Module (Async User Alerts)"]
        Audit["Audit Module (Immutable Audit Trail)"]

        Security --> Transfer
        Security --> Wallet
        Transfer --> Wallet
        Transfer --> Ledger
        Transfer --> Fraud
        Transfer --> Messaging
        Transfer --> Audit
        Fraud --> Wallet
        Fraud --> Messaging
        Fraud --> Audit
        Wallet --> Messaging
        Wallet --> Audit
        Security --> Messaging
        Security --> Audit
    end

    subgraph Data["Data and Event Infrastructure"]
        direction LR
        PostgreSQL["PostgreSQL + JPA + Flyway (Financial Source of Truth: Core Planned and Proposed Tables - see Section 9.1)"]
        Redis["Redis (Caching, API Rate Limiting, Token Revocation, Fraud Velocity Windows)"]
        Kafka["Apache Kafka (Async Domain Event Bus)"]
    end

    subgraph Obs["Observability"]
        direction LR
        Prometheus["Prometheus (Metrics Scraping)"]
        Grafana["Grafana (Dashboards and Alerts)"]
    end

    Client --> Security
    Security --> Redis
    Fraud --> Redis
    Security --> PostgreSQL
    Wallet --> PostgreSQL
    Transfer --> PostgreSQL
    Ledger --> PostgreSQL
    Messaging --> PostgreSQL
    Audit --> PostgreSQL
    Messaging -->|Outbox Relay| Kafka
    Kafka --> Fraud
    Kafka --> Notification
    Kafka --> Audit
    Notification --> PostgreSQL
    App -->|Actuator and Micrometer Metrics| Prometheus
    Prometheus --> Grafana
```

### 6.3 Infrastructure Components and Responsibilities

| Component | Technology | Primary Responsibilities |
| :--- | :--- | :--- |
| **Application Runtime** | Java 25, Spring Boot 4.x, Spring Security (JWT) | Hosts REST endpoints, stateless JWT authentication, RBAC (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`), module orchestration, and Actuator health/metrics endpoints. |
| **Financial System of Record** | PostgreSQL, Spring Data JPA, Flyway | Serves as the single financial source of truth (see Section 9.1 for full Core Planned vs. Proposed table inventory). Stores `users`, `refresh_tokens`, `wallets`, `payment_transfers`, `ledger_accounts`/`ledger_transactions`/`ledger_entries`, `idempotency_keys`, `audit_logs`, `outbox_events`, `processed_events`, and proposed tables (`refresh_token_families`, `revoked_tokens`, `refunds`, `fraud_assessments`, `fraud_alerts`, `notifications`). Enforces financial consistency and double-spending prevention via ACID transactions and row-level pessimistic locking (`SELECT ... FOR UPDATE`) with canonical lock ordering to reduce deadlock risk. |
| **In-Memory Cache & Rate Limiter** | Redis | Handles API rate limiting, read/token caching, JWT revocation tracking, and sliding-window fraud velocity counters. **Redis is not responsible for financial correctness, balance authority, or double-spending prevention.** |
| **Asynchronous Event Backbone** | Apache Kafka | Transports domain events published from the PostgreSQL transactional outbox to decoupled consumers for fraud risk scoring (`APPROVED`, `REVIEW`, `REJECTED`), user notifications, and secondary audit processing. |
| **Observability Stack** | Prometheus, Grafana | Scrapes JVM, HTTP, database, Kafka, and custom payment/fraud metrics and visualizes system health, latency, and ledger/fraud anomalies. Alert thresholds and dashboard panels are TBD. |
| **Delivery & Runtime Environment** | Docker, Testcontainers, Jenkins, Kubernetes, AWS | Provides reproducible local dependencies, containerized integration testing, CI/CD pipelines, and cloud deployment targets (EKS, RDS, ElastiCache, MSK, ECR). Exact cluster topology and sizing are TBD. |

### 6.4 Synchronous and Asynchronous Communication Strategies

#### Synchronous Communication (Critical Financial Path)

1. **External Client Requests:** Clients communicate over HTTPS/JSON using stateless JWT bearer tokens for authentication and a mandatory `Idempotency-Key` header on mutating payment operations (transfers and refunds).
2. **Pre-Transaction Guardrails:** Incoming requests pass through Spring Security authentication/authorization and Redis-backed rate limiting before entering domain services.
3. **In-Process ACID Execution:** Within the modular monolith, `transfer`, `wallet`, `ledger`, and synchronous `fraud` pre-checks execute as in-process Java method calls inside a single PostgreSQL transaction boundary:
   - Validate idempotency state in PostgreSQL.
   - Acquire PostgreSQL row-level locks on participating wallets in deterministic canonical ID order (`min(id)` then `max(id)`) to reduce deadlock risk.
   - Validate wallet statuses (`ACTIVE`) and sufficient balance, update balance projections, append balanced double-entry debit/credit rows, and insert an outbox event record atomically.
4. **Latency Discipline:** Non-critical work (notification dispatch, asynchronous velocity aggregation, externalized audit fan-out) is excluded from the synchronous request path so p95 API latency remains within design targets.

#### Asynchronous Communication (Transactional Outbox + Kafka)

1. **Transactional Outbox Pattern:** Domain events are written to a PostgreSQL `outbox_events` table in the same ACID transaction as the ledger and transfer commit. This eliminates dual-write inconsistencies between PostgreSQL and Kafka.
2. **Outbox Relay to Kafka:** An outbox relay reads unpublished outbox rows and publishes them to Apache Kafka topics (relay mechanism such as scheduled polling vs. CDC, polling cadence, and exact topic/partition layout are TBD).
3. **Idempotent Kafka Consumers:**
   - **Fraud Consumer:** Evaluates sliding-window velocity metrics in Redis and transaction attributes to produce standardized fraud decisions (`APPROVED`, `REVIEW`, `REJECTED`), triggering automated wallet freezes or compliance review workflows when thresholds are breached (threshold values and manual review SLA: TBD).
   - **Notification Consumer:** Dispatches user notifications for transfer completion, incoming funds, refund processing, and fraud/security alerts (delivery channels and provider integration: TBD).
   - **Audit Consumer:** Persists asynchronous operational and compliance event records alongside synchronous security/financial audit logs.
4. **Delivery Guarantees & Failure Handling:** Consumers are designed to be idempotent to safely handle Kafka at-least-once delivery. Retry backoff policies and Dead Letter Queue (DLQ) topic topology are TBD.

### 6.5 Architectural Principles and Module Boundaries

1. **PostgreSQL as Financial Source of Truth:** All authoritative wallet balances, double-entry ledger records, refund compensations, and idempotency outcomes reside exclusively in PostgreSQL. Cache misses or Redis unavailability must never compromise ledger integrity.
2. **Strict Module Encapsulation:** Each domain module (`auth`, `wallet`, `transfer`, `ledger`, `fraud`, `messaging`, `notification`, `audit`, `common`) owns its internal entities, repositories, and invariants:
   - Modules must not directly query or join database tables owned by another module.
   - Cross-module interactions occur only through explicitly exposed module service interfaces/DTOs or asynchronous Kafka domain events.
   - Automated architecture boundary checks (such as ArchUnit or Spring Modulith verification) are TBD.
3. **Ledger Immutability & Compensating Refunds:** Committed `ledger_entries` are append-only and never modified or deleted. Full and partial refunds create explicit compensating double-entry transactions referencing the original transfer.
4. **Separation of Concerns Between Fast Path and Risk/Notification Paths:** Synchronous transfer execution remains isolated from downstream notification failures and heavy asynchronous fraud analytics.
5. **Security and Auditability by Default:** All privileged and state-changing actions require authenticated identities, explicit RBAC enforcement, and structured audit trail generation.

## 7. Module Responsibilities and Dependencies

PayGuard decomposes the modular monolith into nine logical modules under `com.payguard.*`. Each module owns its persistence schema boundary and exposes narrow internal service interfaces and domain events. Direct cross-module repository access and cross-module SQL joins are prohibited.

### 7.1 Module Dependency Diagram

```mermaid
flowchart TB
    Transfer["transfer (Payments and Refunds)"]
    Fraud["fraud (Sync Pre-Checks and Async Scoring)"]
    Wallet["wallet (Accounts and Row Locks)"]
    Notification["notification (User Alerts)"]
    Auth["auth (Identity, JWT, RBAC)"]
    Ledger["ledger (Double-Entry Journal)"]
    Messaging["messaging (Outbox and Kafka)"]
    Audit["audit (Immutable Audit Trail)"]
    Common["common (Shared Primitives and Contracts)"]

    Transfer --> Auth
    Transfer --> Wallet
    Transfer --> Ledger
    Transfer --> Fraud
    Transfer --> Messaging
    Transfer --> Audit
    Transfer --> Common

    Fraud --> Wallet
    Fraud --> Messaging
    Fraud --> Audit
    Fraud --> Common

    Wallet --> Auth
    Wallet --> Messaging
    Wallet --> Audit
    Wallet --> Common

    Notification --> Auth
    Notification --> Messaging
    Notification --> Audit
    Notification --> Common

    Auth --> Messaging
    Auth --> Audit
    Auth --> Common

    Ledger --> Common
    Messaging --> Common
    Audit --> Messaging
    Audit --> Common
```

The dependency graph is a strict Directed Acyclic Graph (DAG) with zero circular dependencies. Asynchronous consumers in `fraud`, `notification`, and `audit` subscribe to domain events published through Kafka via `messaging` rather than calling back into `transfer`.

### 7.2 Fraud Enforcement Semantics and Compensating Reversals

A critical boundary exists between synchronous pre-transfer evaluation and asynchronous post-transfer monitoring:

- **Synchronous Fraud Checks (Preventative):** Executed inside the transfer critical path before the PostgreSQL transaction commits. If synchronous rules (such as frozen wallet checks, blocklists, or hard transaction limits) return `REJECTED`, the transfer is aborted prior to ledger posting and no money moves.
- **Asynchronous Fraud Monitoring (Detective and Mitigating):** Executed after the transfer has already committed in PostgreSQL and been published to Kafka via the transactional outbox. Asynchronous fraud evaluation **cannot retroactively reject or mutate a completed transfer**. When post-commit risk scoring detects suspicious activity (`REVIEW` or `REJECTED`), it emits compliance alerts, creates audit records, and may automatically freeze the affected wallet to block future transfers. If a completed payment must be reversed, a **separate compensating transaction** (such as a refund or administrative reversal workflow, exact automated vs. manual approval rules: TBD) must be executed through `transfer` and `ledger`.

### 7.3 Module Specifications

#### 7.3.1 `auth`

- **Responsibilities:**
  - User registration, credential hashing, and login verification.
  - Stateless JWT issuance, validation, and Spring Security filter integration.
  - Role-based access control (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`) and JWT revocation tracking.
- **Owned Data:**
  - PostgreSQL: `users`, `refresh_token_families` (Proposed), `refresh_tokens`, `revoked_tokens` (Proposed, TBD), user credentials, and role assignments (durable revocation state: `users.tokens_valid_after`, `refresh_token_families.revoked_at`, rotation and expiry policy: TBD).
  - Redis: read-through/write-through cache of access-token revocation state (`jti`, `sid`, `user_revoked_before`) and auth rate-limiting counters (key TTL strategy: TBD).
- **Exposed Interfaces:**
  - REST API: authentication and user identity endpoints (exact paths and refresh token strategy: TBD).
  - Internal Service Interface: `UserIdentityService` (lookup user existence, role claims, and notification contact metadata for authorized callers).
  - Domain Events: user lifecycle events (e.g., registration, credential or lock changes; event schemas: TBD).
- **Dependencies:** `common`, `audit`, `messaging`.
- **Business Invariants:**
  - Passwords must never be stored in plaintext.
  - Inactive or locked user accounts cannot obtain valid access tokens.
  - Every authentication failure spike, privilege change, and token revocation is recorded via `audit`.

#### 7.3.2 `wallet`

- **Responsibilities:**
  - Wallet provisioning and lifecycle state transitions (`ACTIVE`, `FROZEN`, `CLOSED`).
  - Maintaining the materialized `wallets.balance` projection and serving low-latency balance queries backed by PostgreSQL.
  - Acquiring PostgreSQL row-level pessimistic locks (`SELECT ... FOR UPDATE`) in canonical wallet ID order during balance-mutating operations.
- **Owned Data:**
  - PostgreSQL: `wallets` table holding ownership (`user_id`), currency, status, and materialized balance projection (exact precision/currency constraints: TBD).
- **Exposed Interfaces:**
  - REST API: wallet creation, wallet metadata retrieval, balance enquiry, and administrative freeze/unfreeze endpoints.
  - Internal Service Interface: `WalletService` (validate ownership/status, lock wallets deterministically, and apply credit/debit projection updates inside caller-managed transactions).
  - Domain Events: wallet lifecycle events (e.g., `wallet.created`, `wallet.frozen`, `wallet.unfrozen`).
- **Dependencies:** `common`, `auth`, `messaging`, `audit`.
- **Business Invariants:**
  - `wallets.balance` is a materialized, transactionally synchronized balance projection for concurrency control and fast reads, while `ledger_entries` (owned by `ledger`) remains the authoritative accounting record of money movement.
  - Every `wallets.balance` mutation must occur in the same PostgreSQL ACID transaction as the corresponding double-entry `ledger_entries` posting; periodic reconciliation verifies `wallets.balance == SUM(signed ledger_entries)`.
  - A wallet balance must never become negative (`balance >= 0`).
  - `FROZEN` and `CLOSED` wallets cannot initiate outbound transfers; `CLOSED` wallets cannot receive credits (inbound credits to `FROZEN` wallets: TBD).
  - Row locks across multiple wallets must be acquired in ascending canonical ID order (`min(id)` then `max(id)`) to reduce deadlock risk.

#### 7.3.3 `transfer`

- **Responsibilities:**
  - Orchestrating peer-to-peer wallet-to-wallet transfers (without platform fees in the initial scope).
  - Orchestrating full and partial refunds as compensating transactions linked to an original completed transfer.
  - Enforcing client-supplied `Idempotency-Key` reservation, canonical request hash validation, and execution state persistence.
  - Coordinating synchronous fraud pre-checks, deterministic wallet locking, atomic `wallets.balance` projection updates, authoritative double-entry `ledger` posting, audit logging, and outbox event insertion in a single PostgreSQL ACID transaction.
- **Owned Data:**
  - PostgreSQL: `payment_transfers`, `refunds` (or unified transfer/compensating transaction records: TBD), and `idempotency_keys` (retention period: TBD).
- **Exposed Interfaces:**
  - REST API: initiate transfer, initiate full/partial refund, and query transfer/refund status and transaction history.
  - Internal Service Interface: `TransferService` / `RefundService` (exact method signatures: TBD).
  - Domain Events: `transfer.completed`, `transfer.failed`, `refund.processed` (exact topic and payload schema: TBD).
- **Dependencies:** `common`, `auth`, `wallet`, `ledger`, `fraud`, `messaging`, `audit`.
- **Business Invariants:**
  - Self-transfers (same source and destination wallet) are rejected.
  - Transfer amounts must be strictly positive (`amount > 0`) and within configured limits (limits: TBD).
  - Duplicate requests with the same `Idempotency-Key` and matching `request_hash` return the original persisted outcome without double-charging; reusing a key with a mismatched `request_hash` is rejected.
  - Cumulative refunded amount for a transfer must never exceed the original transfer amount.
  - Completed transfers in `payment_transfers` are preserved; reversals occur strictly as new compensating transactions.

#### 7.3.4 `ledger`

- **Responsibilities:**
  - Managing `ledger_accounts` (mapping user wallets and system/clearing accounts to double-entry accounting entities).
  - Recording immutable, balanced double-entry accounting transactions (`DEBIT` and `CREDIT` legs) for transfers, refunds, and simulated initial funding (funding mechanism: TBD).
  - Serving as the authoritative financial ledger for statement queries and balance reconciliation against `wallets.balance` projections.
- **Owned Data:**
  - PostgreSQL: `ledger_accounts`, `ledger_transactions`, and `ledger_entries` (append-only journal tables).
- **Exposed Interfaces:**
  - Internal Service Interface: `LedgerService` (provision ledger accounts, record balanced multi-leg transactions inside an active ACID transaction, query ledger entries by transaction or account, and run reconciliation checks against wallet projections).
  - REST API: read-only ledger/audit statement endpoints for authorized roles (scope and exposure: TBD).
- **Dependencies:** `common`.
- **Business Invariants:**
  - `ledger_entries` is the authoritative accounting source of truth; `wallets.balance` projections must reconcile to the net sum of posted `ledger_entries`.
  - Every ledger transaction must contain at least two entries (`DEBIT` and `CREDIT`) whose signed values sum to exactly `0` per currency.
  - Ledger rows are strictly append-only (`UPDATE` and `DELETE` operations are prohibited).
  - Every compensating refund transaction must explicitly reference the original `ledger_transaction_id`.

#### 7.3.5 `fraud`

- **Responsibilities:**
  - Executing fast synchronous pre-transfer checks (blocklists, hard caps, wallet restriction checks) capable of blocking a transfer prior to commit (`REJECTED`).
  - Consuming committed transfer events from Kafka to perform asynchronous sliding-window velocity scoring in Redis and behavioral risk evaluation.
  - Producing standardized fraud decisions (`APPROVED`, `REVIEW`, `REJECTED`), creating compliance alerts, and triggering automated wallet freezes for severe post-commit findings.
- **Owned Data:**
  - PostgreSQL: `fraud_assessments` (Proposed, TBD), `fraud_alerts` (Proposed, TBD), and rule configuration metadata (schema details: TBD).
  - Redis: sliding-window velocity counters (transfers per minute/hour, rolling daily volume; exact windows and thresholds: TBD).
- **Exposed Interfaces:**
  - Internal Service Interface: `FraudPreCheckService` (synchronous pre-transfer evaluation returning `APPROVED` or `REJECTED`).
  - Kafka Consumer: consumes transfer events for asynchronous risk scoring.
  - REST API: compliance review queue and analyst decision endpoints (`REVIEW` resolution workflow: TBD).
  - Domain Events: `fraud.flagged`, `fraud.decision.recorded`.
- **Dependencies:** `common`, `wallet`, `messaging`, `audit`.
- **Business Invariants:**
  - Standardized fraud decisions are strictly `APPROVED`, `REVIEW`, and `REJECTED`.
  - Synchronous `REJECTED` decisions prevent transfer execution before any PostgreSQL ledger mutation occurs.
  - Asynchronous fraud monitoring cannot retroactively reject or alter an already committed transfer; reversing a completed payment requires triggering a separate compensating transaction, while `fraud` may freeze the wallet to stop subsequent transfers.
  - Redis unavailability must fall back safely according to configured fail-open or fail-closed policy (fallback policy: TBD) without corrupting PostgreSQL financial state.

#### 7.3.6 `messaging`

- **Responsibilities:**
  - Implementing the PostgreSQL transactional outbox pattern (`outbox_events`) so domain events commit atomically with business state changes.
  - Relaying unpublished outbox records to Apache Kafka with retry handling.
  - Providing persistent consumer deduplication primitives (`processed_events` / consumer-group deduplication table) so Kafka consumers handle at-least-once redeliveries safely across restarts.
  - Providing shared Kafka producer/consumer configuration, serialization, and Dead Letter Queue (DLQ) handling primitives (relay mechanism polling vs. CDC and DLQ topology: TBD).
- **Owned Data:**
  - PostgreSQL: `outbox_events` table (event ID, aggregate type/ID, event type, payload, publication status, timestamps) and `processed_events` deduplication table keyed by `(event_id, consumer_group)` (retention window: TBD).
- **Exposed Interfaces:**
  - Internal Service Interface: `OutboxEventPublisher` (persist domain events inside the caller's active PostgreSQL transaction) and `EventDeduplicationService` (check/record `event_id` within consumer transactions).
  - Infrastructure Abstractions: typed event envelope and Kafka listener/error-handler conventions.
- **Dependencies:** `common`.
- **Business Invariants:**
  - Domain events must never be published directly to Kafka inside a database transaction prior to commit (no dual-write).
  - Outbox relays provide at-least-once delivery semantics; downstream consumers must use persistent deduplication committed atomically with consumer state updates.
  - Published outbox and deduplication records are retained or archived according to operational retention policy (retention window: TBD).

#### 7.3.7 `notification`

- **Responsibilities:**
  - Subscribing to Kafka domain events (`transfer.completed`, `refund.processed`, `fraud.flagged`, `wallet.frozen`) to send user-facing transaction and security notifications.
  - Tracking notification delivery status and enforcing persistent recipient- and channel-specific deduplication in PostgreSQL so multi-recipient events (e.g., sender and receiver alerts for one transfer) are tracked independently without cross-recipient collisions.
- **Owned Data:**
  - PostgreSQL: `notifications` / delivery log table (Proposed, TBD) with unique `(event_id, recipient_user_id, notification_type, channel)` constraint alongside `processed_events` consumer deduplication tracking (notification channels such as email, SMS, or webhook and provider selection: TBD).
- **Exposed Interfaces:**
  - Kafka Consumers: event handlers for payment, refund, wallet, and fraud alert topics.
  - REST API: optional in-app notification inbox endpoints (TBD).
- **Dependencies:** `common`, `auth`, `messaging`, `audit`.
- **Business Invariants:**
  - Notification delivery failures must never roll back or block synchronous transfer or refund processing.
  - **Notification Provider Idempotency Limitations:** Persistent consumer deduplication in PostgreSQL prevents re-dispatching already recorded notifications, but external email/SMS/push providers may not support idempotency keys or may time out after accepting a payload. Under crash/retry windows between an external HTTP call and the local database status commit, duplicate external notifications can still occur (use of provider-level idempotency keys where supported and exact retry policy: TBD).

#### 7.3.8 `audit`

- **Responsibilities:**
  - Capturing an immutable, structured audit log of security events, administrative actions, wallet freeze/unfreeze decisions, fraud analyst reviews, and financial operations.
  - Supporting both synchronous audit writes inside critical workflows and asynchronous audit ingestion from Kafka events.
- **Owned Data:**
  - PostgreSQL: `audit_logs` append-only table (actor ID, role, action, target entity, correlation ID, timestamp, metadata; retention and archival policy: TBD).
- **Exposed Interfaces:**
  - Internal Service Interface: `AuditService` (record structured audit events synchronously or within an active transaction).
  - Kafka Consumer: captures asynchronous domain events for unified audit trail coverage.
  - REST API: read-only audit log query endpoints for `ADMIN` and `COMPLIANCE_ANALYST` roles (filtering/pagination spec: TBD).
- **Dependencies:** `common`, `messaging`.
- **Business Invariants:**
  - Audit log entries are strictly immutable (no updates or deletions).
  - Sensitive secrets (raw passwords, JWT strings, private keys) must never be written to audit payloads.

#### 7.3.9 `common`

- **Responsibilities:**
  - Providing cross-cutting, domain-neutral primitives shared across all modules: base domain exceptions, standardized API error responses, currency/money value types, correlation ID helpers, and clock abstractions for deterministic testing.
- **Owned Data:**
  - None (owns no PostgreSQL tables or Redis keys).
- **Exposed Interfaces:**
  - Shared Java utility types, value objects, and base exception/error contracts (`Money`, `ClockProvider`, `ErrorResponse`, event envelope base types; exact package structure: TBD).
- **Dependencies:** None (leaf module with zero dependencies on any other `com.payguard.*` domain module).
- **Business Invariants:**
  - Must remain strictly free of business workflow logic, persistence entities, and repositories.
  - Monetary amounts must use exact decimal representation (`BigDecimal` with explicit scale/rounding rules; supported currencies: TBD) and never floating-point types.

### 7.4 Summary Matrix

| Module | Owned Data | Key Exposed Interfaces | Direct Dependencies |
| :--- | :--- | :--- | :--- |
| `auth` | `users`, `refresh_token_families` (Proposed), `refresh_tokens`, `revoked_tokens` (Proposed) (PG); revocation cache (Redis) | Auth REST API, `UserIdentityService` | `common`, `audit`, `messaging` |
| `wallet` | `wallets` (PG, materialized balance projection) | Wallet REST API, `WalletService` | `common`, `auth`, `messaging`, `audit` |
| `transfer` | `payment_transfers`, `refunds` (Proposed, TBD), `idempotency_keys` (PG) | Transfer/Refund REST API, `TransferService` | `common`, `auth`, `wallet`, `ledger`, `fraud`, `messaging`, `audit` |
| `ledger` | `ledger_accounts`, `ledger_transactions`, `ledger_entries` (PG, authoritative) | `LedgerService`, read-only ledger API (TBD) | `common` |
| `fraud` | `fraud_assessments` (Proposed), `fraud_alerts` (Proposed) (PG); velocity windows (Redis) | `FraudPreCheckService`, Kafka consumer, Compliance API (TBD) | `common`, `wallet`, `messaging`, `audit` |
| `messaging` | `outbox_events`, `processed_events` (PG) | `OutboxEventPublisher`, `EventDeduplicationService` | `common` |
| `notification` | `notifications` (Proposed, TBD) (PG) | Kafka consumers, Inbox API (TBD) | `common`, `auth`, `messaging`, `audit` |
| `audit` | `audit_logs` (PG) | `AuditService`, Kafka consumer, Audit query API | `common`, `messaging` |
| `common` | None | Shared value objects, exceptions, error contracts | None |

## 8. Payment Transaction Sequence Design

This section specifies the end-to-end execution flow for wallet-to-wallet transfers (without platform fees in the initial scope). All authoritative financial state mutations execute inside PostgreSQL ACID transactions, and **no external network calls (including Kafka publication, external notification APIs, or Redis I/O) are performed while holding PostgreSQL financial row locks**.

### 8.1 Proposed Transfer REST API Contract

**Endpoint:** `POST /api/v1/transfers` (exact API versioning and route prefixes: TBD)

**Required Request Headers:**

- `Authorization: Bearer <jwt>`
- `Idempotency-Key: <client-generated-uuid>`
- `Content-Type: application/json`

**Proposed Request Payload:**

```json
{
  "sourceWalletId": "wlt_01J9A7X2K9...",
  "destinationWalletId": "wlt_01J9B3M8Q4...",
  "amount": "150.00",
  "currency": "USD",
  "description": "Invoice settlement"
}
```

**Proposed Success Response (`201 Created` on initial execution; `200 OK` or `201 Created` on idempotent replay: TBD):**

```json
{
  "transferId": "txn_01J9C4P5R8...",
  "status": "COMPLETED",
  "sourceWalletId": "wlt_01J9A7X2K9...",
  "destinationWalletId": "wlt_01J9B3M8Q4...",
  "amount": "150.00",
  "currency": "USD",
  "idempotencyKey": "550e8400-e29b-41d4-a716-446655440000",
  "createdAt": "2026-12-10T20:45:00Z"
}
```

**Proposed Error Response Structure (exact error code taxonomy: TBD):**

```json
{
  "timestamp": "2026-12-10T20:45:00Z",
  "status": 422,
  "errorCode": "INSUFFICIENT_FUNDS",
  "message": "Source wallet balance is insufficient for the requested transfer amount.",
  "correlationId": "corr_01J9C4P600...",
  "path": "/api/v1/transfers"
}
```

### 8.2 Step-by-Step Transaction Execution Pipeline

1. **JWT Authentication & Authorization (`auth` / Spring Security):**
   - Validate JWT signature, issuer, expiration, and required `USER` role.
   - Check the Redis token revocation denylist before reaching business logic (Redis outage fallback policy: TBD).
2. **API Rate Limiting (`Redis`):**
   - Enforce per-user request limits in Redis (provisional target: 100 requests per minute). Requests exceeding the quota fail fast with `429 Too Many Requests` before touching PostgreSQL.
   - Any optional synchronous Redis velocity pre-reads must also occur here, prior to acquiring PostgreSQL financial row locks.
3. **Request Validation & Canonical Hashing (`transfer`):**
   - Validate payload syntax (`sourceWalletId != destinationWalletId`, `amount > 0`, supported currency format; exact currency list and scale rules: TBD).
   - Compute a deterministic SHA-256 `request_hash` over the normalized request payload and authenticated `userId`.
4. **PostgreSQL Idempotency Key Reservation (`transfer`):**
   - Two PostgreSQL reservation patterns exist; the active choice is documented below with its exact concurrency semantics (final choice between single-transaction reservation vs. two-phase `REQUIRES_NEW` reservation: TBD):
     - **Option A (Two-Phase `REQUIRES_NEW` Reservation, Recommended for Immediate `409` on In-Flight Duplicates):** A short independent transaction (`REQUIRES_NEW`) executes `INSERT INTO idempotency_keys (idempotency_key, user_id, request_hash, status) VALUES (..., 'IN_PROGRESS') ON CONFLICT DO NOTHING`. Because it commits immediately, any concurrent duplicate request immediately observes `status = IN_PROGRESS` and fails fast with `409 Conflict` without blocking on DB locks (stale `IN_PROGRESS` expiry/reclaim timeout: TBD).
     - **Option B (Single-Transaction Reservation):** The `INSERT ... ON CONFLICT DO NOTHING` executes inside the main transfer ACID transaction. Under PostgreSQL `READ COMMITTED`, a concurrent duplicate request blocks on the unique index until the first transaction commits or rolls back; on commit it reads `status = COMPLETED` and returns the cached response, and on rollback it proceeds to reserve the key itself.
   - Regardless of option, if an existing row is found:
     - Mismatched `request_hash` -> reject (`422 Unprocessable Entity` or `409 Conflict`, exact code: TBD).
     - `status = COMPLETED` -> immediately return the stored serialized response snapshot without locking wallets or posting ledger entries.
     - `status = IN_PROGRESS` -> reject with `409 Conflict`.
     - `status = FAILED` (recorded only for deterministic business rejections if two-phase reservation persists terminal failures) -> replay stored deterministic failure or allow retry according to failure-class policy (TBD).
5. **Deterministic Wallet Row Locking (`wallet`):**
   - Inside the single PostgreSQL ACID transaction, acquire pessimistic row-level locks (`SELECT ... FOR UPDATE`) on both wallets in ascending canonical wallet ID order (`min(sourceWalletId, destinationWalletId)` first, then `max(...)`) to reduce deadlock risk. Lock wait timeout (`lock_timeout`) is TBD.
6. **Ownership, Status, Currency, and Balance Validation (`wallet`):**
   - Verify both wallets exist.
   - Verify `sourceWallet.userId == authenticatedUserId` (`403 Forbidden` on ownership mismatch).
   - Verify `sourceWallet.status == ACTIVE` and `destinationWallet.status == ACTIVE` (inbound credit rules for `FROZEN` destination wallets: TBD; `CLOSED` wallets always rejected).
   - Verify `sourceWallet.currency == destinationWallet.currency == request.currency` and validate currency-specific decimal scale.
   - Verify `sourceWallet.balance >= request.amount`.
7. **Synchronous Fraud Pre-Checks (`fraud`):**
   - Evaluate synchronous PostgreSQL-backed rules (blocklists, wallet risk restrictions, hard single-transaction caps) without making external network calls while holding row locks.
   - If the fraud decision is `REJECTED`, roll back the financial transaction cleanly (reverting any uncommitted wallet, ledger, transfer, and outbox writes). Persist the rejection `audit_logs` and `fraud_assessments` records in a separate independent transaction (`REQUIRES_NEW`) so the security audit trail survives rollback; if Option A (`REQUIRES_NEW`) idempotency reservation was used, update `idempotency_keys` in that independent failure transaction (or release the reservation if retryable) according to the failed-request idempotency policy (TBD).
8. **Atomic Wallet Projection Update & Double-Entry Ledger Posting (`wallet` + `ledger`):**
   - Update materialized `wallets.balance` projections (`source -= amount`, `destination += amount`).
   - Follow double-entry accounting conventions: user wallet `ledger_accounts` are liability accounts (`CREDIT` normal balance: credits increase wallet balance, debits decrease wallet balance) with unsigned positive `amount > 0` (`NUMERIC(19,4)`) and explicit `entry_type` (`DEBIT` or `CREDIT`).
   - Post one `ledger_transactions` header and two immutable `ledger_entries` rows (`DEBIT` on sender's `ledger_accounts` entry for `amount`, `CREDIT` on receiver's `ledger_accounts` entry for `amount`), enforcing `SUM(DEBIT amounts) == SUM(CREDIT amounts)` per transaction and currency.
9. **Foreign-Key-Ordered Persistence (`transfer` + `ledger` + `audit` + `messaging`):**
   - Insert parent records before dependent child records to satisfy PostgreSQL foreign key constraints:
     1. Ensure parent `payment_transfers` (`status = COMPLETED`) and `ledger_transactions` header are inserted in the order dictated by their foreign key link (`payment_transfers -> ledger_transactions` vs. `ledger_transactions -> payment_transfers` FK direction: TBD).
     2. Insert child `ledger_entries` referencing `ledger_transactions.id` and `ledger_accounts.id`.
     3. Insert `audit_logs` capturing the transfer event and correlation ID.
     4. Update `idempotency_keys` (`status = COMPLETED`, `transfer_id` referencing `payment_transfers.id`, and serialized response snapshot).
     5. Insert `outbox_events` (`transfer.completed`, status `PENDING`).
10. **PostgreSQL Commit & Rollback:**
    - Commit the PostgreSQL transaction, atomically persisting all financial, audit, idempotency, and outbox records and releasing row locks.
    - On any validation, balance, fraud, lock timeout, or persistence error, roll back the entire financial ACID transaction cleanly so zero partial wallet or ledger updates survive. Transient errors (such as lock timeouts) leave no committed financial or `COMPLETED` idempotency state so clients can safely retry; deterministic rejections persist audit logs via `REQUIRES_NEW` without mutating balances or ledger entries.
11. **Post-Commit Asynchronous Fraud Monitoring & Notifications (`messaging` -> `Kafka` -> `fraud` / `notification` / `audit`):**
    - After commit, the outbox relay publishes `transfer.completed` to Kafka. Kafka unavailability never rolls back the committed transfer; the outbox row remains `PENDING` for retry.
    - `fraud` updates Redis sliding-window velocity counters and runs async risk scoring (`APPROVED`, `REVIEW`, `REJECTED`). Post-commit fraud detection **cannot retroactively reject a completed transfer**; it can trigger alerts, freeze affected wallets for future transactions, and initiate or recommend a separate compensating refund/reversal transaction when reversal is required.
    - `notification` applies persistent consumer deduplication (`processed_events`) plus recipient- and channel-specific deduplication (`(event_id, recipient_user_id, notification_type, channel)`) to dispatch independent sender debit and receiver credit notifications (subject to external provider idempotency limitations noted in Section 7.3.7).

### 8.3 Sequence Diagrams

#### 8.3.1 Successful Transfer

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as Spring Security and Rate Limiter
    participant Redis as Redis
    participant Transfer as TransferService
    participant DB as PostgreSQL (Wallets, Ledger, Idempotency, Outbox, Audit)
    participant Relay as Outbox Relay
    participant Kafka as Apache Kafka
    participant Async as Fraud, Notification, Audit Consumers

    Client->>API: POST /api/v1/transfers (JWT, Idempotency-Key)
    API->>API: Validate JWT signature and USER role
    API->>Redis: Check token denylist and user rate limit
    Redis-->>API: Allowed
    API->>Transfer: executeTransfer(request, userId, idempotencyKey)
    Transfer->>Transfer: Validate syntax and compute request_hash

    Transfer->>DB: REQUIRES_NEW TX: INSERT idempotency_keys (IN_PROGRESS) and COMMIT
    DB-->>Transfer: Reserved
    Transfer->>DB: BEGIN FINANCIAL TX
    Transfer->>DB: SELECT wallets FOR UPDATE (ordered min(id), max(id))
    DB-->>Transfer: Locked source and destination wallets
    Transfer->>Transfer: Validate ownership, ACTIVE status, currency, balance >= amount
    Transfer->>Transfer: Run sync fraud rules (no external network calls)
    Transfer->>DB: UPDATE wallets.balance projections
    Transfer->>DB: INSERT parent payment_transfers (COMPLETED) and ledger_transactions
    Transfer->>DB: INSERT child DEBIT/CREDIT ledger_entries (positive amount, SUM DEBIT == SUM CREDIT)
    Transfer->>DB: INSERT audit_logs, UPDATE idempotency_keys (COMPLETED, transfer_id), INSERT outbox_events (PENDING)
    Transfer->>DB: COMMIT TX (release row locks)
    DB-->>Transfer: Committed
    Transfer-->>Client: 201 Created (transferId, COMPLETED)

    Note over Relay,Kafka: Post-commit asynchronous pipeline
    Relay->>DB: Poll PENDING outbox_events
    DB-->>Relay: transfer.completed event
    Relay->>Kafka: Publish transfer.completed
    Kafka-->>Relay: Ack
    Relay->>DB: Mark outbox_events PUBLISHED
    Kafka->>Async: Deliver transfer.completed (persistent processed_events deduplication)
    Async->>Redis: Update fraud velocity windows
    Async->>DB: Persist fraud assessment, recipient-specific notifications, async audit
```

#### 8.3.2 Duplicate Request (Idempotent Replay and Conflicts)

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as Spring Security and Rate Limiter
    participant Transfer as TransferService
    participant DB as PostgreSQL (idempotency_keys)

    Client->>API: POST /api/v1/transfers (Idempotency-Key = K1)
    API->>Transfer: executeTransfer(request, userId, K1)
    Transfer->>Transfer: Compute request_hash(request, userId)
    Transfer->>DB: REQUIRES_NEW TX: INSERT idempotency_keys (K1, userId, request_hash, IN_PROGRESS) ON CONFLICT DO NOTHING
    DB-->>Transfer: 0 rows inserted (key exists)
    Transfer->>DB: SELECT existing idempotency_keys row

    alt Existing request_hash != incoming request_hash
        Transfer-->>Client: 422 Unprocessable Entity or 409 Conflict (payload mismatch, TBD)
    else Existing status == IN_PROGRESS
        Transfer-->>Client: 409 Conflict (concurrent request in flight)
    else Existing status == COMPLETED
        Transfer-->>Client: 200 OK or 201 Created (cached response snapshot, TBD)
    else Existing status == FAILED
        Transfer-->>Client: Replay deterministic failure or allow retry (policy: TBD)
    end
```

#### 8.3.3 Insufficient Funds

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as Spring Security and Rate Limiter
    participant Transfer as TransferService
    participant DB as PostgreSQL

    Client->>API: POST /api/v1/transfers (amount = 500.00)
    API->>Transfer: executeTransfer(request)
    Transfer->>DB: REQUIRES_NEW TX: Reserve idempotency_keys (IN_PROGRESS)
    Transfer->>DB: BEGIN FINANCIAL TX
    Transfer->>DB: SELECT wallets FOR UPDATE (ordered min(id), max(id))
    DB-->>Transfer: sourceWallet.balance = 120.00
    Transfer->>Transfer: Check balance >= amount (120.00 < 500.00)
    Transfer->>DB: ROLLBACK FINANCIAL TX (no wallet or ledger mutation, locks released)
    Transfer->>DB: REQUIRES_NEW TX: INSERT audit_logs and update/release idempotency_keys (FAILED policy: TBD)
    Transfer-->>Client: 422 Unprocessable Entity (INSUFFICIENT_FUNDS)
```

#### 8.3.4 Synchronous Fraud Rejection

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as Spring Security and Rate Limiter
    participant Transfer as TransferService
    participant Fraud as FraudPreCheckService
    participant DB as PostgreSQL

    Client->>API: POST /api/v1/transfers
    API->>Transfer: executeTransfer(request)
    Transfer->>DB: REQUIRES_NEW TX: Reserve idempotency_keys (IN_PROGRESS)
    Transfer->>DB: BEGIN FINANCIAL TX
    Transfer->>DB: SELECT wallets FOR UPDATE (ordered min(id), max(id))
    DB-->>Transfer: Locked wallets
    Transfer->>Transfer: Validate ownership, status, currency, balance
    Transfer->>Fraud: evaluateSync(transferContext)
    Fraud-->>Transfer: Decision = REJECTED (sync rule triggered)
    Transfer->>DB: ROLLBACK FINANCIAL TX (zero ledger entries posted, locks released)
    Transfer->>DB: REQUIRES_NEW TX: INSERT audit_logs, fraud_assessments (REJECTED), update idempotency_keys (FAILED, TBD)
    Transfer-->>Client: 403 Forbidden or 422 Unprocessable Entity (FRAUD_REJECTED, TBD)
```

#### 8.3.5 Concurrent Bidirectional Transfers (Deterministic Lock Ordering)

```mermaid
sequenceDiagram
    autonumber
    participant Tx1 as Transfer 1 (Wallet A -> Wallet B)
    participant Tx2 as Transfer 2 (Wallet B -> Wallet A)
    participant DB as PostgreSQL Row Locks (A < B)

    Note over Tx1,Tx2: Canonical order requires locking Wallet A before Wallet B
    Tx1->>DB: BEGIN TX1 and SELECT Wallet A FOR UPDATE
    DB-->>Tx1: Acquired Lock(A)
    Tx2->>DB: BEGIN TX2 and SELECT Wallet A FOR UPDATE
    Note over Tx2,DB: TX2 waits for Lock(A) instead of locking B first
    Tx1->>DB: SELECT Wallet B FOR UPDATE
    DB-->>Tx1: Acquired Lock(B)
    Tx1->>DB: Update balances, post ledger_entries, COMMIT TX1
    DB-->>Tx1: Committed (Lock(A) and Lock(B) released)
    DB-->>Tx2: Acquired Lock(A)
    Tx2->>DB: SELECT Wallet B FOR UPDATE
    DB-->>Tx2: Acquired Lock(B)
    Tx2->>DB: Re-read fresh balances, validate, post ledger_entries, COMMIT TX2
```

#### 8.3.6 Kafka Publication Failure (Outbox Resilience)

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Transfer as TransferService
    participant DB as PostgreSQL
    participant Relay as Outbox Relay
    participant Kafka as Apache Kafka

    Transfer->>DB: COMMIT TX (payment_transfers, ledger_entries, outbox_events = PENDING)
    DB-->>Transfer: Committed
    Transfer-->>Client: 201 Created (transfer completed in PostgreSQL)

    Relay->>DB: Fetch PENDING outbox_events
    DB-->>Relay: transfer.completed
    Relay->>Kafka: Publish transfer.completed
    Kafka--xRelay: Broker unreachable / timeout
    Note over Relay,DB: Financial transaction stays COMMITTED; outbox row remains PENDING
    Relay->>DB: Increment retry count and schedule backoff (DLQ policy: TBD)
    Relay->>Kafka: Retry publish on subsequent cycle
    Kafka-->>Relay: Ack
    Relay->>DB: Mark outbox_events = PUBLISHED
```

### 8.4 Proposed HTTP Response Codes

Exact status code choices marked `TBD` will be finalized in the planned REST API specification and architecture decision records (`docs/decisions/`).

| HTTP Status | Condition | Notes |
| :--- | :--- | :--- |
| `201 Created` | New transfer successfully executed and committed | Returns `transferId`, `COMPLETED` status, and timestamps. |
| `200 OK` | Idempotent replay of an already `COMPLETED` request | Returning `200 OK` vs. `201 Created` on replay is TBD. |
| `400 Bad Request` | Malformed JSON, missing `Idempotency-Key`, invalid amount/currency, or self-transfer | Fails fast prior to wallet locking. |
| `401 Unauthorized` | Missing, expired, revoked, or invalid JWT | Enforced by Spring Security + Redis denylist. |
| `403 Forbidden` | Authenticated user does not own `sourceWalletId` or lacks required role | Prevents unauthorized debits across user wallets. |
| `404 Not Found` | Source or destination wallet ID does not exist | Exact `404` vs. `400` distinction for destination lookup is TBD. |
| `409 Conflict` | Concurrent duplicate request (`IN_PROGRESS`), lock timeout/contention, or idempotency payload mismatch | Exact `409` vs. `422` split for payload mismatch is TBD. |
| `422 Unprocessable Entity` | Insufficient balance, `FROZEN`/`CLOSED` wallet state, currency mismatch, or synchronous fraud rejection | Exact `422` vs. `403` mapping for `FRAUD_REJECTED` is TBD. |
| `429 Too Many Requests` | Redis API rate limit exceeded | Includes retry guidance headers (header format: TBD). |
| `500 Internal Server Error` | Unexpected unhandled server or persistence error | Financial transaction is rolled back cleanly. |
| `503 Service Unavailable` | PostgreSQL unavailable or fail-closed dependency outage | Redis fail-open vs. fail-closed behavior is TBD. |

## 9. Financial Consistency and Concurrency Control

PostgreSQL is PayGuard's single financial source of truth. **Redis distributed locks are not used for financial correctness or double-spending prevention**, and **external network calls are never performed while holding financial database row locks**.

### 9.1 Planned PostgreSQL Database Inventory

Tables marked **Proposed (TBD)** represent candidate tables whose final split, retention, or inclusion requires schema design sign-off (`docs/database/`).

| Table | Owning Module | Status | Financial / Operational Role |
| :--- | :--- | :--- | :--- |
| `users` | `auth` | Core Planned | Registered user accounts, credential hashes, roles, account status, and `tokens_valid_after` user-wide revocation cutoff. |
| `refresh_token_families` | `auth` | Proposed (TBD) | Dedicated parent session-family rows providing a stable single-row lock target (`FOR UPDATE`) and session revocation state (`revoked_at`). |
| `refresh_tokens` | `auth` | Core Planned | Issued/rotated hashed refresh token records (`token_hash`, `family_id`, `expires_at`, `revoked_at`, `replaced_by_token_id`). |
| `revoked_tokens` | `auth` | Proposed (TBD) | Durable PostgreSQL table for explicit single-token (`jti`) revocations if fine-grained `jti` denylisting beyond session/user cutoffs is required. |
| `wallets` | `wallet` | Core Planned | Wallet ownership, currency, lifecycle status, and materialized `balance` projection (`NUMERIC(19,4)`). |
| `payment_transfers` | `transfer` | Core Planned | Immutable completed transfer records and transfer state history (no platform fees in initial scope). |
| `refunds` | `transfer` | Proposed (TBD) | Full and partial compensating refund records linked to `payment_transfers` (separate table vs. unified transfer table: TBD). |
| `idempotency_keys` | `transfer` | Core Planned | Unique `(user_id, idempotency_key)` reservation, `request_hash`, status, response snapshot, and retention expiry. |
| `ledger_accounts` | `ledger` | Core Planned | Accounting entities (`USER_WALLET`, `SYSTEM_FUNDING`, etc.) mapped to wallets and system accounts. |
| `ledger_transactions` | `ledger` | Core Planned | Double-entry transaction headers linking transfers, refunds, and funding events. |
| `ledger_entries` | `ledger` | Core Planned | Append-only authoritative debit/credit legs (`amount > 0`, `entry_type` in `DEBIT`/`CREDIT`). |
| `fraud_assessments` | `fraud` | Proposed (TBD) | Synchronous and asynchronous fraud risk evaluations (`APPROVED`, `REVIEW`, `REJECTED`) per transfer. |
| `fraud_alerts` | `fraud` | Proposed (TBD) | Actionable compliance alert records raised for `REVIEW` or `REJECTED` post-commit anomalies and analyst workflows. |
| `outbox_events` | `messaging` | Core Planned | Transactional outbox records with processing leases (`status`, `locked_by`, `lease_expires_at`, `retry_count`, `next_attempt_at`). |
| `processed_events` | `messaging` | Core Planned | Persistent consumer-group deduplication log keyed by `(event_id, consumer_group)`. |
| `notifications` | `notification` | Proposed (TBD) | Notification delivery records with recipient- and channel-specific deduplication. |
| `audit_logs` | `audit` | Core Planned | Append-only structured security, administrative, and financial audit trail. |

### 9.2 ACID Properties with Payment Examples

| Property | Payment Guarantee | Concrete PayGuard Example |
| :--- | :--- | :--- |
| **Atomicity** | All writes in a transfer succeed together or revert completely. | Debiting Alice (`-150.00`), crediting Bob (`+150.00`), writing `payment_transfers`, posting both `ledger_entries`, updating `idempotency_keys`, and inserting `outbox_events` commit as one unit; if ledger insertion fails, Alice's wallet is not debited. |
| **Consistency** | Committed state always satisfies schema and domain invariants. | `wallets.balance >= 0`, `SUM(DEBIT amounts) == SUM(CREDIT amounts)` for the transaction, and matching currency codes are enforced before `COMMIT`. |
| **Isolation** | Concurrent transactions do not observe intermediate state or cause lost updates. | Two concurrent transfers from Alice's `100.00` wallet serialize on `SELECT ... FOR UPDATE` so the second transaction sees the post-first-transfer balance (`20.00`), preventing double-spending. |
| **Durability** | Committed financial records survive process crashes and infrastructure outages. | Once PostgreSQL commits via Write-Ahead Logging (WAL), the completed transfer and `outbox_events` row survive an immediate JVM crash or Kafka broker outage. |

### 9.3 PostgreSQL Isolation Levels and Proposed `READ COMMITTED` Strategy

| Isolation Level | Behavior in PostgreSQL | Suitability for PayGuard |
| :--- | :--- | :--- |
| **READ COMMITTED (Proposed)** | Each statement sees data committed before the statement began. Under `SELECT ... FOR UPDATE`, a waiting transaction re-fetches the latest committed row version once the lock holder commits. | **Selected default** paired with explicit `SELECT ... FOR UPDATE` row locking on `wallets` and `payment_transfers`. Avoids broad serialization false positives while guaranteeing fresh post-commit balances for locked rows. |
| **REPEATABLE READ** | Snapshot taken at transaction start; concurrent updates to the same row raise serialization error (`40001`) instead of re-fetching. | Requires full transaction retry loops on every hot-wallet collision rather than deterministic queueing. |
| **SERIALIZABLE** | Predicate locking (`SSI`) detects read-write dependency cycles across ranges (`40001`). | Highest contention/abort rate on hot tables without offering better correctness than explicit row locks on known wallet IDs. |

Because PostgreSQL `READ COMMITTED` re-evaluates locked rows after a blocking lock holder commits, pairing `READ COMMITTED` with `SELECT ... FOR UPDATE` guarantees that waiting transactions always validate `sourceWallet.balance >= amount` against the true latest committed balance.

### 9.4 Race Conditions, Lost Updates, and Double-Spending Scenarios

Without explicit row-level locking, concurrent requests corrupt financial balances:

1. **Lost Update:** Wallet A starts with `100.00`. Tx1 reads `100.00` and computes `100.00 - 30.00 = 70.00`. Concurrently, Tx2 reads `100.00` and computes `100.00 - 40.00 = 60.00`. Tx1 writes `70.00`; Tx2 overwrites with `60.00`. Net debit is `70.00`, but Wallet A lost `30.00` of debit accounting relative to the ledger.
2. **Double-Spending (Time-of-Check to Time-of-Use):** Wallet A has `100.00`. Two concurrent `80.00` transfer requests both read `balance = 100.00`, both pass `100.00 >= 80.00`, and both attempt to debit `80.00`, resulting in `160.00` spent from `100.00` (or violating `balance >= 0`).
3. **Concurrent Bidirectional Deadlock:** Tx1 transfers `A -> B` and locks `A` first, then requests `B`. Simultaneously, Tx2 transfers `B -> A` and locks `B` first, then requests `A`, creating a cyclic wait.

### 9.5 Optimistic vs. Pessimistic Locking

| Criterion | Optimistic Locking (`@Version`) | Pessimistic Locking (`SELECT ... FOR UPDATE`) |
| :--- | :--- | :--- |
| **Mechanism** | Reads row without DB lock; checks `WHERE version = expected` at update time. | Acquires exclusive PostgreSQL row lock on read until `COMMIT` or `ROLLBACK`. |
| **Under High Contention** | Causes frequent `OptimisticLockException` aborts and wasted rollback work on popular/merchant wallets. | Queues competing transactions cleanly in PostgreSQL; each queued transaction runs once on fresh state. |
| **Decision in PayGuard** | Not used as primary balance guard (optional secondary use on low-contention metadata tables: TBD). | **Selected for `wallets` and `payment_transfers` balance/refund mutations** to enforce deterministic serialization. |

### 9.6 `SELECT FOR UPDATE` and JPA `PESSIMISTIC_WRITE`

- In Spring Data JPA / Hibernate, wallet and transfer locking methods use `@Lock(LockModeType.PESSIMISTIC_WRITE)` (or explicit native SQL `SELECT ... FROM wallets WHERE id = :id FOR UPDATE`).
- PostgreSQL holds row-level exclusive locks only for the duration of the enclosing ACID transaction.
- **Lock Timeout:** Configure transaction/query lock wait timeout (`SET LOCAL lock_timeout` or `jakarta.persistence.lock.timeout`; exact millisecond threshold: TBD) so extreme lock contention fails predictably (`SQLSTATE 55P03`) instead of exhausting Tomcat and HikariCP connection pools.
- **Strict Non-Blocking Rule:** Never perform HTTP calls, Kafka synchronous sends, email/SMS dispatches, or Redis network I/O while holding `PESSIMISTIC_WRITE` row locks.

### 9.7 Deterministic Lock Ordering, Deadlock Detection, and Bounded Retries

1. **Deterministic Canonical Lock Ordering:** Whenever locking two wallets (`W1`, `W2`), acquire row locks strictly in ascending canonical ID order (`min(W1, W2)` followed by `max(W1, W2)`). For refunds that lock both the parent `payment_transfers` row and two wallets, always lock in fixed hierarchy order (`payment_transfers` first, then `min(walletId)`, then `max(walletId)`) to prevent cyclic wait graphs across transfers and refunds.
2. **Deadlock Detection:** Even with canonical ordering, unexpected lock patterns across multi-row operations are monitored by PostgreSQL's deadlock detector (`deadlock_timeout`, default 1s), which aborts one victim transaction with `SQLSTATE 40P01`.
3. **Bounded Retries:** Transient concurrency errors (`40P01` deadlock or `55P03` lock timeout, exact retryable SQLSTATE list: TBD) may be retried at the orchestration boundary with **strictly bounded attempts and exponential backoff with jitter** (max retry count and backoff parameters: TBD), and only before any external side effect occurs.

### 9.8 Atomic Idempotency Reservation and Concurrent Insert Behavior

PayGuard prevents duplicate payment execution using a PostgreSQL unique constraint on `idempotency_keys` (proposed: `UNIQUE (user_id, idempotency_key)`).

- **Request Hash Validation:** Before execution, compute SHA-256 `request_hash` over canonicalized request fields (`sourceWalletId`, `destinationWalletId`, `amount`, `currency`, `description`) and `userId`. Reusing an existing `Idempotency-Key` with a different `request_hash` is always rejected.
- **Concurrent Insert Semantics in PostgreSQL (`READ COMMITTED`):**
  - When Request 1 executes `INSERT INTO idempotency_keys (...) ON CONFLICT DO NOTHING` inside a transaction and has **not yet committed**, PostgreSQL places an index lock on the unique key.
  - If Request 2 concurrently executes `INSERT ... ON CONFLICT DO NOTHING` for the same key, PostgreSQL **blocks Request 2 on the unique index** until Request 1 commits or rolls back:
    - With **Option A (Two-Phase `REQUIRES_NEW` Reservation)**, Request 1 commits `status = IN_PROGRESS` immediately in a short `REQUIRES_NEW` transaction. Request 2 unblocks right away, sees `0` inserted rows, reads `status = IN_PROGRESS`, and immediately returns `409 Conflict` without waiting on financial locks (stale `IN_PROGRESS` recovery TTL: TBD).
    - With **Option B (Single-Transaction Reservation)**, Request 2 blocks until the full transfer commits or rolls back, then reads `COMPLETED` (replaying the cached response) or claims the key if Request 1 rolled back.
  - Final selection between Option A and Option B is **TBD**.

### 9.9 Monetary Representation (`BigDecimal` and `NUMERIC(19,4)`)

- **Java Domain & API Types:** Represent all monetary values exclusively with `java.math.BigDecimal`. Floating-point types (`float`, `double`) are strictly forbidden.
- **PostgreSQL Column Type:** Store amounts and balances as `NUMERIC(19,4)` (exact fixed-point decimal supporting up to 15 integer digits and 4 fractional digits).
- **Currency-Specific Scale Validation:** Input amounts are validated against the currency's allowed minor-unit scale (e.g., max 2 decimal places for `USD` or `EUR`, 0 decimal places for `JPY`; exact supported currency registry and rounding mode policy: TBD). Excess precision in API requests is rejected (`400 Bad Request`) rather than silently truncated.

### 9.10 Double-Entry Ledger Accounting Conventions

PayGuard models its chart of accounts using standard double-entry bookkeeping:

| Account Type | Normal Balance | Credit Effect | Debit Effect | Example Usage |
| :--- | :--- | :--- | :--- | :--- |
| `USER_WALLET` (Liability) | `CREDIT` | Increases balance (`+amount`) | Decreases balance (`-amount`) | Customer wallet accounts |
| `SYSTEM_FUNDING` / `OMNIBUS_ASSET` (Asset) | `DEBIT` | Decreases asset (`-amount`) | Increases asset (`+amount`) | Simulated initial wallet funding source (TBD) |
| `CLEARING` / `SUSPENSE` | TBD | TBD | TBD | Operational adjustments if introduced later (TBD) |

- **Storage Convention:** Each `ledger_entries` row stores an unsigned positive `amount > 0` (`NUMERIC(19,4)`) and an explicit `entry_type` (`DEBIT` or `CREDIT`).
- **Zero-Sum Transaction Rule:** For every `ledger_transaction_id` and `currency`, total debits must equal total credits:
  `SUM(amount WHERE entry_type = 'DEBIT') == SUM(amount WHERE entry_type = 'CREDIT')`.
- **Authoritative Wallet Balance Formula:** For any `USER_WALLET` ledger account, its authoritative ledger balance is `SUM(CREDIT amounts) - SUM(DEBIT amounts)`.

### 9.11 Database Constraints and Ledger Balancing Enforcement

PostgreSQL enforces financial integrity at the schema layer in addition to application domain validation:

- **Check Constraints:**
  - `wallets`: `CHECK (balance >= 0)`
  - `payment_transfers`: `CHECK (amount > 0)` and `CHECK (source_wallet_id <> destination_wallet_id)`
  - `ledger_entries`: `CHECK (amount > 0)` and `CHECK (entry_type IN ('DEBIT', 'CREDIT'))`
- **Uniqueness & Referential Integrity:**
  - `UNIQUE (user_id, idempotency_key)` on `idempotency_keys`
  - `UNIQUE (event_id, consumer_group)` on `processed_events`
  - `UNIQUE (event_id, recipient_user_id, notification_type, channel)` on `notifications`
  - Foreign keys linking `ledger_entries -> ledger_transactions`, `ledger_entries -> ledger_accounts`, and `idempotency_keys.transfer_id -> payment_transfers.id`
- **Append-Only & Balancing Enforcement:**
  - `ledger_entries` rows are immutable (`UPDATE` and `DELETE` disallowed by application design and optional database trigger/role permissions: TBD).
  - Double-entry balance equality (`SUM(DEBIT) == SUM(CREDIT)`) is validated in `LedgerService` before flush/commit and can additionally be enforced at commit time via a PostgreSQL `CONSTRAINT TRIGGER ... DEFERRABLE INITIALLY DEFERRED` (inclusion in initial Flyway migrations: TBD).

### 9.12 Concurrent Full and Partial Refund Protection

Refunds are modeled as new compensating transactions referencing a `COMPLETED` `payment_transfers` record, never by mutating or deleting original transfer or ledger rows:

1. **Lock Hierarchy:** Acquire `SELECT ... FOR UPDATE` on the target `payment_transfers` row first, then lock the participating wallets (original receiver as refund debit source, original sender as refund credit destination) in ascending canonical wallet ID order (`min(id)`, `max(id)`).
2. **Cumulative Refund Bound:** Inside the locked transaction, compute `already_refunded = SUM(refund_amount)` across existing completed refunds for that `payment_transfer_id` and enforce `already_refunded + requested_refund <= payment_transfers.amount`. Concurrent partial refunds serialize on the `payment_transfers` row lock so total refunds can never exceed 100% of the original payment.
3. **Refund Funding & Balance Check:** Verify the original recipient's wallet is active and has sufficient balance (`recipientWallet.balance >= requested_refund`); handling of refunds when the recipient has already spent funds is TBD.
4. **Compensating Ledger Posting:** Post a balanced `ledger_transactions` entry (`DEBIT` original recipient, `CREDIT` original sender) referencing the original `ledger_transaction_id`, insert the refund record and `outbox_events` (`refund.processed`), and commit atomically.

### 9.13 Wallet Balance Reconciliation and Discrepancy Handling

Because `wallets.balance` is a materialized projection and `ledger_entries` is the authoritative accounting ledger:

1. **Reconciliation Check:** A scheduled and on-demand reconciliation process computes `ledger_balance = SUM(CREDIT) - SUM(DEBIT)` per `USER_WALLET` account and compares it against `wallets.balance` (reconciliation cadence and incremental checkpointing: TBD).
2. **Discrepancy Handling:** Under normal ACID operation, `wallets.balance == ledger_balance` always holds. If any mismatch is detected:
   - Immediately emit a critical Prometheus alert and write a high-severity `audit_logs` record.
   - Automatically transition the affected wallet to `FROZEN` (automated freeze vs. alert-only threshold: TBD) to halt further balance drift.
   - **Never silently overwrite `wallets.balance` or edit `ledger_entries`.** Resolution requires root-cause investigation and, if warranted, an explicit audited compensating ledger adjustment.

### 9.14 Spring `@Transactional` Boundaries, Propagation, Rollback, and Proxy Limitations

- **Transaction Boundaries:** Place `@Transactional` exclusively on application orchestration service methods (`TransferService`, `RefundService`), never on REST controllers and never spanning external network calls (Kafka, HTTP notifications, Redis I/O).
- **Propagation Rules:**
  - `Propagation.REQUIRED` (default): Used across `transfer`, `wallet`, `ledger`, `messaging` (outbox write), and synchronous `audit` so all financial state commits or rolls back atomically.
  - `Propagation.REQUIRES_NEW`: Reserved strictly for independent persistence that must survive an outer financial rollback, such as persisting synchronous fraud rejection `audit_logs` / `fraud_assessments` or committing two-phase `idempotency_keys` (`IN_PROGRESS` / terminal failure records).
- **Rollback Rules:** Spring defaults to rolling back only on unchecked exceptions (`RuntimeException` and `Error`). All financial service `@Transactional` boundaries should explicitly specify `rollbackFor = Throwable.class` (or use strictly unchecked domain exceptions) so checked exceptions never cause partial commits.
- **Self-Invocation Limitation:** Spring AOP wraps beans in proxies; calling `this.otherMethod()` inside the same class bypasses the proxy and ignores `@Transactional` propagation attributes such as `REQUIRES_NEW`. Independent `REQUIRES_NEW` units (like `AuditService` or `IdempotencyReservationService`) must reside in separate Spring beans injected via constructor injection.

### 9.15 Concurrency Control Diagrams

#### Double-Spending Prevention (`READ COMMITTED` + `SELECT ... FOR UPDATE`)

```mermaid
sequenceDiagram
    autonumber
    participant Tx1 as Transfer 1 (Amount 80.00)
    participant Tx2 as Transfer 2 (Amount 80.00)
    participant DB as PostgreSQL (Wallet A Balance = 100.00)

    Tx1->>DB: BEGIN TX1
    Tx2->>DB: BEGIN TX2
    Tx1->>DB: SELECT Wallet A FOR UPDATE
    DB-->>Tx1: Acquired Lock(A), balance = 100.00
    Tx2->>DB: SELECT Wallet A FOR UPDATE
    Note over Tx2,DB: TX2 blocks waiting for Lock(A)
    Tx1->>DB: Validate 100.00 >= 80.00 -> UPDATE balance = 20.00 + INSERT ledger_entries
    Tx1->>DB: COMMIT TX1 (Lock(A) released)
    DB-->>Tx1: Committed
    Note over Tx2,DB: Under READ COMMITTED, DB re-fetches latest committed row
    DB-->>Tx2: Acquired Lock(A), fresh balance = 20.00
    Tx2->>Tx2: Validate 20.00 >= 80.00 (FAIL)
    Tx2->>DB: ROLLBACK TX2 (zero double-spending)
```

#### Deadlock Prevention (Canonical Wallet Lock Ordering to Reduce Deadlock Risk)

```mermaid
flowchart TB
    subgraph Unordered["Unordered Locking (Deadlock Risk)"]
        direction TB
        U1["Tx1 (A to B) locks Wallet A"] --> U2["Tx1 waits for Wallet B"]
        U3["Tx2 (B to A) locks Wallet B"] --> U4["Tx2 waits for Wallet A"]
        U2 -.->|"Cyclic Wait (40P01 Deadlock)"| U3
        U4 -.->|"Cyclic Wait (40P01 Deadlock)"| U1
    end

    subgraph Ordered["Canonical Lock Ordering (min(id) then max(id))"]
        direction TB
        O1["Both Tx1 (A to B) and Tx2 (B to A) order locks: A then B"]
        O1 --> O2["Tx1 acquires Lock(A) then Lock(B) and commits"]
        O2 --> O3["Tx2 waits on Lock(A), acquires A then B with fresh balances, and commits"]
    end
```

### 9.16 Integration and Concurrency Testing Strategy (Testcontainers)

All concurrency, locking, migration, and messaging guarantees will be verified against real containerized PostgreSQL, Redis, and Kafka instances via **Testcontainers** (never in-memory H2 databases, which do not replicate PostgreSQL MVCC or `SELECT ... FOR UPDATE` semantics):

1. **Double-Spending Burst Test:** Launch `N` concurrent threads (`ExecutorService` + `CountDownLatch`) submitting transfers exceeding a wallet's balance; assert total debited amount `<= initialBalance`, `wallets.balance >= 0`, and zero unbalanced ledger transactions.
2. **Bidirectional Concurrent Transfer Stress Test:** Execute simultaneous `A -> B` and `B -> A` transfers across overlapping wallets; assert zero lost updates, deterministic completion (or bounded retry recovery), and exact `wallets.balance == SUM(CREDIT) - SUM(DEBIT)`.
3. **Concurrent Idempotency Burst Test:** Dispatch parallel requests sharing an identical `Idempotency-Key`; assert at most one `payment_transfers` row and one ledger transaction are created, and verify payload-mismatch rejection.
4. **Concurrent Partial Refund Cap Test:** Fire concurrent partial refunds exceeding the original transfer amount; assert `SUM(refunds) <= payment_transfers.amount` and zero negative balances.
5. **Failure & Rollback Isolation Tests:** Inject a mid-transaction persistence exception (verify full rollback with zero partial ledger rows) and simulate Kafka unavailability at commit time (verify transfer commits in PostgreSQL, `outbox_events` stays `PENDING`, and consumer deduplication handles redelivery once Kafka recovers).
6. **Flyway Migration & Constraint Verification Test:** Boot clean PostgreSQL via Testcontainers, apply all Flyway migrations, and assert negative balances, zero-amount entries, and unbalanced postings are rejected at the database layer.

## 10. Security Architecture

This section defines PayGuard's planned security architecture across **Java 25**, **Spring Boot 4.x**, **Spring Security**, **PostgreSQL**, **Redis**, and **Kafka**. All controls described below are **Planned** design specifications and do not claim regulatory compliance (such as PCI-DSS, SOC 2, ISO 27001, or AML/KYC certification) or production readiness without independent security audits and operational validation.

### 10.1 Security Objectives and Threat Model

PayGuard enforces a clear separation between four distinct concerns so no single layer is overloaded with responsibilities it cannot guarantee:

1. **Authentication (Identity Verification):** Proving who the caller is via credential verification, JWT signature/claim validation, and hashed refresh token rotation (`auth` + Spring Security).
2. **Authorization (Role-Based Access Control):** Verifying whether the authenticated principal's assigned role (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`) permits invoking a given endpoint or operation.
3. **Resource Ownership (Object-Level Authorization):** Verifying that the authenticated caller owns or has legitimate access to the specific target entity (for example, `sourceWallet.userId == authenticatedUserId`) before reading balances or initiating debits.
4. **Financial Correctness (Transactional Integrity):** Guaranteeing balance accuracy, double-spending prevention, idempotency, and balanced double-entry postings strictly in **PostgreSQL** (`ACID`, `SELECT ... FOR UPDATE`, unique constraints, and `ledger_entries`), completely independent of Redis availability or rate-limit state.

**Primary Threat Model:**

| Threat | Attack Vector | Planned Mitigation Layer |
| :--- | :--- | :--- |
| **Credential Stuffing & Brute Force** | High-rate login/registration guesses | Redis atomic Token Bucket rate limiting (per-IP + per-account), progressive lockout, BCrypt/Argon2id hashing |
| **JWT Forgery or Replay** | Tampered tokens, expired tokens, leaked tokens | Signature/issuer/audience/expiry validation, short access TTL, Redis `jti` denylist on revocation |
| **Refresh Token Theft & Replay** | Stolen refresh token reused after rotation | SHA-256 hashed storage in `refresh_tokens`, single-use rotation, reuse detection revoking full token family |
| **Broken Object Level Authorization (BOLA / IDOR)** | User A passing User B's `sourceWalletId` | Service-layer ownership verification (`sourceWallet.userId == principal.userId`) on every wallet/transfer read and write |
| **Privilege Escalation** | `USER` invoking admin freeze or audit APIs | Deny-by-default Spring Security rules, explicit RBAC (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`), immutable `audit_logs` |
| **API Abuse & Resource Exhaustion** | Burst transfer/query floods | Endpoint-specific Redis Lua Token Bucket rate limits with fail-closed protection on sensitive endpoints |
| **SQL Injection & Malformed Payloads** | Crafted strings or negative/over-scaled amounts | Parameterized JPA/SQL queries, Jakarta Validation, `BigDecimal` currency scale validation |
| **Ledger Tampering or Accidental Overwrite** | Application bug or over-privileged DB role mutating `ledger_entries` | Least-privilege PostgreSQL runtime role (no `UPDATE`/`DELETE` on `ledger_entries` or `audit_logs`) |
| **Secret Exposure** | Hardcoded credentials or token leakage in logs | Environment variables / AWS Secrets Manager, structured log masking, sanitized error responses |

### 10.2 Spring Security Architecture and Security Filter Chain

PayGuard uses a **stateless** Spring Security filter chain (`SessionCreationPolicy.STATELESS`) with HTTP sessions disabled:

1. **Correlation & Security Headers Filter:** Attaches a `correlationId` for tracing and sets baseline HTTP security headers (`X-Content-Type-Options`, `Cache-Control: no-store`, `X-Frame-Options: DENY`, HSTS at TLS edge).
2. **CORS Filter:** Applies explicit origin, method, and header allowlists prior to preflight handling.
3. **Pre-Auth Rate Limiting / Brute-Force Filter:** Enforces per-IP rate limits on unauthenticated endpoints (`/api/v1/auth/**`) via Redis Lua scripts before heavy password-hashing work executes.
4. **OAuth2 Resource Server & `JwtDecoder` Validation (`BearerTokenAuthenticationFilter`):** Extracts `Authorization: Bearer <token>`, delegates signature and standard claim validation to Spring Security's `JwtDecoder` and `OAuth2TokenValidator<Jwt>` chain, checks Redis access-token revocation state (`jti`, `sid`, and user-wide `user_revoked_before`), and populates `SecurityContextHolder`.
5. **Post-Auth User Rate Limiting Filter:** Enforces per-authenticated-`userId` Token Bucket limits via Redis Lua scripts on protected endpoints before entering controller/service business logic.
6. **Authorization Filter (`AuthorizationFilter` + Method Security):** Enforces an explicit **deny-by-default** policy ending with `.anyRequest().denyAll()` so only explicitly mapped endpoints are reachable, combined with role requirements (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`) and `@PreAuthorize` defense in depth.
7. **Exception Translation:** Custom `AuthenticationEntryPoint` (`401 Unauthorized`) and `AccessDeniedHandler` (`403 Forbidden`) emit sanitized JSON `ErrorResponse` payloads without stack traces.

### 10.3 User Registration and Password Hashing using BCrypt or Argon2id

- **Registration Validation:** Validate email/username uniqueness, normalize canonical email casing, and enforce password strength requirements (minimum length, complexity/passphrase checks, and optional breached-password checks: `TBD`).
- **Adaptive Password Hashing:** Hash passwords exclusively using **Argon2id** (preferred modern memory-hard KDF; memory, iterations, parallelism parameters: `TBD`) or **BCrypt** (cost factor e.g. 12: `TBD`) via Spring Security's `DelegatingPasswordEncoder` to support seamless future hash upgrades.
- **Verification & Enumeration Defense:** Never store, log, or return plaintext passwords. When an account lookup returns no user during login, execute a **dummy password-hash verification** (`PasswordEncoder.matches(rawPassword, DUMMY_HASH)` with a pre-computed hash matching the active encoder cost) to equalize response timing against existing accounts and return uniform generic failure responses (`401 Unauthorized`).

### 10.4 JWT Access Token Generation and Validation

- **Spring Security OAuth2 Resource Server & `JwtDecoder`:** Access token validation uses Spring Security's OAuth2 Resource Server architecture (`JwtDecoder` paired with `NimbusJwtDecoder` or JWK Set/public key verification, custom `OAuth2TokenValidator<Jwt>` validators, and a `JwtAuthenticationConverter` mapping role claims to Spring Security authorities).
- **Signing Algorithm:** Asymmetric signing (**RS256** or **ES256**) is recommended so verification keys can be separated from the signing key; symmetric **HS256** is acceptable only for single-service MVP if key management is strictly isolated (final algorithm and key rotation schedule: `TBD`).
- **Token Claims:**
  - `sub`: internal `userId`
  - `jti`: unique UUID for single-token revocation tracking
  - `sid`: session / `family_id` identifier for session-level revocation tracking
  - `roles`: assigned role claims (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`)
  - `iss` / `aud`: PayGuard issuer and audience identifiers
  - `iat` / `exp`: issued-at and short expiration timestamp (e.g., 10 to 15 minutes: `TBD`)
- **Validation & Multi-Granularity Revocation (Durable PostgreSQL + Redis Cache):** `JwtDecoder` and custom `OAuth2TokenValidator` beans verify cryptographic signature, `exp`, `iss`, and `aud`. **PostgreSQL stores durable revocation state** so security revocations survive Redis restarts or evictions, while **Redis serves as a fast revocation cache** (caching positive revocations and user revocation cutoffs):
  - **Token-Level (`jti`):** Single access-token logout persists revocation in PostgreSQL (`revoked_tokens`, Proposed/TBD) and populates the Redis cache `jwt:revoked:jti:{jti}` with TTL matching remaining token lifetime.
  - **Session-Level (`sid`):** Session termination or refresh-family reuse detection sets `refresh_token_families.revoked_at` in PostgreSQL and caches `jwt:revoked:sid:{sid}` in Redis.
  - **User-Wide (`user_revoked_before`):** Password reset, role downgrade, account lock, or compromise updates `users.tokens_valid_after` in PostgreSQL and refreshes `jwt:revoked:user:{userId}` in Redis; any JWT with `iat < tokens_valid_after` is rejected.
- **Preventing Stale Active-Token Cache Bypasses & Separate Revocation Failure Policy:** Redis outage or cache-staleness behavior for revocation checks is configured independently of API rate limiting. PayGuard must **not** trust a cached "active" Redis entry to skip durable revocation checks on sensitive endpoints (mutating financial transfers/refunds, auth session/credential endpoints, and `ADMIN`/`COMPLIANCE_ANALYST` endpoints). On sensitive paths, Redis acts only as a fast-reject revocation filter (`if revoked in Redis -> reject 401`) followed by durable PostgreSQL revocation verification (`users.tokens_valid_after`, `refresh_token_families.revoked_at`, `revoked_tokens` if enabled; failing closed with `503` if PostgreSQL is unreachable). Read-only revocation caching vs. DB verification trade-offs remain `TBD`.

### 10.5 Refresh Token Rotation, Hashing, Expiration and Reuse Detection

- **Token Generation & Hashed Persistence:** Refresh tokens are generated using a cryptographically secure random generator (`SecureRandom`, >= 256 bits of entropy). PayGuard **never stores raw refresh tokens in PostgreSQL**; instead, it persists a cryptographic hash (`SHA-256` or `HMAC-SHA-256` `token_hash`) in `refresh_tokens` linked via `family_id` to a dedicated parent **`refresh_token_families`** table (`id`, `user_id`, `created_at`, `expires_at`, `revoked_at`).
- **Single-Use Rotation & Dedicated Token-Family Locking:** Presenting a valid refresh token looks up its `family_id` and acquires a PostgreSQL row-level pessimistic lock on the **dedicated `refresh_token_families` row** (`SELECT ... FROM refresh_token_families WHERE id = ? FOR UPDATE`). Locking the stable parent family row avoids shifting child-row lock sets or phantom races across concurrent rotation attempts, serializing rotation and reuse revocation cleanly within one ACID transaction.
- **Expiration:** Both sliding/rotation lifetime and maximum absolute session lifetime are enforced via `expires_at` (`TBD`).
- **Reuse Detection:** If a caller presents a refresh token whose `revoked_at` is already set (or whose parent `refresh_token_families.revoked_at` is already set):
  1. Treat the event as suspected token theft.
  2. Immediately set `refresh_token_families.revoked_at = NOW()` and revoke active child tokens in PostgreSQL, then update the Redis `jwt:revoked:sid:{family_id}` cache (or trigger user-wide `users.tokens_valid_after` revocation: `TBD`).
  3. Record a high-severity `audit_logs` entry and emit a security alert.
  4. Reject the request with `401 Unauthorized`, forcing full re-authentication.

#### Mermaid Sequence Diagram: User Login

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant RateLimit as Redis Rate Limit and Brute-Force Guard
    participant Auth as AuthController and AuthService
    participant Encoder as BCrypt or Argon2id Encoder
    participant DB as PostgreSQL (users, refresh_token_families, refresh_tokens, audit_logs)
    participant JWT as JwtTokenProvider

    Client->>RateLimit: POST /api/v1/auth/login (email, password)
    RateLimit->>RateLimit: Atomic Lua check (IP + account limits)
    alt Rate limit or lockout exceeded
        RateLimit-->>Client: 429 Too Many Requests or 423 Locked (TBD)
    else Allowed
        RateLimit->>Auth: Forward request
        Auth->>DB: SELECT user by normalized email
        alt User not found
            DB-->>Auth: Empty result
            Auth->>Encoder: matches(rawPassword, DUMMY_HASH) (timing equalization)
            Auth->>RateLimit: Increment failed login counter
            Auth->>DB: INSERT audit_logs (LOGIN_FAILED, masked email)
            Auth-->>Client: 401 Unauthorized (Invalid credentials)
        else User found
            DB-->>Auth: User record (password_hash, status, roles)
            Auth->>Encoder: matches(rawPassword, password_hash)
            alt Password mismatch or inactive user
                Auth->>RateLimit: Increment failed login counter
                Auth->>DB: INSERT audit_logs (LOGIN_FAILED, masked email)
                Auth-->>Client: 401 Unauthorized (Invalid credentials)
            else Valid credentials and ACTIVE user
                Auth->>RateLimit: Reset failed login counter
                Auth->>JWT: Generate short-lived access JWT (sub, jti, sid, roles)
                Auth->>Auth: Generate opaque refresh token and compute token_hash
                Auth->>DB: INSERT refresh_token_families + refresh_tokens (token_hash, family_id, expires_at) + audit_logs (LOGIN_SUCCESS)
                Auth-->>Client: 200 OK (accessToken, refreshToken, expiresIn)
            end
        end
    end
```

#### Mermaid Sequence Diagram: JWT Validation

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Filter as BearerTokenAuthenticationFilter
    participant Decoder as Spring Security JwtDecoder
    participant Validator as OAuth2TokenValidator and RevocationCheck
    participant Redis as Redis (Revocation Cache)
    participant DB as PostgreSQL (Durable Revocation State)
    participant Authz as Spring AuthorizationFilter (Deny-by-Default)
    participant API as Protected Endpoint

    Client->>Filter: Request with Authorization Bearer JWT
    Filter->>Decoder: decode(bearerToken) (signature, exp, iss, aud)
    alt Missing, malformed, invalid signature, or expired
        Decoder-->>Filter: JwtException
        Filter-->>Client: 401 Unauthorized
    else Cryptographically valid Jwt
        Decoder->>Validator: validate(jwt)
        Validator->>Redis: Fast-reject check for jti, sid, and user_revoked_before > iat
        alt Redis shows revoked
            Redis-->>Validator: Revoked = true
            Validator-->>Filter: OAuth2TokenValidatorResult failure
            Filter-->>Client: 401 Unauthorized (Token revoked)
        else Sensitive endpoint OR Redis error/miss (never trust stale active cache on sensitive paths)
            Validator->>DB: Verify durable PostgreSQL revocation (tokens_valid_after, family.revoked_at, revoked_tokens)
            alt PostgreSQL unavailable on fail-closed path
                DB-->>Validator: Unavailable
                Filter-->>Client: 503 Service Unavailable
            else Revoked in PostgreSQL
                DB-->>Validator: Revoked = true
                Filter-->>Client: 401 Unauthorized (Token revoked)
            else Active in PostgreSQL
                DB-->>Validator: Active = true
                Validator-->>Filter: Success (JwtAuthenticationToken)
                Filter->>Authz: Evaluate explicit route rules ending in denyAll()
                Authz->>API: Invoke if role permitted (else 403 Forbidden)
            end
        else Non-sensitive read endpoint and Redis active within policy (TBD)
            Redis-->>Validator: No revocation found
            Validator-->>Filter: Success (JwtAuthenticationToken)
            Filter->>Authz: Evaluate explicit route rules ending in denyAll()
            alt Route unmapped or role not permitted
                Authz-->>Client: 403 Forbidden
            else Role permitted
                Authz->>API: Invoke controller and service layer
            end
        end
    end
```

#### Mermaid Sequence Diagram: Refresh Token Rotation and Reuse Detection

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Auth as AuthService
    participant DB as PostgreSQL (refresh_token_families, refresh_tokens, audit_logs)
    participant Redis as Redis (sid revocation cache)
    participant JWT as JwtTokenProvider

    Client->>Auth: POST /api/v1/auth/refresh (refreshToken)
    Auth->>Auth: Compute SHA-256 token_hash
    Auth->>DB: BEGIN TX and lookup family_id by token_hash
    Auth->>DB: SELECT refresh_token_families WHERE id = ? FOR UPDATE (stable family lock)
    Auth->>DB: SELECT refresh_tokens WHERE token_hash = ?
    DB-->>Auth: Family and token records (family.revoked_at, token.revoked_at, expires_at)

    alt Token not found or expired
        Auth->>DB: ROLLBACK TX
        Auth-->>Client: 401 Unauthorized
    else Token or family already revoked (revoked_at IS NOT NULL)
        Note over Auth,DB: Refresh token reuse detected while holding dedicated family lock
        Auth->>DB: UPDATE refresh_token_families SET revoked_at = NOW() WHERE id = ?
        Auth->>DB: UPDATE refresh_tokens SET revoked_at = NOW() WHERE family_id = ? AND revoked_at IS NULL
        Auth->>DB: INSERT audit_logs (REFRESH_TOKEN_REUSE_DETECTED)
        Auth->>DB: COMMIT TX
        Auth->>Redis: Cache jwt:revoked:sid:{family_id}
        Auth-->>Client: 401 Unauthorized (Session family revoked)
    else Active unrevoked family and token
        Auth->>Auth: Generate new refreshToken and new_token_hash
        Auth->>JWT: Generate new access JWT (sub, jti, sid = family_id)
        Auth->>DB: INSERT new refresh_tokens (same family_id)
        Auth->>DB: UPDATE old refresh_tokens (revoked_at = NOW(), replaced_by = new_id)
        Auth->>DB: INSERT audit_logs (REFRESH_TOKEN_ROTATED)
        Auth->>DB: COMMIT TX
        Auth-->>Client: 200 OK (new accessToken, new refreshToken)
    end
```

### 10.6 Role-Based Access Control with USER, COMPLIANCE_ANALYST and ADMIN roles

PayGuard defines three initial roles (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`) under an explicit **deny-by-default** Spring Security authorization model (`.anyRequest().denyAll()` after explicit route declarations):

- **`USER`:** Standard customer role able to manage their own profile/sessions, create and inspect their own wallets, initiate transfers from wallets they own, and view notifications/history belonging to their own account. A `USER` must never pull funds from another user's wallet.
- **`COMPLIANCE_ANALYST`:** Risk and operations role able to inspect fraud alerts, review flagged transactions (`REVIEW` queue), record compliance review decisions, query audit/ledger views for investigation, and freeze/unfreeze wallets (exact freeze/unfreeze split between `COMPLIANCE_ANALYST` and `ADMIN`: `TBD`).
- **`ADMIN`:** Privileged platform administration role for operational management, user/role administration, wallet freeze/unfreeze oversight, reconciliation triggers, and audit log queries. **Admins must not initiate transfers or move customer funds on behalf of users.**

**Proposed RBAC Permission Matrix:**

| Capability / Endpoint Group | `USER` | `COMPLIANCE_ANALYST` | `ADMIN` | Notes |
| :--- | :--- | :--- | :--- | :--- |
| Register / Login / Refresh / Logout | Public / Authenticated | Public / Authenticated | Public / Authenticated | Explicit public allowlist for register/login/refresh |
| Create Own Wallet | Allow | Deny (TBD) | Deny (TBD) | Customer wallet onboarding |
| View Wallet / Balance | Own Wallets Only | Read (Investigation, TBD) | Read (Oversight, TBD) | Ownership enforced for `USER` |
| Initiate Wallet-to-Wallet Transfer | Own Source Wallet Only | Deny | Deny | Strictly customer-initiated |
| Initiate Full / Partial Refund | Receiver Returning Own Funds Only (TBD) | Allow (Escalated / Dual-Control, TBD) | Allow (Escalated / Dual-Control, TBD) | Sender cannot unilaterally debit receiver wallet |
| View Transfer History | Own Transfers Only | Read (Investigation) | Read (Oversight) | Ownership enforced for `USER` |
| Freeze / Unfreeze Wallet | Deny | Allow (Freeze/Review, TBD) | Allow | Logged to `audit_logs` |
| View Fraud Queue / Decide `REVIEW` | Deny | Allow | Read / Oversight (TBD) | Decisions: `APPROVED`, `REVIEW`, `REJECTED` |
| Query `ledger_entries` / Trigger Reconciliation | Deny | Read Only (TBD) | Read + Trigger Reconciliation | Append-only ledger protection |
| Query `audit_logs` | Deny | Read (Compliance Scope, TBD) | Read Only | Immutable audit records |
| Manage User Roles / System Config | Deny | Deny | Allow | Logged to `audit_logs` |
| Unmapped Routes | Deny | Deny | Deny | Enforced via `.anyRequest().denyAll()` |

### 10.7 Resource-Level Authorization and Wallet Ownership Validation

Passing Spring Security role checks (`USER`) only confirms **function-level authorization**; it does not prove the caller has rights to a specific resource:

- **Wallet Ownership & Prevention of Unauthorized Debits:** Before executing balance reads, transfers, or wallet updates on behalf of a `USER`, the service layer verifies `sourceWallet.userId.equals(authenticatedUserId)`. No `USER` can debit a wallet they do not own.
- **Secure Refund Authorization:** Refunds debit the original recipient's wallet and credit the original sender's wallet. Therefore, an original sender **must never** be allowed to initiate a refund unilaterally (which would cause an unauthorized debit of the recipient's wallet). If customer-initiated refunds are exposed, only the **original recipient** (`destinationWallet.userId == authenticatedUserId`) returning funds from their own wallet is permitted; compliance/admin-initiated reversals require explicit `COMPLIANCE_ANALYST` / `ADMIN` authorization, reason codes, and audit logging (exact approval/dual-control workflow: `TBD`).
- **Transfer & Refund History Check:** A `USER` may read a `payment_transfers` record only if they own the source wallet or destination wallet (`sourceWallet.userId == userId || destinationWallet.userId == userId`).
- **Response Semantics:** Ownership violations return `403 Forbidden` (or `404 Not Found` if hiding resource existence is preferred; final choice: `TBD`) and record an authorization denial event in `audit_logs`.
- **Financial Separation:** Ownership checks occur alongside PostgreSQL row locking inside the transactional boundary so ownership cannot change concurrently mid-transfer.

#### Mermaid Sequence Diagram: Authenticated Payment Execution

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Sec as Security Filter Chain (JWT + RBAC)
    participant RL as Redis Lua Token Bucket
    participant Transfer as TransferService
    participant DB as PostgreSQL (Wallets, Ledger, Transfers, Audit, Outbox)

    Client->>Sec: POST /api/v1/transfers (Bearer JWT, Idempotency-Key)
    Sec->>Sec: Authenticate JWT and check USER role (Authentication + Authorization)
    Sec->>RL: Evaluate userId transfer rate limit via atomic Lua script
    alt Redis limit exceeded or Redis unavailable (fail-closed)
        RL-->>Client: 429 Too Many Requests or 503 Service Unavailable
    else Allowed
        RL->>Transfer: Forward authenticated principal (userId) and payload
        Transfer->>DB: Reserve idempotency_keys and lock wallets FOR UPDATE (min, max)
        Transfer->>Transfer: Verify sourceWallet.userId == userId (Resource Ownership)
        alt Ownership mismatch
            Transfer->>DB: ROLLBACK TX and REQUIRES_NEW audit_logs (OWNERSHIP_DENIED)
            Transfer-->>Client: 403 Forbidden
        else Owned, ACTIVE, sufficient balance, sync fraud APPROVED
            Transfer->>DB: Update wallets.balance, post ledger_entries, payment_transfers, audit_logs, outbox_events
            Transfer->>DB: COMMIT TX (Financial Correctness in PostgreSQL)
            Transfer-->>Client: 201 Created
        end
    end
```

### 10.8 Redis-Based Distributed API Rate Limiting using Token Bucket and Atomic Lua Scripts

- **Token Bucket Design:** Each rate-limit key stores `(tokens, last_refill_timestamp_ms)` in Redis. On every request, a single **atomic Redis Lua script** (`EVALSHA`) computes elapsed refill tokens up to bucket `capacity`, checks whether `tokens >= 1`, decrements `1` if available, updates the key with an expiration TTL, and returns `{allowed, remaining_tokens, retry_after_ms}`.
- **Why Atomic Lua Scripts:** Executing read-calculate-decrement inside one Redis Lua script prevents check-then-act race conditions across horizontally scaled Spring Boot replicas without requiring multi-key transactions or external locks.
- **Separate Redis Failure Policies (Rate Limiting vs. Token Revocation):** PayGuard explicitly separates its Redis outage policy for **rate limiting** from its Redis outage policy for **access-token revocation** (see Section 10.4 for revocation fallback). Do not assume all endpoints fail open:

| Endpoint Category | Limit Key Scope | Provisional Rate Target | Rate-Limiting Redis Failure Policy | Revocation Redis Failure Policy |
| :--- | :--- | :--- | :--- | :--- |
| **Auth Endpoints** (`/auth/login`, `/auth/register`, `/auth/refresh`) | IP address + normalized account | Strict (exact thresholds: TBD) | **Fail-Closed (`503`)** or strict local fallback (TBD) | N/A for login/register; `/logout` and `/refresh` validate via PostgreSQL + fail-closed revocation (TBD) |
| **Mutating Financial Endpoints** (`POST /transfers`, `POST /refunds`) | Authenticated `userId` | Moderate (provisional baseline: 100 req/min overall; transfer cap: TBD) | **Fail-Closed (`503`)** (degraded fallback: TBD) | **PostgreSQL Fallback** (`tokens_valid_after`, family status, `revoked_tokens` if enabled) or **Fail-Closed (`503`)** if DB unreachable |
| **Read-Only User Queries** (wallet balance, history, notifications) | Authenticated `userId` | Higher burst capacity (TBD) | **Fail-Open** with alert/metric emission | PostgreSQL fallback vs. fail-closed vs. short-TTL cache risk acceptance (TBD) |
| **Admin / Compliance Endpoints** | Authenticated `userId` | Moderate (TBD) | **Fail-Closed (`503`)** or strict audit-logged fail-open (TBD) | **PostgreSQL Fallback** + **Fail-Closed (`503`)** if DB unreachable (never skip revocation on privileged operations) |
| **Health / Metrics Probes** (`/actuator/health`, `/actuator/prometheus`) | Exempt (internal network ingress only) | Unthrottled internally | Exempt | Exempt (unauthenticated internal probes) |

### 10.9 Brute-Force Protection and Authentication Rate Limiting

- **Dual-Key Throttling:** Login and refresh attempts are throttled simultaneously by source IP (catching distributed sprays against many accounts) and by target account identifier (catching distributed credential stuffing against one account from many IPs).
- **Failed Attempt Tracking & Lockout:** Consecutive failed logins increment a Redis failure counter (and/or PostgreSQL security counter: `TBD`). Crossing the failure threshold triggers progressive backoff or temporary account lockout (`N` failures and lockout duration: `TBD`) and writes an `audit_logs` event (`ACCOUNT_LOCKED_BRUTE_FORCE`).
- **Refresh Abuse Protection:** High-rate invalid refresh attempts are throttled identically to protect `refresh_tokens` lookup paths.

### 10.10 Input Validation, SQL Injection, XSS, CORS and CSRF Protection

- **Input Validation:** Use Jakarta Bean Validation (`@NotNull`, `@NotBlank`, `@Pattern`, `@DecimalMin`) plus strict domain validation: exact `BigDecimal` positive amounts, currency-specific scale verification, UUID/identifier syntax checks, strict payload size limits, and rejection of unexpected JSON properties (`DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES`: `TBD`).
- **SQL Injection Prevention:** All database queries use Spring Data JPA derived queries, parameterized JPQL, or parameterized native SQL (`:param` bindings). Dynamic string concatenation in SQL is prohibited.
- **XSS Prevention & Frontend Context-Aware Output Encoding:** PayGuard exposes JSON REST APIs (`Content-Type: application/json`), sets `X-Content-Type-Options: nosniff`, and validates/constrains free-text fields (such as transfer `description` length and character policy: `TBD`). Any frontend or admin console consuming PayGuard JSON responses **must apply context-aware output encoding** (HTML body, HTML attribute, URL, and JavaScript context escaping) and avoid unsafe raw HTML sinks (`innerHTML` / `dangerouslySetInnerHTML`) alongside strict Content Security Policy (CSP) headers.
- **CORS Policy:** Configure explicit allowed origins, HTTP methods, and headers via Spring Security `CorsConfigurationSource`. Wildcard origins (`*`) combined with credentials are forbidden; exact frontend origins are `TBD`.
- **CSRF Policy:** Stateless APIs authenticating solely via `Authorization: Bearer <jwt>` headers are not vulnerable to browser cookie auto-submission, allowing Spring Security CSRF tokens to be disabled for header-authenticated endpoints. **Exception:** If refresh tokens are ever delivered via `HttpOnly` browser cookies (token transport choice: `TBD`), `/api/v1/auth/refresh` and `/api/v1/auth/logout` must enforce `SameSite=Strict` (or `Lax`) plus explicit CSRF token / custom-header validation.

### 10.11 HTTPS, TLS and Encryption at Rest

- **Encryption in Transit:** All external client traffic requires HTTPS (**TLS 1.2+**, preferring **TLS 1.3**), terminated at the AWS Application Load Balancer / Kubernetes Ingress with HSTS headers enabled. Service-to-infrastructure connections (Spring Boot to AWS RDS PostgreSQL, ElastiCache Redis, and MSK Kafka) enforce TLS in staging/production (`sslmode=verify-full` for PostgreSQL; internal service-mesh mTLS: `TBD`).
- **Encryption at Rest:** Managed AWS storage uses KMS-backed encryption at rest across RDS PostgreSQL volumes/snapshots, ElastiCache Redis, MSK Kafka brokers, and EKS persistent volumes (`KMS` key rotation policy and column-level encryption/hashing for PII fields: `TBD`).

### 10.12 Secrets Management using Environment Variables and AWS Secrets Manager

- **Zero Secrets in Source Control:** Database credentials, JWT private/signing keys, Redis auth tokens, and Kafka SASL/TLS credentials must never be committed to Git.
- **Local Development:** Injected via environment variables or gitignored local `.env` / Docker Compose configuration.
- **AWS / Kubernetes Environments:** Stored centrally in **AWS Secrets Manager** with automated rotation where supported (such as RDS credentials; exact rotation interval: `TBD`) and mounted/injected into EKS pods via External Secrets Operator or AWS Secrets Store CSI Driver (exact Kubernetes integration mechanism: `TBD`).

### 10.13 PostgreSQL Least-Privilege Access and Ledger Protection

Database roles follow strict separation of duties and PostgreSQL privilege boundaries:

| PostgreSQL Role | Scope | Allowed Privileges | Restricted Privileges |
| :--- | :--- | :--- | :--- |
| **Migration / Owner Role** (`payguard_migrator`, TBD) | Flyway schema migrations only | Owns PayGuard schema and tables; allowed `CREATE` on schema and schema/table `ALTER`/`DROP` during migrations | Not used by runtime application pods |
| **Application Runtime Role** (`payguard_app`, TBD) | Spring Boot application pods | `USAGE` on schema; `SELECT`, `INSERT`, `UPDATE`, `DELETE` on mutable operational tables only; **strictly `SELECT` and `INSERT` only** on `ledger_transactions`, `ledger_entries`, and `audit_logs` | Not table owner and no schema `CREATE` privilege (preventing `DROP`/`ALTER`); `TRUNCATE` table privilege revoked across all tables; **no `UPDATE` or `DELETE` on `ledger_transactions`, `ledger_entries`, or `audit_logs`** |
| **Read-Only Reporting / Audit Role** (TBD) | Compliance/reconciliation read replicas (TBD) | `USAGE` on schema and `SELECT` only | Zero `INSERT`, `UPDATE`, `DELETE`, `TRUNCATE`, or ownership privileges |

Because PostgreSQL restricts `DROP` and `ALTER` to table owners (or superusers), keeping table ownership on `payguard_migrator`, omitting schema `CREATE` from `payguard_app`, revoking the table-level `TRUNCATE` privilege, and granting strictly `SELECT` and `INSERT` on `ledger_transactions`, `ledger_entries`, and `audit_logs` (paired with optional immutability triggers: `TBD`) protects financial and audit history even against application-layer bugs.

### 10.14 Fraud Prevention and Suspicious Transaction Monitoring

Security and fraud controls work together across two stages:

1. **Synchronous Pre-Transfer Gate (`fraud`):** Blocks transfers before commit (`REJECTED`) when hard security/risk rules trigger (frozen wallet, blocklisted account, hard transaction cap) without performing external network calls while holding DB row locks.
2. **Asynchronous Event-Driven Monitoring (`Kafka` + `Redis` + `fraud`):** Consumes `transfer.completed` events via the transactional outbox, updates Redis sliding-window velocity counters, evaluates behavioral anomaly rules (`APPROVED`, `REVIEW`, `REJECTED`), records `fraud_assessments` and `fraud_alerts`, and can automatically freeze compromised or abusive wallets to prevent subsequent transfers. Completed transfers remain preserved; any necessary reversal executes via a separate compensating transaction.

### 10.15 Security Audit Logging and Sensitive Data Masking

- **Immutable Security Audit Trail (`audit_logs`):** Record all security-relevant actions synchronously or asynchronously: login successes/failures, brute-force lockouts, refresh token rotation and reuse detection, RBAC/ownership denials, wallet freeze/unfreeze actions, fraud analyst decisions, and transfers/refunds, tagged with `correlationId`, `actorId`, `actorRole`, `sourceIp` (privacy/retention rules: `TBD`), and timestamp.
- **Sensitive Data Masking:**
  - Application logs (structured JSON) and `audit_logs` payloads must **never** record raw passwords, JWT bearer strings, refresh tokens, cryptographic keys, or full secrets.
  - Mask PII (such as partial email/phone masking in logs; exact masking format: `TBD`) and ensure global exception handlers never leak SQL statements, stack traces, or internal hostnames to API clients.

### 10.16 OWASP API Security Risks and Mitigation Strategies

| OWASP API Risk | PayGuard Attack Surface | Planned Mitigation Strategy |
| :--- | :--- | :--- |
| **API1: Broken Object Level Authorization (BOLA)** | Accessing or debiting another user's `walletId` or reading another user's `transferId` | Explicit service-layer ownership validation (`wallet.userId == principal.userId`) on all wallet, transfer, and notification operations |
| **API2: Broken Authentication** | Weak passwords, brute force, JWT replay, refresh token theft | Argon2id/BCrypt hashing, short-lived JWTs + Redis `jti` denylist, hashed single-use refresh tokens with reuse-detection family revocation, Redis brute-force limits |
| **API3: Broken Object Property Level Authorization** | Mass assignment (client injecting `status`, `balance`, or `role` in JSON) | Dedicated request/response DTOs separate from JPA entities, Jakarta Validation, ignoring/rejecting unknown fields (`TBD`) |
| **API4: Unrestricted Resource Consumption** | Transfer/login floods exhausting DB connections or CPU | Redis atomic Lua Token Bucket rate limiting (fail-closed on auth/transfers), PostgreSQL `lock_timeout`, HikariCP pool bounds, pagination caps |
| **API5: Broken Function Level Authorization** | `USER` calling `ADMIN` or `COMPLIANCE_ANALYST` endpoints | Deny-by-default Spring Security configuration, explicit role checks (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`), negative RBAC tests |
| **API6: Unrestricted Access to Sensitive Business Flows** | Automated rapid-fire transfers or duplicate replay abuse | Mandatory `Idempotency-Key` + `request_hash`, Redis transfer rate limits, sync + async fraud velocity monitoring |
| **API7: Server Side Request Forgery (SSRF)** | User-supplied URLs fetched by backend (e.g., webhooks if added) | Initial scope has no user-provided outbound callback URLs; if webhook notifications are added later, strict URL allowlisting and egress controls (TBD) |
| **API8: Security Misconfiguration** | Exposed Actuator endpoints, permissive CORS, verbose stack traces | Restrict Actuator endpoints internally, explicit CORS allowlist, sanitized `ErrorResponse`, least-privilege DB roles, TLS enforcement |
| **API9: Improper Inventory Management** | Shadow/legacy unauthenticated endpoints | Versioned `/api/v1/**` routing, OpenAPI documentation governance (`TBD`), explicit Spring Security route inventory |
| **API10: Unsafe Consumption of APIs** | External notification provider errors or untrusted responses | Isolate external notification dispatch in async Kafka consumers with timeouts, circuit breaking (`TBD`), and strict response validation |

### 10.17 Security Testing Strategy using JUnit, Mockito and Testcontainers

PayGuard's planned security verification spans unit, integration, and CI/CD stages:

1. **Unit Tests (`JUnit` + `Mockito`):**
   - Verify password encoder behavior (`BCrypt`/`Argon2id`) and generic login error responses.
   - Verify JWT generation, expired/tampered/wrong-issuer rejection, and `jti` denylist rejection.
   - Verify `@PreAuthorize` / security annotation rules, ownership checks, input validation (`BigDecimal` scale, negative amounts, self-transfer), and sensitive-data masking in logs/exceptions.
2. **Integration & Security Tests (`Testcontainers` + Spring `MockMvc` / HTTP Client):**
   - **Auth & Refresh Rotation Tests:** End-to-end login, access token usage, refresh token rotation, and reuse-detection verification confirming entire token family revocation in real PostgreSQL.
   - **RBAC & BOLA Enforcement Tests:** Assert `401` for unauthenticated calls, `403` when `USER` calls `ADMIN`/`COMPLIANCE_ANALYST` endpoints, and `403` when User A attempts to read or debit User B's wallet.
   - **Redis Atomic Rate Limiting & Outage Policy Tests:** Exercise burst requests against real containerized Redis verifying atomic Lua Token Bucket enforcement (`429`), plus simulated Redis outage verifying fail-closed (`503`) behavior on auth/transfer endpoints and fail-open behavior on designated read endpoints.
   - **Brute-Force & SQL Injection Tests:** Verify progressive lockout/throttling under repeated invalid logins, audit log persistence, and immunity to SQL injection payloads.
   - **Database Least-Privilege Tests:** Verify runtime DB role cannot execute `UPDATE` or `DELETE` on `ledger_entries` or `audit_logs`.
3. **CI/CD Security Scanning (Jenkins Pipeline):**
   - Automated dependency vulnerability scanning (OWASP Dependency-Check / Trivy) and container image scanning prior to Kubernetes deployment (exact tooling and severity gates: `TBD`).

## 11. Failure Handling and Recovery

This section specifies PayGuard's planned failure handling, resilience, and recovery architecture. **PostgreSQL remains the financial source of truth**, **Redis never controls financial correctness**, **Kafka failures must never reverse committed payments**, and **no external network calls are performed while holding financial database locks**. All unapproved thresholds, timeouts, retry limits, RTO, and RPO targets remain **TBD**, and no runtime guarantees are claimed as implemented or tested yet.

### 11.1 Failure Handling Objectives

1. **Zero Silent Financial Corruption:** Ensure partial writes never survive crashes or rollbacks and committed payments are never dropped or duplicated.
2. **No Blind Financial Retries:** Never automatically retry an unknown-outcome payment with a fresh `Idempotency-Key`, and never automatically retry deterministic business rejections (`4xx`).
3. **Fault Isolation Between Critical and Secondary Paths:** Prevent Kafka, Redis, or external notification outages from rolling back or corrupting committed PostgreSQL ledger state.
4. **Deterministic Recovery & Replay:** Support safe outbox recovery, consumer deduplication (`processed_events`), deadlock retries, balance reconciliation, and Point-in-Time Recovery (PITR).

### 11.2 Failure Scenario and Recovery Matrix

| Failure Scenario | Impact Scope | Recovery / Mitigation Strategy | Financial Integrity Impact |
| :--- | :--- | :--- | :--- |
| **PostgreSQL Primary Unavailable** | Auth, wallets, transfers, refunds, audit | Fail fast with `503 Service Unavailable`, Kubernetes readiness probe marks pod unready, Multi-AZ RDS failover / PITR | Uncommitted writes roll back; committed state durability depends on RDS replication/WAL config (TBD) |
| **PostgreSQL Deadlock (`40P01`) / Lock Timeout (`55P03`)** | Contended concurrent transfers/refunds | PostgreSQL aborts victim and rolls back; bounded retry with exponential backoff + jitter (`40P01` / configurable `55P03`: TBD) or return `409 Conflict` | Zero double-spending or lost updates |
| **Redis Outage / Timeout** | Rate limiting, revocation cache, velocity cache | Endpoint-specific fail-closed (`503`) vs. fail-open/PG fallback (Section 10.8); durable PG revocation fallback | **None** (Redis does not control balances or locks) |
| **Kafka Broker Unavailable** | Async fraud scoring, notifications, async audit | Financial transaction commits in PostgreSQL; `outbox_events` stays `PENDING` and retries with lease + backoff | **None** (committed payments are never reversed) |
| **Outbox Relay Crash / Multi-Pod Race** | Delayed event publication | Short claim TX + `PROCESSING` lease (`FOR UPDATE SKIP LOCKED`) + lease expiry recovery (`at-least-once`) | **None** |
| **Kafka Consumer Transient Error / Poison Pill** | Delayed or skipped consumer side effect | Bounded consumer retry with exponential backoff + jitter; persistent `processed_events` deduplication; ack offset only after DB commit or confirmed DLT publication | **None** on core transfer ledger |
| **App Crash Before DB Commit** | In-flight HTTP request lost | PostgreSQL rolls back uncommitted writes and releases locks; client retries safely with same `Idempotency-Key` | Zero money moved |
| **App Crash After DB Commit Before HTTP Response** | Client sees connection reset / timeout | Client retries with original `Idempotency-Key` and receives cached `COMPLETED` response; surviving pod claims `outbox_events` lease | Payment durably committed once |
| **External Notification Provider Failure** | Delayed or missed alert | Resilience4j circuit breaker, TimeLimiter, backoff retry, DLT after exhaustion (provider idempotency caveats apply) | **None** |
| **Ledger vs. Wallet Projection Discrepancy** | Detected balance drift | Consistent `REPEATABLE READ` snapshot reconciliation, critical alert, `audit_logs`, freeze wallet, audited projection repair vs. compensating TX (`TBD`) | `ledger_entries` remains authoritative |

### 11.3 PostgreSQL Failure Handling

- **Connection Pool & Timeout Discipline:** Configure HikariCP pool size, connection timeout, and PostgreSQL `statement_timeout` / `lock_timeout` (`TBD`) so slow queries or lock waits fail cleanly instead of hanging worker threads indefinitely.
- **Error Classification (Retryable vs. Non-Retryable):**
  - **Retryable Transient Errors:** PostgreSQL deadlock (`40P01`) and transient serialization/lock acquisition failures (bounded retry policy: `TBD`).
  - **Non-Retryable Errors:** Constraint violations (`23505` unique violation handled via idempotency logic, `23514` check constraint violation such as `balance >= 0`), invalid input, or unrecoverable connection outages (`503 Service Unavailable`).
- **Primary Unavailability:** When PostgreSQL cannot be reached, mutating financial endpoints fail cleanly with `503 Service Unavailable` and readiness probes transition pods out of load-balancer rotation until connectivity recovers.

### 11.4 Redis Failure Handling and Graceful Degradation

- **Financial Independence:** Because PostgreSQL owns wallet balances, row locks, idempotency keys, and ledger entries, a complete Redis outage cannot cause double-spending or unbalanced ledger entries.
- **Graceful Degradation by Capability:**
  - **API Rate Limiting:** Follows the endpoint-specific policy in Section 10.8 (fail-closed `503` on auth, mutating financial, and admin/compliance paths; fail-open with metric alerting on designated read endpoints).
  - **Token Revocation Checks:** Follows the separate durable PostgreSQL + Redis cache policy in Section 10.4 / 10.8 (on Redis error or cache miss, fall back to PostgreSQL `users.tokens_valid_after`, `refresh_token_families.revoked_at`, and `revoked_tokens` if enabled, or fail closed `503` on sensitive endpoints if DB is unreachable: `TBD`).
  - **Fraud Velocity Windows:** If Redis is unreachable during async fraud scoring, consumer retries with backoff or routes to DLT; sync pre-check fallback policy (fail-closed vs. PostgreSQL-only hard rules: `TBD`).

### 11.5 Kafka Broker Failure Handling

- **Commit Isolation:** PayGuard never executes synchronous Kafka sends inside an open financial PostgreSQL transaction or while holding wallet row locks.
- **Producer / Broker Outage:** If Kafka brokers are unreachable, paused, or timing out, already committed transfers in PostgreSQL remain committed and untouched. `outbox_events` rows remain in `PENDING` state until Kafka recovers.
- **Consumer Rebalance & Offset Safety:** Disable auto-commit (`AckMode.MANUAL_IMMEDIATE`: `TBD`). Consumer offsets are acknowledged **only after** either (1) the consumer's PostgreSQL transaction (including domain updates and `processed_events` insert) commits cleanly, or (2) a failed/exhausted record receives **confirmed DLT publication** (blocking on broker ack). If a pod crashes after DB commit or DLT ack but before Kafka offset commit, redelivery is deduplicated via `processed_events`.

### 11.6 Transactional Outbox Retry and Concurrent Publisher Coordination

To prevent holding PostgreSQL locks or transactions open during Kafka network I/O, the outbox publisher uses **short claim transactions, processing leases, lease recovery, bounded retries, and at-least-once publication semantics**:

1. **Short Claim Transaction (No Network Calls Inside DB Locks):** A poller begins a brief PostgreSQL transaction and executes `SELECT ... FROM outbox_events WHERE (status = 'PENDING' AND next_attempt_at <= NOW()) OR (status = 'PROCESSING' AND lease_expires_at < NOW()) ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT :batchSize`. For each claimed row, it generates a fresh unique UUID **`claim_token`**, sets `status = 'PROCESSING'`, `locked_by = :podId`, `claim_token = :claimUuid`, and `lease_expires_at = NOW() + :leaseDuration` (`leaseDuration`: `TBD`), then **commits immediately**, releasing all DB locks before touching Kafka.
2. **External Kafka Publication (Outside Any DB Transaction):** The pod sends each claimed event to Apache Kafka and awaits broker acknowledgment.
3. **Completion or Bounded Backoff Transaction (Claim-Token Lease Fencing):**
   - **On Kafka Ack:** A short PostgreSQL transaction updates `status = 'PUBLISHED'`, clearing `locked_by` / `claim_token` / `lease_expires_at`, strictly fenced with `WHERE id = :id AND status = 'PROCESSING' AND claim_token = :claimUuid`. If `0` rows match (meaning the lease expired and another worker reclaimed the event), the stale worker aborts its update cleanly.
   - **On Kafka Failure (Exponential Backoff with Jitter):** A short PostgreSQL transaction increments `retry_count`, sets `next_attempt_at = NOW() + min(max_backoff, base_delay * 2^retry_count) + random_jitter`, clears `locked_by` / `claim_token` / `lease_expires_at`, and resets `status = 'PENDING'`, strictly fenced with `WHERE id = :id AND status = 'PROCESSING' AND claim_token = :claimUuid` so a slow/stale worker cannot overwrite a newer worker's state after lease expiration.
4. **Lease Recovery & At-Least-Once Semantics:** If a publishing pod crashes mid-flight while holding a lease, any surviving pod reclaims the row once `lease_expires_at < NOW()`. Because a pod could crash after Kafka acks but before marking `PUBLISHED`, outbox delivery is **at-least-once**, and downstream consumers rely on persistent `processed_events` deduplication (per-`aggregate_id` ordering strategy across concurrent pollers: `TBD`).
5. **Bounded Retry Exhaustion:** Once `retry_count` reaches `max_outbox_retries` (`TBD`), mark the row `FAILED` (or `DEAD`), clear the lease, emit a high-severity Prometheus alert, and preserve the payload for operational inspection/replay.

### 11.7 Kafka Consumer Retries, Dead Letter Topics and Event Replay

- **Retryable vs. Non-Retryable Consumer Errors:**
  - **Retryable:** Transient PostgreSQL connection errors, lock timeouts, or temporary external notification `5xx`/timeouts -> retried with **exponential backoff and jitter** (retry count and intervals: `TBD`).
  - **Non-Retryable:** Deserialization failures, corrupt JSON schemas, or missing invariant fields -> **do not retry**; route immediately to the Dead Letter Topic (`<topic>.DLT`).
- **Retry Exhaustion, Confirmed DLT Publication & Offset Ack:** After exhausting configured retries (or on non-retryable errors), publish the message to `<topic>.DLT` with original headers, failure reason, stack summary, and attempt count. **Wait for confirmed DLT broker acknowledgment before acknowledging the main consumer offset** so messages are never dropped between retry exhaustion and DLT write.
- **Safe Event Replay:** Operations can replay resolved DLT messages back to the main topic or reset consumer group offsets safely because consumers record `(event_id, consumer_group)` in PostgreSQL `processed_events` inside the same database transaction as their side effects (and `notifications` enforces recipient- and channel-specific uniqueness; external provider idempotency caveats in Section 7.3.7 still apply).

### 11.8 Resilience4j Circuit Breaker, Retry, TimeLimiter and Bulkhead

Resilience4j protects external and non-authoritative integrations without ever wrapping financial row locks around remote network calls:

- **Circuit Breaker (`CLOSED` -> `OPEN` -> `HALF_OPEN`):**
  - Applied to external notification provider HTTP clients (and optional externalized/non-authoritative adapters: `TBD`).
  - In `CLOSED`, calls flow normally while sliding-window failure rate and slow-call rate are measured.
  - Crossing failure thresholds transitions to `OPEN`, failing fast without exhausting threads.
  - After wait duration (`TBD`), transitions to `HALF_OPEN` allowing limited probe calls; success resets to `CLOSED`, failure returns to `OPEN`.
- **Retry:** Bounded exponential backoff + jitter for safe transient errors (outbox/consumer retries, notification HTTP timeouts where safe, or bounded `40P01` deadlock retries at the pre-commit boundary). Never wrap non-idempotent financial calls in blind retries.
- **TimeLimiter:** Enforces strict upper bounds on asynchronous external calls (notification gateway timeouts, Kafka send ack timeouts: `TBD`).
- **Bulkhead:** Separates thread pools / semaphore limits between critical REST request handling and background outbox/notification/fraud workloads so slow downstream providers cannot starve transfer throughput.

### 11.9 Database Deadlock and Lock Timeout Recovery

- Canonical wallet lock ordering (`min(id)` then `max(id)`) and refund lock hierarchy (`payment_transfers` -> `min(walletId)` -> `max(walletId)`) reduce deadlock risk across concurrent requests.
- If PostgreSQL detects a deadlock (`SQLSTATE 40P01`) or a waiting query exceeds `lock_timeout` (`SQLSTATE 55P03`), the database aborts and rolls back the transaction cleanly.
- The orchestration boundary may apply a **bounded retry with exponential backoff and jitter** for `40P01` (and optionally `55P03`; max attempts and backoff parameters: `TBD`). If retries exhaust, return `409 Conflict` so the client can safely retry with the same `Idempotency-Key`.

#### Mermaid Sequence Diagram: PostgreSQL Deadlock and Bounded Transaction Retry

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Orch as TransferRetryOrchestrator
    participant Tx as TransferService (@Transactional)
    participant DB as PostgreSQL

    Client->>Orch: POST /api/v1/transfers (Idempotency-Key = K1)
    Orch->>Tx: Attempt 1: executeTransfer(K1)
    Tx->>DB: BEGIN TX and acquire row locks
    DB--xTx: SQLSTATE 40P01 (Deadlock detected, TX rolled back)
    Tx-->>Orch: DeadlockLoserDataAccessException (zero writes committed)

    Note over Orch: Bounded retry eligible (Attempt 1 < maxRetries, no external side effects)
    Orch->>Orch: Wait exponential backoff + jitter (TBD)
    Orch->>Tx: Attempt 2: executeTransfer(K1)
    Tx->>DB: BEGIN TX, lock wallets (min, max), update balances, post ledger, outbox
    Tx->>DB: COMMIT TX
    DB-->>Tx: Committed
    Tx-->>Orch: TransferResult (COMPLETED)
    Orch-->>Client: 201 Created
```

### 11.10 Application Crash Recovery and Unknown Transaction Outcomes

#### Scenario A: Application Crash Before Database Commit

1. Pod crashes or loses DB connectivity after acquiring row locks and inserting uncommitted ledger rows, before `COMMIT`.
2. PostgreSQL detects connection termination, automatically aborts the uncommitted transaction, discards all partial balance/ledger/outbox writes, and releases all row locks.
3. If two-phase `IN_PROGRESS` idempotency reservation was committed prior to the financial transaction, stale `IN_PROGRESS` reclaim rules (`TBD`) allow recovery; under single-TX reservation, the key reservation also rolled back.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Pod as App Pod 1
    participant DB as PostgreSQL

    Client->>Pod: POST /api/v1/transfers (Idempotency-Key = K1)
    Pod->>DB: BEGIN TX, SELECT wallets FOR UPDATE, UPDATE balances, INSERT ledger_entries
    Pod--xPod: JVM Crash / OOMKill before COMMIT
    Client--xPod: Connection reset / 502 Bad Gateway
    Note over DB: PostgreSQL detects dead connection, rolls back TX, releases locks
    Note over Client: Client retries with same Idempotency-Key K1 to Pod 2 -> executes cleanly once
```

#### Scenario B: Application Crash After Database Commit Before HTTP Response

1. PostgreSQL commits `payment_transfers`, `ledger_entries`, `idempotency_keys (COMPLETED)`, and `outbox_events (PENDING)`.
2. Pod crashes before serializing or sending the `201 Created` HTTP response. Client observes a network timeout or `502/504` (`unknown outcome`).
3. Client retries with the **exact same `Idempotency-Key`** and payload to a healthy pod. The healthy pod reads `idempotency_keys (COMPLETED)` and returns the original outcome without executing a second debit.
4. Independently, surviving pods' outbox relay picks up `outbox_events (PENDING)` and publishes `transfer.completed` to Kafka.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Pod1 as App Pod 1
    participant DB as PostgreSQL
    participant Pod2 as App Pod 2 (Surviving Replica)
    participant Kafka as Apache Kafka

    Client->>Pod1: POST /api/v1/transfers (Idempotency-Key = K1)
    Pod1->>DB: COMMIT TX (payment_transfers, ledger_entries, idempotency_keys = COMPLETED, outbox = PENDING)
    DB-->>Pod1: Committed
    Pod1--xClient: Pod crashes before sending HTTP 201 (unknown outcome to client)

    par Client Idempotent Retry
        Client->>Pod2: Retry POST /api/v1/transfers (same Idempotency-Key = K1)
        Pod2->>DB: Check idempotency_keys (K1) -> status COMPLETED
        DB-->>Pod2: Stored transfer response snapshot
        Pod2-->>Client: 200 OK or 201 Created (TBD) (zero duplicate debit)
    and Surviving Outbox Recovery
        Pod2->>DB: Short Claim TX (FOR UPDATE SKIP LOCKED -> PROCESSING + lease)
        Pod2->>Kafka: Publish transfer.completed (outside DB TX)
        Kafka-->>Pod2: Ack
        Pod2->>DB: Short Completion TX (mark outbox_events PUBLISHED)
    end
```

### 11.11 Idempotent Client Retry Strategy

- **Idempotency Key Retention & Expiration Boundary:** `idempotency_keys` rows are retained for a configured retention window (`retention_period`: `TBD`, sized to exceed maximum client retry budgets). Clients must generate a new `Idempotency-Key` only for genuinely new payment attempts, and must not reuse expired keys across distinct future transfers.
- **Resolving Unknown Commit Outcomes Within Retention:** On network timeouts, connection resets, `502`, `503`, or `504` (where the client cannot tell whether PostgreSQL committed or rolled back), clients must retry using the **exact original `Idempotency-Key` and unmodified payload** with bounded exponential backoff + jitter (max client retries: `TBD`) **only while inside the key's retention window**. Never generate a new `Idempotency-Key` when the prior outcome is unknown.
- **Safe Handling After Idempotency Key Expiration:** If an unknown payment outcome remains unresolved after the `idempotency_keys` retention period expires (or once bounded retries exhaust), clients must **not** resubmit `POST /api/v1/transfers` with the expired key (which would look like a brand-new payment and risk duplicate debiting). Instead, clients must query read-only reconciliation endpoints (`GET /api/v1/transfers` / wallet transaction history using client reference/time window: `TBD`) to confirm whether the original transfer settled before taking further action.
- **Safe Retry Outcomes:**
  - If the prior attempt committed (`COMPLETED`), the retry replays the stored response without double-spending.
  - If the prior attempt rolled back transiently before commit (or a two-phase `IN_PROGRESS` reservation expired/released: `TBD`), the retry safely executes the transfer once.
  - If the prior attempt is still executing (`409 Conflict` `IN_PROGRESS`), clients perform a short bounded backoff retry with the same `Idempotency-Key`.
- **No Automatic Retries on Deterministic Rejections:** Clients must **not** automatically retry `400 Bad Request`, `401 Unauthorized` (without re-auth), `403 Forbidden`, or `422 Unprocessable Entity` (`INSUFFICIENT_FUNDS`, `FRAUD_REJECTED`, `WALLET_FROZEN`). After fixing the underlying cause (such as topping up funds), a new `Idempotency-Key` should be used for the new attempt (if failed keys are persisted as terminal `FAILED`: `TBD`).

### 11.12 Notification Provider Failure Handling

Notification dispatch remains strictly decoupled from financial correctness:

- **Failure Isolation:** `notification` consumes Kafka events asynchronously; external SMS/email/webhook outages never block transfers or trigger payment reversals.
- **Resilience & DLT:** Outbound provider calls use Resilience4j `TimeLimiter`, `CircuitBreaker`, `Bulkhead`, and bounded exponential backoff + jitter retries; exhausted messages move to `notification.DLT`.
- **Duplicate Caveat During Recovery:** As documented in Section 7.3.7, if a provider accepts a message and times out before returning `200 OK`, retries can occasionally produce duplicate external alerts even with PostgreSQL deduplication (use of provider idempotency keys where supported: `TBD`).

#### Mermaid Sequence Diagram: Kafka Publication Failure and Outbox Recovery

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Transfer as TransferService
    participant DB as PostgreSQL (outbox_events)
    participant Relay as Outbox Relay (SKIP LOCKED)
    participant Kafka as Apache Kafka

    Transfer->>DB: COMMIT TX (payment_transfers + outbox_events = PENDING)
    DB-->>Transfer: Committed
    Transfer-->>Client: 201 Created

    Relay->>DB: Short Claim TX: SELECT PENDING/expired lease FOR UPDATE SKIP LOCKED
    Relay->>DB: UPDATE status = PROCESSING, claim_token = T1, lease_expires_at = T+lease and COMMIT
    Relay->>Kafka: Publish E1 (no DB lock held)
    Kafka--xRelay: Broker unreachable / timeout
    Note over Relay,DB: Committed payment is preserved; never rolled back
    Relay->>DB: Short Backoff TX: UPDATE status = PENDING, retry_count = 1, next_attempt_at = backoff + jitter WHERE claim_token = T1

    Note over Relay,Kafka: Subsequent cycle (or lease recovery by another pod if Relay crashed)
    Relay->>DB: Short Claim TX: claim E1 -> PROCESSING with fresh claim_token = T2 + COMMIT
    Relay->>Kafka: Retry publish E1 (no DB lock held)
    Kafka-->>Relay: Ack
    Relay->>DB: Short Completion TX: UPDATE status = PUBLISHED WHERE claim_token = T2
```

#### Mermaid Sequence Diagram: Duplicate Kafka Event Processing

```mermaid
sequenceDiagram
    autonumber
    participant Kafka as Apache Kafka (At-Least-Once Delivery)
    participant Consumer as Kafka Consumer (fraud / notification / audit)
    participant DB as PostgreSQL (processed_events, domain tables)

    Kafka->>Consumer: Deliver Event E1 (delivery 1)
    Consumer->>DB: BEGIN TX
    Consumer->>DB: INSERT INTO processed_events (event_id = E1, consumer_group = G1) ON CONFLICT DO NOTHING
    DB-->>Consumer: 1 row inserted (first processing)
    Consumer->>DB: Persist consumer domain update (e.g., fraud_assessments / notifications / audit_logs)
    Consumer->>DB: COMMIT TX
    Note over Consumer,Kafka: Offset committed strictly AFTER PostgreSQL COMMIT
    Consumer-->>Kafka: Acknowledge / commit offset

    Note over Kafka,Consumer: Consumer crashes before offset ack or broker redelivers E1
    Kafka->>Consumer: Redeliver Event E1 (delivery 2)
    Consumer->>DB: BEGIN TX
    Consumer->>DB: INSERT INTO processed_events (E1, G1) ON CONFLICT DO NOTHING
    DB-->>Consumer: 0 rows inserted (already processed)
    Consumer->>DB: COMMIT TX (skip duplicate side effects)
    Consumer-->>Kafka: Acknowledge / commit offset

    Note over Consumer,Kafka: Exhausted / poison-pill message path
    Consumer->>Kafka: Publish failed record to topic.DLT and wait for broker ack
    Kafka-->>Consumer: Confirmed DLT Ack
    Consumer-->>Kafka: Acknowledge / commit offset only after confirmed DLT publication
```

### 11.13 Ledger Reconciliation and Audited Balance Projection Repair

- **Consistent Snapshot Verification:** Reconciliation jobs must execute inside a **single `REPEATABLE READ` read-only PostgreSQL transaction** (`BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY`) so `wallets.balance` projections and `SUM(CREDIT) - SUM(DEBIT)` from authoritative `ledger_entries` are read from the **exact same point-in-time database snapshot**, preventing false-positive discrepancies from concurrent live transfers (reconciliation cadence, chunking, and primary vs. snapshot-consistent replica execution: `TBD`).
- **Discrepancy Protocol & Remediation Distinction:** Any mismatch triggers a critical alert, logs an `audit_logs` incident, freezes the affected wallet (`FROZEN`, policy threshold: `TBD`), and halts automated adjustments. Remediation strictly distinguishes two separate mechanisms:
  - **Audited Wallet Projection Repair:** Used only when `ledger_entries` is verified intact and accurate and only the materialized `wallets.balance` column drifted due to an application/projection bug. Does **not** fabricate artificial `ledger_entries`; instead aligns `wallets.balance` to the authoritative ledger sum under dual-control engineering/compliance approval and mandatory `audit_logs` traceability (`TBD`).
  - **Compensating Financial Transaction:** Used when money actually moved erroneously or a business reversal/adjustment is required. Posts a brand-new balanced `ledger_transactions` + `ledger_entries` transaction and updates `wallets.balance` atomically in one ACID transaction.

### 11.14 Database Backup, Point-in-Time Recovery and Disaster Recovery

- **Automated Backups & PITR:** Enable automated daily snapshots and continuous Write-Ahead Log (WAL) archiving on AWS RDS PostgreSQL to support Point-in-Time Recovery (PITR) to any timestamp within the backup retention window (`TBD`).
- **High Availability & DR:** Deploy Multi-AZ synchronous standby for automatic instance/AZ failover, plus cross-region snapshot replication for regional disaster recovery (`TBD`).
- **Restore Verification:** Schedule periodic automated backup restore drills into isolated staging environments (`TBD`) to validate backup integrity and measured restore times before trusting recovery targets.

### 11.15 Recovery Time Objective (RTO) and Recovery Point Objective (RPO)

All RTO and RPO figures remain **TBD** pending business stakeholder sign-off, infrastructure tier selection, `synchronous_commit`/Multi-AZ durability validation, and measured restore benchmarks. No zero-loss durability guarantees are claimed prior to testing:

| Failure Tier | Recovery Mechanism | Target RTO | Target RPO |
| :--- | :--- | :--- | :--- |
| **Application Pod Crash / Node Failure** | Kubernetes replica reschedule + readiness probe cutover | TBD | TBD (bounded by PostgreSQL durability config) |
| **PostgreSQL AZ / Instance Failure** | AWS RDS Multi-AZ automatic failover | TBD | TBD (target near-zero with synchronous standby, pending RDS verification) |
| **Regional DB Corruption / Disaster** | AWS RDS PITR / cross-region backup restore | TBD | TBD (bounded by WAL archive interval) |
| **Redis Outage / Cache Loss** | Fail-closed/fail-open degradation + cluster recovery | TBD | N/A for financial data (ephemeral rate/velocity/cache state) |
| **Kafka Cluster Outage** | Outbox retention in PostgreSQL + cluster recovery | TBD | TBD (unexpired events retained in PostgreSQL `outbox_events`) |

### 11.16 Kubernetes Liveness, Readiness and Startup Probes

- **Startup Probe:** Protects slow cold starts (JVM warmup + Flyway schema migrations) using Spring Boot Actuator startup/liveness endpoints so Kubernetes does not prematurely kill initializing pods (`failureThreshold` / `periodSeconds`: `TBD`).
- **Liveness Probe (`/actuator/health/liveness`):** Evaluates internal JVM responsiveness only (`PingHealthIndicator` / `LivenessState`). **Must never depend on Redis or Kafka health** so external dependency blips do not cause cascading pod restarts.
- **Readiness Probe (`/actuator/health/readiness`):** Verifies PostgreSQL connectivity (`ReadinessState` + DB indicator) so traffic stops routing to pods unable to reach the financial source of truth or undergoing graceful shutdown (`SIGTERM` + HTTP/Kafka drain timeout: `TBD`).

### 11.17 Failure Monitoring, Alerting and Operational Runbooks

- **Prometheus & Grafana Alerting:** Emit and alert on HikariCP pending connections, PostgreSQL `40P01`/`55P03` spikes, outbox `PENDING` queue age and `FAILED` count, Kafka consumer lag and `.DLT` arrivals, Redis outage fallbacks, reconciliation mismatches, and elevated `5xx` rates (exact alert thresholds and paging routes: `TBD`).
- **Operational Runbooks:** Planned runbooks under `docs/architecture/` or `docs/operations/` (`TBD`) will cover outbox replay/re-queueing, DLT payload inspection and safe replay, wallet freeze/reconciliation discrepancy resolution, and RDS PITR execution.

### 11.18 Chaos Engineering and Failure Recovery Testing

All chaos and failure recovery scenarios below are **Planned** (not yet implemented or executed) and will run in Testcontainers / staging environments (using Toxiproxy or fault injection):

1. **Pre-Commit & Post-Commit Crash Drills:** Terminate transaction execution before `COMMIT` (verify zero partial ledger entries) and drop HTTP connection after `COMMIT` (verify client idempotent retry returns `COMPLETED` once without double-spending).
2. **PostgreSQL Contention & Deadlock Drills:** Inject concurrent conflicting lock patterns and artificial lock delays to verify `40P01`/`55P03` handling, bounded retry recovery, and clean `409` exhaustion behavior.
3. **Kafka Outage & Replay Drills:** Shut down Kafka container mid-load; verify transfers continue committing in PostgreSQL, `outbox_events` accumulates `PENDING` rows, and all events publish and deduplicate cleanly upon Kafka restart.
4. **Redis Outage Drills:** Stop Redis container under load; verify auth and mutating financial endpoints fail closed (`503`) while designated read endpoints degrade according to Section 10.8 policy without corrupting PostgreSQL balances.
5. **Poison-Pill & DLT Recovery Drill:** Publish malformed Kafka payloads alongside valid events; verify non-retryable routing to `.DLT`, continued processing of valid events, and safe replay after fixing the payload.

## 12. Scalability and Deployment Architecture

This section describes PayGuard's planned scalability model, local container workflow, CI/CD delivery, observability, and future AWS/Kubernetes deployment target. **Local development relies on affordable local Docker Compose infrastructure; AWS cloud infrastructure is a future deployment target and is not required for initial development.** All unapproved instance sizes, scaling thresholds, infrastructure costs, and performance figures remain **TBD**, and no production readiness or measured performance benchmarks are claimed.

### 12.1 Scalability Objectives and Capacity Planning

- **Provisional Baseline:** Section 4 lists provisional design targets (p95 API latency under 300 ms, 100 TPS transfer throughput, 99.9% availability), which are unvalidated and subject to capacity testing.
- **Primary Scaling Dimensions:**
  - Stateless HTTP/REST API handling and JWT verification scale horizontally across application replicas, subject to shared Redis, PostgreSQL, and load-balancer contention limits (actual scaling curves must be measured through load testing).
  - Asynchronous Kafka event consumption (`fraud`, `notification`, `audit`) scales horizontally up to topic partition counts.
  - Write-heavy financial operations (`payment_transfers`, `wallets`, `ledger_entries`) are bounded by PostgreSQL primary write IOPS, connection pool budget, and per-wallet row-lock serialization.
- **Iterative Capacity Planning:** Baseline resource sizing, storage growth projections (`ledger_entries`, `audit_logs`, `outbox_events`), and partition sizing will be calibrated during Phase 4-6 load tests (`TBD`).

### 12.2 Stateless Application Architecture

PayGuard's Spring Boot 4.x / Java 25 application instances are **strictly stateless**:

- **Zero In-Memory Session State:** Spring Security runs with `SessionCreationPolicy.STATELESS`; authentication state travels via signed JWTs, and durable session/revocation state lives in PostgreSQL + Redis cache.
- **Zero Local Filesystem State:** Logs stream to `stdout`/`stderr` (structured JSON), and uploaded/generated artifacts are not persisted on pod local disks.
- **Shared Coordination Stores:** Rate limiting (`Redis`), idempotency (`PostgreSQL`), and outbox leasing (`PostgreSQL` `FOR UPDATE SKIP LOCKED`) allow any replica to process any incoming request or client retry safely without sticky sessions.

### 12.3 Horizontal and Vertical Scaling

| Layer | Scaling Strategy | Key Constraints & Considerations |
| :--- | :--- | :--- |
| **Spring Boot API Pods** | Horizontal Pod Autoscaler (`HPA`) | Bounded by PostgreSQL connection-pool budget across replicas (`replicas * pool_size < max_connections`). |
| **Kafka Consumers (`fraud`, `notification`, `audit`)** | Horizontal (replicas / listener concurrency) | Effective parallelism per consumer group cannot exceed topic partition count. |
| **PostgreSQL Primary** | Vertical (vCPU, RAM, provisioned IOPS) | Financial writes and row locks terminate on the single Primary; vertical scaling + lean transactions maximize write throughput. |
| **PostgreSQL Read Replicas (Future)** | Horizontal read scaling (TBD) | Restricted strictly to non-authoritative analytics/reporting where replication lag is acceptable. |
| **Redis** | Vertical / Multi-AZ Replica / Cluster mode (TBD) | Non-authoritative cache/rate limiter; scales memory and command throughput independently of financial ledger. |

### 12.4 Load Balancing and Request Distribution

- **Ingress & L7 Load Balancing (Instance vs. IP Target Mode):** In Kubernetes/AWS, external HTTPS traffic enters through an **AWS Application Load Balancer (ALB)** managed by the AWS Load Balancer Controller (`Ingress`). Target groups support two routing modes:
  - **IP Target Mode (`target-type: ip` via AWS VPC CNI, Recommended):** ALB routes traffic directly to ready pod IPs, eliminating an extra `kube-proxy` inter-node hop and propagating pod readiness/graceful-drain state directly to the ALB.
  - **Instance Target Mode (`target-type: instance` / `NodePort`):** ALB routes to EC2 worker node IPs on `NodePort`, adding an internal `kube-proxy` hop across nodes (mode selection: `TBD`).
- **No Sticky Sessions:** Because authentication, idempotency, and rate-limit state are externalized, ALB and `kube-proxy` distribute requests using round-robin or least-outstanding-requests without session affinity.
- **Readiness Gate:** Only pods passing `/actuator/health/readiness` (verifying PostgreSQL reachability and non-draining state) receive traffic.

### 12.5 PostgreSQL Scaling, Connection Pooling and Read Replicas

PostgreSQL remains PayGuard's **single financial source of truth**, requiring disciplined connection and contention management:

1. **Authoritative Reads vs. Read Replicas:**
   - **Never serve authoritative financial decisions from stale read replicas.** Wallet balance checks prior to debit, `SELECT ... FOR UPDATE` row locking, idempotency validation, sync fraud pre-checks, refresh token rotation, and security revocation fallbacks must always route to the **PostgreSQL Primary**.
   - Optional future read replicas (`TBD`) may serve only eventually consistent workloads (historical statement exports, admin dashboards, or snapshot-isolated reporting where replication lag is explicitly tolerated).
2. **Connection Pool Limits Across Application Replicas (Including Surge & Operational Headroom):**
   - Each Spring Boot replica runs a bounded HikariCP connection pool (`maximum-pool-size`: `TBD`).
   - Total database connection budgeting must account for HPA `maxReplicas`, **rolling-update surge replicas (`maxSurge`)**, background worker pools, and **operational headroom** (Flyway migrator jobs, reconciliation/admin sessions, monitoring scrapers, and RDS reserved connections):
     `((maxReplicas + maxSurge) * hikariMaxPoolSize) + backgroundPools + migrator + operationalHeadroom < dbMaxConnections` (exact pool sizing and whether RDS Proxy / PgBouncer is introduced: `TBD`). Over-sizing pools across autoscaled and surge pods causes connection exhaustion and severe CPU context-switching degradation on the Primary.
3. **Hot-Wallet Contention:**
   - Concurrent transfers targeting the same popular wallet (for example, a high-volume merchant or central test wallet) serialize on that single row's `SELECT ... FOR UPDATE` lock in PostgreSQL. Adding more Spring Boot pods does **not** increase throughput for a single contended wallet row and can increase lock wait queues.
   - Mitigations include keeping financial transactions ultra-short (zero external network calls inside locks), enforcing `lock_timeout` (`TBD`), and monitoring lock-wait metrics; future architectural partitioning or sub-account fan-in patterns remain `TBD` unless real workloads demand them.

### 12.6 Redis Scaling and High Availability

- **Local Development:** Single lightweight Redis container in Docker Compose.
- **Future AWS Target (ElastiCache for Redis):** Multi-AZ Primary + Read Replica with automatic failover for rate-limiting, revocation caching, and fraud velocity windows (instance type, cluster-mode sharding threshold, and eviction policy `volatile-ttl` / `noeviction`: `TBD`).
- **Memory & Key Hygiene:** All Redis rate-limit, `jti`/`sid` revocation cache, and sliding-window velocity keys must specify explicit TTLs so memory growth stays bounded.

### 12.7 Kafka Partitioning, Consumer Groups and Event Ordering

- **Kafka Partition Ordering vs. Business-Event Ordering:**
  - **Partition Ordering:** Publish domain events keyed by `aggregate_id` (e.g., `sourceWalletId` or `transferId`: `TBD`) so events sharing a key map to the same partition. Kafka preserves FIFO order **only within a single partition** and only when events are produced in sequence.
  - **Business-Event Ordering Limitations:** Global ordering across different wallets/partitions is **not guaranteed**, and outbox lease recovery, concurrent poller retries, consumer retries, or `.DLT` replay can deliver events out of business-event order even for the same key. Consumers (`fraud`, `notification`, `audit`) must **not** assume strict end-to-end business-event ordering; instead, they must design idempotent handlers using event timestamps/versions (`occurred_at`, aggregate sequence if needed: `TBD`).
- **Consumer Groups:** Separate consumer groups (`fraud-consumer-group`, `notification-consumer-group`, `audit-consumer-group`) allow each downstream module to process streams independently at its own pace.
- **Scaling & Durability Settings:** Partition count per topic, replication factor (target `3` across 3 AZs in MSK with `min.insync.replicas = 2`: `TBD`), and topic retention period (`TBD`) will be tuned alongside capacity testing. Note that scaling consumers beyond a topic's partition count leaves extra consumer threads idle.

### 12.8 Docker Containerization

PayGuard will package as a reproducible multi-stage `Dockerfile`:

- **Builder Stage:** JDK 25 base image compiling the application with Maven/Gradle layer caching for dependencies.
- **Runtime Stage:** Minimal JRE 25 runtime image running under a dedicated **non-root UID/GID**, container-aware JVM flags (`-XX:MaxRAMPercentage`, virtual threads support in Java 25, graceful shutdown tuning: `TBD`), and no build tools or package managers in the final image.

### 12.9 Local Development Infrastructure using Docker Compose

Local development stays lightweight and cost-free on developer workstations using Docker Compose (`compose.yaml`):

- **Core Profile (Always Affordable):** PostgreSQL, Redis, and a single-node Apache Kafka broker running in **KRaft mode** (eliminating Zookeeper memory overhead).
- **Optional Observability Profile (`--profile observability`):** Prometheus and Grafana containers started only when needed to keep baseline laptop RAM/CPU usage low.
- **Application Execution:** Developers can run Spring Boot natively from IDE/Maven (`local` profile) against Docker Compose dependencies or as a containerized service.

#### Mermaid Diagram: Local Docker Compose Architecture

```mermaid
flowchart LR
    Dev["Developer / API Client (localhost:8080)"]
    App["PayGuard App (Java 25, Spring Boot 4.x, local profile)"]

    subgraph Compose["Docker Compose Local Network"]
        direction TB
        PG["PostgreSQL Container (Financial Source of Truth + Flyway)"]
        RD["Redis Container (Rate Limit + Cache + Velocity)"]
        KF["Kafka Container (KRaft Single Broker, No Zookeeper)"]

        subgraph ObsOpt["Optional Profile: observability"]
            direction LR
            PR["Prometheus"]
            GR["Grafana"]
        end
    end

    Dev --> App
    App --> PG
    App --> RD
    App --> KF
    PR -->|"Scrape /actuator/prometheus"| App
    GR --> PR
```

### 12.10 Kubernetes Deployment, Services and Ingress

Target Kubernetes manifests (`k8s/base` and `k8s/overlays/{staging,prod}`) include:

- **`Deployment`:** Runs PayGuard replicas with startup, liveness, and readiness probes, `RollingUpdate` strategy, container resource requests/limits, and hardened `securityContext` (`runAsNonRoot: true`, dropped Linux capabilities, read-only root filesystem where compatible with `/tmp` emptyDir: `TBD`).
- **`Service` (`ClusterIP`):** Stable internal service discovery and load balancing across ready pods.
- **`Ingress`:** Exposes HTTPS API endpoints via AWS ALB Ingress annotations (TLS certificate ARN, WAF integration if added: `TBD`).
- **`ConfigMap` & Secrets Integration:** Non-sensitive config in `ConfigMap`; credentials and JWT keys synced from AWS Secrets Manager (`TBD`).
- **`PodDisruptionBudget` (`PDB`):** Ensures minimum available pods during voluntary node drains (`TBD`).

### 12.11 Horizontal Pod Autoscaling and Resource Management

- **Resource Requests & Limits:** Explicit CPU and memory `requests` and `limits` (`TBD`) aligned with JVM `-XX:MaxRAMPercentage` so Kubernetes schedules pods predictably and avoids OOMKills.
- **HPA Scaling Policy:** `HorizontalPodAutoscaler` scales replicas between `minReplicas` and `maxReplicas` (`TBD`) based on CPU utilization and/or custom Prometheus metrics (HTTP request rate or p95 latency via Prometheus Adapter/KEDA: `TBD`).
- **Database Pool Cap Enforcement:** `maxReplicas` plus rolling-update `maxSurge` must stay strictly within the PostgreSQL connection-pool budget (`((maxReplicas + maxSurge) * hikariMaxPoolSize) + backgroundPools + migrator + operationalHeadroom < dbMaxConnections`) so autoscaling and deployments never overwhelm RDS.

#### Mermaid Diagram: Kubernetes Horizontal Scaling

```mermaid
flowchart TB
    ALB["AWS ALB / Kubernetes Ingress (HTTPS, IP or Instance Target Mode)"]
    SVC["Kubernetes Service (ClusterIP)"]
    HPA["HorizontalPodAutoscaler (CPU / Custom Metrics, bounded by DB Pool Budget)"]

    subgraph Pods["PayGuard Replica Pods (Stateless, 1..K + maxSurge)"]
        direction LR
        P1["Pod 1 (Hikari Pool <= N)"]
        P2["Pod 2 (Hikari Pool <= N)"]
        PK["Pod K (Hikari Pool <= N)"]
    end

    PG["PostgreSQL Primary (max_connections > (K + maxSurge) * N + headroom)"]
    RD["Redis (Shared Rate Limit and Cache)"]
    KF["Apache Kafka (Partitions >= Consumer Concurrency)"]

    ALB --> SVC
    SVC --> P1
    SVC --> P2
    SVC --> PK
    HPA -.->|"Scale 1..K replicas"| Pods
    Pods --> PG
    Pods --> RD
    Pods --> KF
```

### 12.12 AWS Deployment Architecture using VPC, EKS, RDS, ElastiCache, MSK, ECR, ALB and Secrets Manager

**AWS infrastructure is a future deployment target, not a requirement for initial local development or testing.** When deployed to AWS, PayGuard targets a Multi-AZ VPC layout:

- **Network Isolation (VPC):** Public subnets host the **ALB** and NAT Gateways; private application subnets host **Amazon EKS** worker nodes; isolated private data subnets (no direct internet route) host **Amazon RDS (PostgreSQL)**, **Amazon ElastiCache (Redis)**, and **Amazon MSK (Kafka)**.
- **Compute & Container Registry:** Docker images are stored in **Amazon ECR** (with image vulnerability scanning) and deployed to **EKS** pods authenticated via IAM Roles for Service Accounts (**IRSA**).
- **Secrets & Encryption:** **AWS Secrets Manager** holds DB credentials, JWT signing keys, and broker/cache secrets; **AWS KMS** encrypts RDS, ElastiCache, MSK, and Secrets Manager at rest.
- **Sizing Status:** Exact EC2/EKS node types, RDS instance classes, MSK broker counts, and NAT topology remain **TBD**.

#### Mermaid Diagram: AWS Cloud Deployment Architecture

```mermaid
flowchart TB
    Internet["External Clients (HTTPS TLS 1.2+)"]

    subgraph AWS["AWS Cloud (Multi-AZ VPC - Future Deployment Target)"]
        subgraph Pub["Public Subnets (AZ-a, AZ-b)"]
            ALB["Application Load Balancer (ALB + ACM TLS)"]
        end

        subgraph PrivApp["Private App Subnets (AZ-a, AZ-b)"]
            EKS["Amazon EKS Cluster (PayGuard Spring Boot Pods)"]
        end

        subgraph PrivData["Isolated Data Subnets (AZ-a, AZ-b)"]
            RDS["Amazon RDS PostgreSQL (Multi-AZ Primary + Standby)"]
            EC["Amazon ElastiCache for Redis (Multi-AZ)"]
            MSK["Amazon MSK (Managed Apache Kafka)"]
        end

        ECR["Amazon ECR (Container Images)"]
        SM["AWS Secrets Manager + KMS"]
        MON["Observability (Prometheus / Grafana / OTel Collector)"]
    end

    Internet --> ALB
    ALB --> EKS
    EKS --> RDS
    EKS --> EC
    EKS --> MSK
    ECR -.->|"Pull signed/scanned image"| EKS
    SM -.->|"Inject secrets via IRSA"| EKS
    EKS -->|Metrics and Traces| MON
```

### 12.13 GitHub and Jenkins CI/CD Pipeline

PayGuard plans separate CI/CD pipelines to prevent untrusted pull request code from accessing deployment credentials:

1. **Untrusted Pull Request Verification Pipeline (Read-Only / Isolated):**
   - Triggered on feature branches and pull requests (especially external/fork PRs).
   - Runs Java 25 compile, `JUnit`/`Mockito` unit tests, `Testcontainers` integration/concurrency/security tests, and static/dependency security checks (`TBD`) in isolated ephemeral runners with **zero AWS ECR push credentials, zero EKS deploy permissions, and zero staging/production secrets**.
2. **Authorized `master`-Branch Delivery Pipeline:**
   - Triggered strictly on merged `master` commits (configured with remote branch protection rules and required PR reviews/status checks: `TBD`).
   - Builds and scans the multi-stage Docker image (e.g., Trivy: `TBD`), pushes the immutable image tag to **Amazon ECR** using scoped deployment IAM credentials, and deploys to EKS `staging` (Flyway migration + smoke tests), followed by a gated manual approval (`TBD`) for `prod` rolling deployment.

#### Mermaid Diagram: GitHub to Jenkins to ECR to EKS CI/CD Pipeline

```mermaid
flowchart LR
    subgraph UntrustedPR["Untrusted PR Verification (No AWS Deploy Secrets)"]
        direction LR
        GH_PR["GitHub Pull Request"] -->|"Webhook"| PR1["Jenkins PR Runner: Compile, JUnit, Mockito"]
        PR1 --> PR2["Testcontainers (PG, Redis, Kafka) + Static Scans"]
    end

    subgraph AuthorizedMaster["Authorized master-Branch Delivery"]
        direction LR
        GH_M["Merged master Commit"] -->|"Webhook"| M1["Jenkins Release Agent: Verify, Build and Scan Image"]
        M1 -->|"Scoped IAM Push"| ECR["Amazon ECR"]
        ECR --> EKS_S["Deploy to EKS Staging (Flyway + Smoke Tests)"]
        EKS_S -->|"Manual Approval Gate (TBD)"| EKS_P["Rolling Deploy to EKS Production"]
    end
```

### 12.14 Flyway Migration Strategy and Backward-Compatible Deployments

- **Forward-Only Immutable Migrations:** Schema changes reside in `src/main/resources/db/migration/V<version>__<description>.sql` and run under the `payguard_migrator` owner role. Once applied to shared environments, migration files are never edited retroactively.
- **Execution Timing:** Run Flyway migrations as a dedicated pre-deployment Kubernetes `Job` / init step (`TBD`: dedicated migration Job preferred over concurrent pod-startup locking during multi-replica rollouts).
- **Zero-Downtime Expand-and-Contract Pattern:** Because old and new application pods overlap during rolling updates, breaking schema changes (renaming/dropping columns or tightening `NOT NULL` constraints on active columns) are split across releases:
  1. **Expand:** Add new nullable columns/tables and deploy code supporting both schemas.
  2. **Migrate/Backfill:** Backfill historical rows safely in batches.
  3. **Contract:** Drop legacy columns/constraints in a later deployment after old pods are fully retired.

### 12.15 Rolling Updates, Rollback and Graceful Shutdown

- **Rolling Update Strategy:** Configure `maxUnavailable: 0` (or `TBD`) and `maxSurge: 1` so capacity never drops below desired baselines during deployment. New pods must pass `/actuator/health/readiness` before old pods receive `SIGTERM`.
- **Graceful Shutdown:** On pod termination, Kubernetes removes the pod from `Service` endpoints and invokes a `preStop` hook (`sleep` propagation delay: `TBD`) so in-flight ALB connections drain. Spring Boot (`server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase`: `TBD`) stops accepting new requests, completes active PostgreSQL transactions, stops Kafka consumer listeners cleanly, and commits processed offsets before exiting within `terminationGracePeriodSeconds` (`TBD`).
- **Rollback Strategy (Requires Explicit Automation):** Native Kubernetes `Deployment` rolling updates **halt/pause** when new pods fail readiness probes (`progressDeadlineSeconds`) rather than rolling back automatically. Automated rollback requires explicit external automation (such as a Jenkins post-deploy verification gate running `kubectl rollout undo`, `helm upgrade --atomic`, or Argo Rollouts: `TBD`), supported by backward-compatible Flyway schemas.

### 12.16 Observability using Spring Boot Actuator, Micrometer, Prometheus, Grafana and OpenTelemetry

- **Metrics (`Actuator` + `Micrometer` -> `Prometheus` -> `Grafana`):**
  - Infrastructure metrics: JVM GC/threads/memory, HTTP server latency percentiles, HikariCP active/pending connections, Redis latency/fallbacks, Kafka consumer lag.
  - Business & financial metrics: transfer rate by status, synchronous/asynchronous fraud decisions (`APPROVED`, `REVIEW`, `REJECTED`), outbox `PENDING` backlog and age, DLT message counts, and reconciliation mismatches.
- **Distributed Tracing (`OpenTelemetry`):** Propagate W3C `traceparent` and `correlationId` across REST requests -> PostgreSQL spans -> `outbox_events` headers -> Kafka consumer spans so end-to-end payment flows remain traceable into async fraud and notification pipelines (OTel Collector exporter and trace sampling rate: `TBD`).

### 12.17 Performance Testing and Capacity Validation

No performance numbers have been measured yet. Before any production sizing or SLA commitments:

- **Load & Stress Suites (`TBD`: k6 / Gatling / JMeter):** Exercise realistic transfer mixes (distinct wallets vs. hot-wallet contention), duplicate idempotency bursts, and refund flows in a staging environment mirroring target RDS/EKS/Kafka topology.
- **Validation Goals:** Measure p50/p95/p99 latency against provisional targets (< 300 ms), identify PostgreSQL lock-wait saturation points, calibrate HikariCP pool size vs. `maxReplicas`, and verify outbox drain rates under peak load.

### 12.18 Infrastructure Cost Optimization

- **Zero Cloud Cost During Initial Development:** Developers work against local Docker Compose and Testcontainers with zero AWS spend required.
- **Future AWS Cost Controls (Exact Budgets: TBD):**
  - Spin up AWS staging/performance environments on demand or scale down off-hours (`TBD`).
  - Use Spot / Graviton instances or Savings Plans for stateless EKS worker nodes where appropriate (`TBD`), while keeping stateful RDS/MSK sized strictly to validated load test results rather than over-provisioning upfront.
  - Enforce log/metric/S3 backup lifecycle expiration and outbox/idempotency archival policies to avoid unbounded storage costs.

### 12.19 Future Migration from Modular Monolith to Microservices

PayGuard intentionally starts as a modular monolith and extracts services **only when operational bottlenecks, independent scaling, or team autonomy justify distributed complexity** (`TBD`):

1. **Phase A (Current Target - Modular Monolith):** All modules run in one deployable unit with strict interface boundaries and a single PostgreSQL ACID core.
2. **Phase B (Schema Isolation & Edge Extraction):** Extract already-asynchronous, Kafka-decoupled modules (`notification`, and optionally async `fraud` scoring) into standalone deployables consuming Kafka events, while enforcing logical schema separation in PostgreSQL.
3. **Phase C (Selective Domain Extraction):** Extract `auth` or high-volume read/query projections if needed, while keeping the tightly coupled ACID payment core (`transfer`, `wallet`, `ledger`) unified longest so money movement never requires distributed two-phase commit (2PC).

#### Mermaid Diagram: Future Microservices Evolution

```mermaid
flowchart LR
    subgraph Stage1["Stage 1: Modular Monolith (Current Target)"]
        direction TB
        M1["Single Spring Boot Deployable (auth, wallet, transfer, ledger, fraud, messaging, notification, audit)"]
        DB1["PostgreSQL (Module Table Ownership)"]
        M1 --> DB1
    end

    subgraph Stage2["Stage 2: Async Consumer Extraction"]
        direction TB
        Core2["Core Monolith (auth, wallet, transfer, ledger, sync fraud, messaging, audit)"]
        NotifSvc["Notification Service (Standalone)"]
        FraudAsync["Async Fraud Scoring Service (Standalone)"]
        Kafka2["Apache Kafka"]
        Core2 -->|Outbox| Kafka2
        Kafka2 --> NotifSvc
        Kafka2 --> FraudAsync
    end

    subgraph Stage3["Stage 3: Selective Domain Services (If Scale Demands, TBD)"]
        direction TB
        AuthSvc["Auth Service + Auth DB"]
        PayCore["Payment Core (wallet, transfer, ledger ACID DB)"]
        FraudSvc["Fraud Service + Fraud DB"]
        Notif3["Notification / Audit Services"]
        PayCore -->|Events| FraudSvc
        PayCore -->|Events| Notif3
    end

    Stage1 -->|"Extract async Kafka consumers"| Stage2
    Stage2 -->|"Extract independent bounded contexts"| Stage3
```
