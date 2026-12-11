# PayGuard - Logical Database Design & Entity-Relationship Architecture

> [!NOTE]
> **Implementation Status:** All database tables, attributes, constraints, and indexes described in this document are **Planned** or **Proposed (TBD)**. No Flyway SQL migrations or JPA entities exist yet in the repository. Confirmed MVP structural decisions are applied below, while remaining operational thresholds, currency registries, and retention periods remain **TBD**.

---

## Table of Contents

1. [Database Design Objectives](#1-database-design-objectives)
2. [Database Design Principles](#2-database-design-principles)
3. [Table Inventory and Module Ownership](#3-table-inventory-and-module-ownership)
4. [Complete Mermaid ER Diagram](#4-complete-mermaid-er-diagram)
5. [Domain-Specific ER Diagrams](#5-domain-specific-er-diagrams)
6. [Table Attributes and Proposed PostgreSQL Data Types](#6-table-attributes-and-proposed-postgresql-data-types)
7. [Primary Keys and Foreign Keys](#7-primary-keys-and-foreign-keys)
8. [Relationship Cardinalities and Optionality](#8-relationship-cardinalities-and-optionality)
9. [Unique Constraints and Check Constraints](#9-unique-constraints-and-check-constraints)
10. [Proposed Database Indexes](#10-proposed-database-indexes)
11. [Financial Integrity Constraints and Transactional Enforcement](#11-financial-integrity-constraints-and-transactional-enforcement)
12. [Double-Entry Accounting Example](#12-double-entry-accounting-example)
13. [Idempotency and Concurrency Design](#13-idempotency-and-concurrency-design)
14. [Data Retention and Immutability Requirements](#14-data-retention-and-immutability-requirements)
15. [Outstanding Database Design Decisions](#15-outstanding-database-design-decisions)

---

## 1. Database Design Objectives

PayGuard's PostgreSQL schema is designed to achieve the following objectives:

1. **Authoritative Financial Source of Truth:** Store all identity, wallet, transfer, refund, double-entry ledger, idempotency, outbox, and audit records durably in PostgreSQL rather than relying on Redis or in-memory state.
2. **Double-Entry Bookkeeping Integrity:** Guarantee that every financial movement (wallet-to-wallet transfers, compensating refunds, and confirmed simulated wallet funding) produces balanced, immutable debit and credit ledger postings.
3. **Concurrency Safety & Double-Spending Prevention:** Support pessimistic row-level locking (`SELECT ... FOR UPDATE`), deterministic lock ordering, and single-transaction unique-constraint idempotency reservations under `READ COMMITTED` isolation.
4. **Strict Append-Only Auditability:** Preserve immutable historical records for `ledger_transactions`, `ledger_entries`, `payment_transfers`, `refunds`, and `audit_logs`.
5. **Reliable Asynchronous Integration:** Support the PostgreSQL transactional outbox pattern (`outbox_events`) with unique `claim_token` lease fencing and atomic consumer deduplication (`processed_events`) for Apache Kafka workflows.
6. **Modular Monolith Boundaries:** Maintain clear module ownership per table so cross-module SQL joins and direct cross-module repository mutations are avoided.

---

## 2. Database Design Principles

- **PostgreSQL as Financial Source of Truth:** All monetary balances, transaction outcomes, and durable token revocation states are persisted in PostgreSQL. Redis serves only as a non-authoritative cache, rate limiter, and sliding-window velocity store.
- **Ledger Authority vs. Wallet Balance Projections:** `ledger_entries` is the authoritative accounting record of money movement. `wallets.balance` is a materialized projection updated atomically inside the same PostgreSQL ACID transaction as the corresponding ledger postings and verified via `REPEATABLE READ` snapshot-consistent reconciliation.
- **Standardized Core Types:**
  - **Identifiers:** `UUID` for all primary and foreign keys (generation strategy: `UUIDv7` for B-tree insert locality vs. `UUIDv4`, `TBD`).
  - **Monetary Amounts:** `NUMERIC(19,4)` (15 integer digits, 4 fractional digits) matching `java.math.BigDecimal` without floating-point rounding drift.
  - **Timestamps:** `TIMESTAMPTZ` (UTC-normalized timestamp with time zone) for all audit, lifecycle, and expiration timestamps.
  - **Semi-Structured Payloads (`JSONB`):** Used selectively for extensible metadata, event payloads, alert context, cached response snapshots, and audit details (`outbox_events.payload`, `idempotency_keys.response_body`, `fraud_assessments.risk_factors`, `fraud_alerts.details`, `notifications.payload`, `audit_logs.metadata`), never for monetary amounts, balances, or core relational foreign keys.
- **No Silent Mutations on Historical Financial Records:** Posted ledger transactions, ledger entries, completed transfers, and refunds are never updated or deleted; reversals execute strictly as compensating transactions.
- **No Unbounded Single-Row Assumptions:** Cross-row rules (ledger zero-sum balancing, non-empty posted transactions, post-commit append prevention, cumulative refund caps, and ledger-to-wallet parity) are enforced transactionally with explicit locking and commit-time database triggers rather than relying on ordinary single-row PostgreSQL `CHECK` constraints.

---

## 3. Table Inventory and Module Ownership

Confirmed MVP structural decisions (including single-transaction idempotency, dedicated `refresh_token_families`, separate `refunds`, and simulated wallet funding via `SYSTEM_FUNDING` ledger accounts and `SIMULATED_FUNDING` ledger transactions without an extra funding-request table) are reflected below as **Core Planned (MVP)**. Candidate tables awaiting final feature/schema approval are marked **Proposed (TBD)**.

| Table Name | Owning Module | Status | Primary Purpose |
| :--- | :--- | :--- | :--- |
| `users` | `auth` | Core Planned (MVP) | User accounts, credential hashes, roles, account status, and `tokens_valid_after` cutoff. |
| `refresh_token_families` | `auth` | Core Planned (MVP) | Dedicated parent session-family table providing a stable single-row lock target and family revocation state. |
| `refresh_tokens` | `auth` | Core Planned (MVP) | Hashed single-use refresh tokens linked to `refresh_token_families` with same-family replacement tracking. |
| `revoked_tokens` | `auth` | Proposed (TBD) | Optional durable PostgreSQL table for explicit single-access-token (`jti`) revocations beyond session/user cutoffs. |
| `wallets` | `wallet` | Core Planned (MVP) | Customer wallets, currency, status (`ACTIVE`, `FROZEN`, `CLOSED`), and materialized `balance` projection. |
| `payment_transfers` | `transfer` | Core Planned (MVP) | Peer-to-peer wallet-to-wallet transfer records (no platform fees in initial scope) with durable `idempotency_key`. |
| `idempotency_keys` | `transfer` | Core Planned (MVP) | Single-transaction idempotency reservation, `request_hash`, response cache snapshot, and retention expiry. |
| `refunds` | `transfer` | Core Planned (MVP) | Full and partial compensating refund records referencing `payment_transfers` with durable `idempotency_key`. |
| `ledger_accounts` | `ledger` | Core Planned (MVP) | Chart-of-accounts entities enforcing 1:1 `USER_WALLET` (liability) mapping and walletless `SYSTEM_FUNDING` (asset) accounts. |
| `ledger_transactions` | `ledger` | Core Planned (MVP) | Double-entry transaction headers linking transfers, refunds, and simulated wallet funding events. |
| `ledger_entries` | `ledger` | Core Planned (MVP) | Append-only debit/credit legs (`amount > 0`, `entry_type` in `DEBIT`/`CREDIT`). |
| `fraud_assessments` | `fraud` | Proposed (TBD) | Sync/async fraud risk evaluations (`APPROVED`, `REVIEW`, `REJECTED`) per transfer. |
| `fraud_alerts` | `fraud` | Proposed (TBD) | Actionable compliance alert queue items generated from `REVIEW`/`REJECTED` assessments. |
| `outbox_events` | `messaging` | Core Planned (MVP) | Transactional outbox records with unique `claim_token` leases, `lease_expires_at`, and bounded retry metadata. |
| `processed_events` | `messaging` | Core Planned (MVP) | Persistent consumer-group deduplication table keyed by `(event_id, consumer_group)`. |
| `notifications` | `notification` | Proposed (TBD) | Notification delivery log with recipient- and channel-specific deduplication. |
| `audit_logs` | `audit` | Core Planned (MVP) | Immutable security, administrative, compliance, and financial audit trail. |

---

## 4. Complete Mermaid ER Diagram

> [!NOTE]
> Mermaid `erDiagram` blocks use simplified type keywords (`uuid`, `numeric`, `varchar`, `timestamptz`, `jsonb`, `boolean`, `integer`). Exact PostgreSQL types (`NUMERIC(19,4)`, `VARCHAR(n)`, `CHAR(3)`, `TIMESTAMPTZ`) are specified in Section 6. `outbox_events.id` to `processed_events.event_id` and `notifications.event_id` are logical UUID references (no physical `ON DELETE RESTRICT` FK) so outbox archival never blocks retained history.

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKEN_FAMILIES : owns
    REFRESH_TOKEN_FAMILIES ||--o{ REFRESH_TOKENS : contains
    REFRESH_TOKENS |o--o| REFRESH_TOKENS : replaces
    USERS ||--o{ REVOKED_TOKENS : revokes

    USERS ||--o{ WALLETS : owns
    USERS ||--o{ IDEMPOTENCY_KEYS : reserves
    USERS ||--o{ PAYMENT_TRANSFERS : initiates
    USERS ||--o{ REFUNDS : initiates
    USERS ||--o{ NOTIFICATIONS : receives
    USERS |o--o{ AUDIT_LOGS : triggers

    WALLETS |o--|| LEDGER_ACCOUNTS : maps_to
    WALLETS ||--o{ PAYMENT_TRANSFERS : sends_from
    WALLETS ||--o{ PAYMENT_TRANSFERS : receives_to
    WALLETS ||--o{ FRAUD_ASSESSMENTS : evaluated_for
    WALLETS ||--o{ FRAUD_ALERTS : flags

    PAYMENT_TRANSFERS ||--o{ REFUNDS : refunded_by
    PAYMENT_TRANSFERS |o--o{ FRAUD_ASSESSMENTS : assessed_in
    FRAUD_ASSESSMENTS ||--o{ FRAUD_ALERTS : raises
    USERS |o--o{ FRAUD_ALERTS : reviews

    LEDGER_TRANSACTIONS ||--o| PAYMENT_TRANSFERS : settles
    LEDGER_TRANSACTIONS ||--o| REFUNDS : compensates
    LEDGER_TRANSACTIONS |o--o{ LEDGER_TRANSACTIONS : reverses
    LEDGER_TRANSACTIONS ||--|{ LEDGER_ENTRIES : contains
    LEDGER_ACCOUNTS ||--o{ LEDGER_ENTRIES : records

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar role
        varchar status
        timestamptz tokens_valid_after
    }
    REFRESH_TOKEN_FAMILIES {
        uuid id PK
        uuid user_id FK
        timestamptz expires_at
        timestamptz revoked_at
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid family_id FK
        varchar token_hash UK
        uuid replaced_by_token_id FK
        timestamptz expires_at
        timestamptz revoked_at
    }
    REVOKED_TOKENS {
        uuid jti PK
        uuid user_id FK
        timestamptz expires_at
        timestamptz revoked_at
    }
    WALLETS {
        uuid id PK
        uuid user_id FK
        varchar currency
        varchar status
        numeric balance
    }
    IDEMPOTENCY_KEYS {
        uuid id PK
        uuid user_id FK
        varchar operation_type
        varchar idempotency_key
        varchar request_hash
        varchar status
        uuid resource_id
        timestamptz expires_at
    }
    PAYMENT_TRANSFERS {
        uuid id PK
        uuid initiated_by_user_id FK
        uuid source_wallet_id FK
        uuid destination_wallet_id FK
        uuid ledger_transaction_id FK
        varchar idempotency_key
        numeric amount
        varchar currency
        varchar status
    }
    REFUNDS {
        uuid id PK
        uuid payment_transfer_id FK
        uuid ledger_transaction_id FK
        uuid initiated_by_user_id FK
        varchar idempotency_key
        numeric amount
        varchar currency
        varchar status
    }
    LEDGER_ACCOUNTS {
        uuid id PK
        uuid wallet_id FK
        varchar account_code UK
        varchar account_type
        varchar normal_balance
        varchar currency
    }
    LEDGER_TRANSACTIONS {
        uuid id PK
        varchar transaction_type
        uuid reference_id
        uuid original_transaction_id FK
        varchar currency
    }
    LEDGER_ENTRIES {
        uuid id PK
        uuid ledger_transaction_id FK
        uuid ledger_account_id FK
        varchar entry_type
        numeric amount
        varchar currency
    }
    FRAUD_ASSESSMENTS {
        uuid id PK
        uuid payment_transfer_id FK
        uuid source_wallet_id FK
        varchar evaluation_stage
        varchar decision
        integer risk_score
        jsonb risk_factors
    }
    FRAUD_ALERTS {
        uuid id PK
        uuid fraud_assessment_id FK
        uuid wallet_id FK
        uuid reviewed_by_user_id FK
        varchar alert_status
        jsonb details
    }
    OUTBOX_EVENTS {
        uuid id PK
        varchar aggregate_type
        uuid aggregate_id
        varchar event_type
        jsonb payload
        varchar status
        uuid claim_token
        timestamptz lease_expires_at
    }
    PROCESSED_EVENTS {
        uuid id PK
        uuid event_id
        varchar consumer_group
        timestamptz processed_at
    }
    NOTIFICATIONS {
        uuid id PK
        uuid event_id
        uuid recipient_user_id FK
        varchar notification_type
        varchar channel
        varchar status
        jsonb payload
    }
    AUDIT_LOGS {
        uuid id PK
        uuid actor_user_id FK
        varchar actor_role
        varchar action
        varchar target_type
        uuid target_id
        jsonb metadata
    }
```

---

## 5. Domain-Specific ER Diagrams

### 5.1 Authentication Domain (`auth`)

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKEN_FAMILIES : "has sessions"
    REFRESH_TOKEN_FAMILIES ||--o{ REFRESH_TOKENS : "rotates tokens"
    REFRESH_TOKENS |o--o| REFRESH_TOKENS : "replaced_by"
    USERS ||--o{ REVOKED_TOKENS : "revokes jti"

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar role
        varchar status
        integer failed_login_attempts
        timestamptz locked_until
        timestamptz tokens_valid_after
        timestamptz created_at
        timestamptz updated_at
    }
    REFRESH_TOKEN_FAMILIES {
        uuid id PK
        uuid user_id FK
        timestamptz created_at
        timestamptz expires_at
        timestamptz revoked_at
        varchar revocation_reason
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid family_id FK
        varchar token_hash UK
        uuid replaced_by_token_id FK
        timestamptz issued_at
        timestamptz expires_at
        timestamptz revoked_at
    }
    REVOKED_TOKENS {
        uuid jti PK
        uuid user_id FK
        timestamptz revoked_at
        timestamptz expires_at
        varchar reason
    }
```

### 5.2 Wallet and Payments Domain (`wallet` and `transfer`)

```mermaid
erDiagram
    USERS ||--o{ WALLETS : owns
    USERS ||--o{ IDEMPOTENCY_KEYS : reserves
    USERS ||--o{ PAYMENT_TRANSFERS : initiates
    USERS ||--o{ REFUNDS : initiates
    WALLETS ||--o{ PAYMENT_TRANSFERS : source_wallet
    WALLETS ||--o{ PAYMENT_TRANSFERS : destination_wallet
    PAYMENT_TRANSFERS ||--o{ REFUNDS : compensates
    LEDGER_TRANSACTIONS ||--o| PAYMENT_TRANSFERS : settles
    LEDGER_TRANSACTIONS ||--o| REFUNDS : settles_refund

    USERS {
        uuid id PK
        varchar email UK
        varchar status
    }
    WALLETS {
        uuid id PK
        uuid user_id FK
        varchar currency
        varchar status
        numeric balance
        timestamptz created_at
        timestamptz updated_at
    }
    IDEMPOTENCY_KEYS {
        uuid id PK
        uuid user_id FK
        varchar idempotency_key
        varchar operation_type
        varchar request_hash
        varchar status
        uuid resource_id
        integer response_status
        jsonb response_body
        timestamptz expires_at
        timestamptz created_at
        timestamptz updated_at
    }
    PAYMENT_TRANSFERS {
        uuid id PK
        uuid initiated_by_user_id FK
        uuid source_wallet_id FK
        uuid destination_wallet_id FK
        uuid ledger_transaction_id FK
        varchar idempotency_key
        numeric amount
        varchar currency
        varchar status
        varchar description
        timestamptz created_at
    }
    REFUNDS {
        uuid id PK
        uuid payment_transfer_id FK
        uuid ledger_transaction_id FK
        uuid initiated_by_user_id FK
        varchar idempotency_key
        numeric amount
        varchar currency
        varchar reason
        varchar status
        timestamptz created_at
    }
    LEDGER_TRANSACTIONS {
        uuid id PK
        varchar transaction_type
        uuid reference_id
        uuid original_transaction_id FK
        varchar currency
        timestamptz created_at
    }
```

### 5.3 Double-Entry Ledger Domain (`ledger`)

```mermaid
erDiagram
    WALLETS |o--|| LEDGER_ACCOUNTS : "one account per wallet"
    LEDGER_TRANSACTIONS ||--|{ LEDGER_ENTRIES : "balanced legs"
    LEDGER_ACCOUNTS ||--o{ LEDGER_ENTRIES : "posts to"
    LEDGER_TRANSACTIONS |o--o{ LEDGER_TRANSACTIONS : "reverses"

    WALLETS {
        uuid id PK
        uuid user_id FK
        varchar currency
        numeric balance
    }
    LEDGER_ACCOUNTS {
        uuid id PK
        uuid wallet_id FK
        varchar account_code UK
        varchar account_type
        varchar normal_balance
        varchar currency
        timestamptz created_at
    }
    LEDGER_TRANSACTIONS {
        uuid id PK
        varchar transaction_type
        uuid reference_id
        uuid original_transaction_id FK
        varchar currency
        varchar description
        timestamptz created_at
    }
    LEDGER_ENTRIES {
        uuid id PK
        uuid ledger_transaction_id FK
        uuid ledger_account_id FK
        varchar entry_type
        numeric amount
        varchar currency
        timestamptz created_at
    }
```

### 5.4 Fraud Domain (`fraud`)

```mermaid
erDiagram
    PAYMENT_TRANSFERS |o--o{ FRAUD_ASSESSMENTS : evaluated_for
    WALLETS ||--o{ FRAUD_ASSESSMENTS : source_wallet_assessed
    FRAUD_ASSESSMENTS ||--o{ FRAUD_ALERTS : triggers
    WALLETS ||--o{ FRAUD_ALERTS : targets
    USERS |o--o{ FRAUD_ALERTS : reviewed_by

    PAYMENT_TRANSFERS {
        uuid id PK
        uuid source_wallet_id FK
        uuid destination_wallet_id FK
        numeric amount
        varchar status
    }
    WALLETS {
        uuid id PK
        uuid user_id FK
        varchar status
    }
    USERS {
        uuid id PK
        varchar role
    }
    FRAUD_ASSESSMENTS {
        uuid id PK
        uuid payment_transfer_id FK
        uuid source_wallet_id FK
        varchar evaluation_stage
        varchar decision
        integer risk_score
        jsonb risk_factors
        timestamptz evaluated_at
    }
    FRAUD_ALERTS {
        uuid id PK
        uuid fraud_assessment_id FK
        uuid wallet_id FK
        uuid reviewed_by_user_id FK
        varchar alert_status
        varchar resolution_decision
        jsonb details
        timestamptz created_at
        timestamptz reviewed_at
    }
```

### 5.5 Messaging Domain (`messaging`)

```mermaid
erDiagram
    OUTBOX_EVENTS {
        uuid id PK
        varchar aggregate_type
        uuid aggregate_id
        varchar event_type
        jsonb payload
        varchar status
        uuid claim_token
        varchar locked_by
        timestamptz lease_expires_at
        integer retry_count
        timestamptz next_attempt_at
        timestamptz created_at
        timestamptz published_at
    }
    PROCESSED_EVENTS {
        uuid id PK
        uuid event_id
        varchar consumer_group
        varchar event_type
        timestamptz processed_at
    }
```

### 5.6 Notifications Domain (`notification`)

```mermaid
erDiagram
    USERS ||--o{ NOTIFICATIONS : receives

    USERS {
        uuid id PK
        varchar email UK
    }
    NOTIFICATIONS {
        uuid id PK
        uuid event_id
        uuid recipient_user_id FK
        varchar notification_type
        varchar channel
        varchar status
        jsonb payload
        integer attempt_count
        timestamptz created_at
        timestamptz sent_at
    }
```

### 5.7 Audit Domain (`audit`)

```mermaid
erDiagram
    USERS |o--o{ AUDIT_LOGS : performs

    USERS {
        uuid id PK
        varchar role
    }
    AUDIT_LOGS {
        uuid id PK
        uuid actor_user_id FK
        varchar actor_role
        varchar action
        varchar target_type
        uuid target_id
        uuid correlation_id
        varchar source_ip
        jsonb metadata
        timestamptz created_at
    }
```

---

## 6. Table Attributes and Proposed PostgreSQL Data Types

### 6.1 `users` (`auth`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `email` | `VARCHAR(255)` | `NOT NULL` | Normalized lowercase unique email |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | Argon2id or BCrypt encoded password |
| `full_name` | `VARCHAR(150)` | `NOT NULL` | Display name |
| `role` | `VARCHAR(32)` | `NOT NULL` | `USER`, `COMPLIANCE_ANALYST`, `ADMIN` |
| `status` | `VARCHAR(32)` | `NOT NULL` | `ACTIVE`, `LOCKED`, `DISABLED` |
| `failed_login_attempts` | `INTEGER` | `NOT NULL` | Default `0` (brute-force tracking: TBD) |
| `locked_until` | `TIMESTAMPTZ` | `NULL` | Temporary brute-force lockout expiration |
| `tokens_valid_after` | `TIMESTAMPTZ` | `NOT NULL` | User-wide access-token revocation cutoff |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Last update timestamp |

### 6.2 `refresh_token_families` (`auth`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key (also used as JWT `sid` claim; stable lock target) |
| `user_id` | `UUID` | `NOT NULL` | FK to `users.id` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Session start timestamp |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Absolute session family expiration (TBD) |
| `revoked_at` | `TIMESTAMPTZ` | `NULL` | Non-null once session or family is revoked |
| `revocation_reason` | `VARCHAR(64)` | `NULL` | Required when `revoked_at IS NOT NULL` (`LOGOUT`, `REUSE_DETECTED`, `USER_REVOKED`) |

### 6.3 `refresh_tokens` (`auth`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key (`UNIQUE (id, family_id)` supports same-family FK) |
| `family_id` | `UUID` | `NOT NULL` | FK to `refresh_token_families.id` |
| `token_hash` | `VARCHAR(128)` | `NOT NULL` | SHA-256 / HMAC-SHA-256 hash (raw token never stored) |
| `replaced_by_token_id` | `UUID` | `NULL` | Same-family self-FK `(replaced_by_token_id, family_id)` to `refresh_tokens(id, family_id)` |
| `issued_at` | `TIMESTAMPTZ` | `NOT NULL` | Token issuance timestamp |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Token TTL expiration (TBD) |
| `revoked_at` | `TIMESTAMPTZ` | `NULL` | Set upon rotation or explicit revocation |

### 6.4 `revoked_tokens` (`auth`, Proposed, TBD)

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `jti` | `UUID` | `NOT NULL` | Primary key (JWT unique `jti` claim) |
| `user_id` | `UUID` | `NOT NULL` | FK to `users.id` |
| `revoked_at` | `TIMESTAMPTZ` | `NOT NULL` | Timestamp of explicit logout/revocation |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Original JWT `exp` for safe purge scheduling |
| `reason` | `VARCHAR(64)` | `NULL` | Revocation reason |

### 6.5 `wallets` (`wallet`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key (locked via `SELECT ... FOR UPDATE`) |
| `user_id` | `UUID` | `NOT NULL` | FK to `users.id` |
| `currency` | `CHAR(3)` | `NOT NULL` | ISO-4217 code (supported currencies: TBD) |
| `status` | `VARCHAR(32)` | `NOT NULL` | `ACTIVE`, `FROZEN`, `CLOSED` |
| `balance` | `NUMERIC(19,4)` | `NOT NULL` | Materialized balance projection; default `0.0000` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Creation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Last balance/status update timestamp |

### 6.6 `payment_transfers` (`transfer`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `initiated_by_user_id` | `UUID` | `NOT NULL` | FK to `users.id` (owning sender initiating the transfer) |
| `source_wallet_id` | `UUID` | `NOT NULL` | FK to `wallets.id` |
| `destination_wallet_id` | `UUID` | `NOT NULL` | FK to `wallets.id` |
| `ledger_transaction_id` | `UUID` | `NOT NULL` | `UNIQUE` FK to `ledger_transactions.id` |
| `idempotency_key` | `VARCHAR(128)` | `NOT NULL` | Durable operation identity (`UNIQUE (initiated_by_user_id, idempotency_key)`) |
| `amount` | `NUMERIC(19,4)` | `NOT NULL` | Strictly positive transfer amount (no platform fees) |
| `currency` | `CHAR(3)` | `NOT NULL` | ISO-4217 currency matching both wallets and `ledger_transactions` |
| `status` | `VARCHAR(32)` | `NOT NULL` | `COMPLETED` (initial scope commits completed transfers) |
| `description` | `VARCHAR(255)` | `NULL` | Optional user description |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Commit timestamp |

### 6.7 `idempotency_keys` (`transfer`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `user_id` | `UUID` | `NOT NULL` | FK to `users.id` |
| `operation_type` | `VARCHAR(32)` | `NOT NULL` | `TRANSFER`, `REFUND`, `SIMULATED_FUNDING` |
| `idempotency_key` | `VARCHAR(128)` | `NOT NULL` | Client-supplied key (`UNIQUE (user_id, operation_type, idempotency_key)`) |
| `request_hash` | `VARCHAR(64)` | `NOT NULL` | SHA-256 hex digest of normalized request payload |
| `status` | `VARCHAR(32)` | `NOT NULL` | `IN_PROGRESS`, `COMPLETED` (single-TX rolls back failures cleanly) |
| `resource_id` | `UUID` | `NULL` | Logical ID of created `payment_transfers`, `refunds`, or funding `ledger_transactions` |
| `response_status` | `INTEGER` | `NULL` | Cached HTTP status snapshot (e.g., `201`) |
| `response_body` | `JSONB` | `NULL` | Cached JSON response body |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Response-cache retention deadline (retention duration: TBD) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Reservation timestamp |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | Completion timestamp |

### 6.8 `refunds` (`transfer`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `payment_transfer_id` | `UUID` | `NOT NULL` | FK to `payment_transfers.id` |
| `ledger_transaction_id` | `UUID` | `NOT NULL` | `UNIQUE` FK to compensating `ledger_transactions.id` |
| `initiated_by_user_id` | `UUID` | `NOT NULL` | FK to `users.id` (recipient returning funds or authorized analyst/admin) |
| `idempotency_key` | `VARCHAR(128)` | `NOT NULL` | Durable operation identity (`UNIQUE (initiated_by_user_id, idempotency_key)`) |
| `amount` | `NUMERIC(19,4)` | `NOT NULL` | Full or partial refund amount (`> 0`) |
| `currency` | `CHAR(3)` | `NOT NULL` | Matches original transfer currency |
| `reason` | `VARCHAR(255)` | `NULL` | Refund/reversal reason code or note |
| `status` | `VARCHAR(32)` | `NOT NULL` | `COMPLETED` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Commit timestamp |

### 6.9 `ledger_accounts` (`ledger`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `wallet_id` | `UUID` | `NULL` | FK to `wallets.id` (`NOT NULL` + `UNIQUE` for `USER_WALLET`; `NULL` for `SYSTEM_FUNDING`) |
| `account_code` | `VARCHAR(64)` | `NOT NULL` | Unique code (e.g., `SYS_FUNDING_USD`, `WLT_<uuid>`) |
| `account_type` | `VARCHAR(32)` | `NOT NULL` | `USER_WALLET` (Liability) or `SYSTEM_FUNDING` (Asset) |
| `normal_balance` | `VARCHAR(16)` | `NOT NULL` | `CREDIT` (for `USER_WALLET`) or `DEBIT` (for `SYSTEM_FUNDING`) |
| `currency` | `CHAR(3)` | `NOT NULL` | Account currency |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Creation timestamp |

### 6.10 `ledger_transactions` (`ledger`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `transaction_type` | `VARCHAR(32)` | `NOT NULL` | `TRANSFER`, `REFUND`, `SIMULATED_FUNDING` |
| `reference_id` | `UUID` | `NOT NULL` | `payment_transfers.id`, `refunds.id`, or funding operation UUID (`UNIQUE` with `transaction_type`) |
| `original_transaction_id` | `UUID` | `NULL` | Self-FK to `ledger_transactions.id` (`NOT NULL` for `REFUND`; `NULL` otherwise) |
| `currency` | `CHAR(3)` | `NOT NULL` | Transaction currency |
| `description` | `VARCHAR(255)` | `NULL` | Accounting memo |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Immutable posting timestamp |

### 6.11 `ledger_entries` (`ledger`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `ledger_transaction_id` | `UUID` | `NOT NULL` | FK to `ledger_transactions.id` |
| `ledger_account_id` | `UUID` | `NOT NULL` | FK to `ledger_accounts.id` |
| `entry_type` | `VARCHAR(16)` | `NOT NULL` | `DEBIT` or `CREDIT` |
| `amount` | `NUMERIC(19,4)` | `NOT NULL` | Strictly positive amount (`> 0`) |
| `currency` | `CHAR(3)` | `NOT NULL` | Must match `ledger_transactions.currency` and `ledger_accounts.currency` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Immutable posting timestamp |

### 6.12 `fraud_assessments` (`fraud`, Proposed, TBD)

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `payment_transfer_id` | `UUID` | `NULL` | FK to `payment_transfers.id` (`NOT NULL` for `ASYNC_SCORING`; `NULL` when `SYNC_PRECHECK` rolls back) |
| `source_wallet_id` | `UUID` | `NOT NULL` | FK to `wallets.id` |
| `evaluation_stage` | `VARCHAR(16)` | `NOT NULL` | `SYNC_PRECHECK` or `ASYNC_SCORING` |
| `decision` | `VARCHAR(16)` | `NOT NULL` | Standardized: `APPROVED`, `REVIEW`, `REJECTED` |
| `risk_score` | `INTEGER` | `NOT NULL` | Computed non-negative risk score (scale: TBD) |
| `risk_factors` | `JSONB` | `NOT NULL` | Triggered rules and velocity metrics snapshot |
| `evaluated_at` | `TIMESTAMPTZ` | `NOT NULL` | Evaluation timestamp |

### 6.13 `fraud_alerts` (`fraud`, Proposed, TBD)

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `fraud_assessment_id` | `UUID` | `NOT NULL` | FK to `fraud_assessments.id` |
| `wallet_id` | `UUID` | `NOT NULL` | FK to `wallets.id` |
| `reviewed_by_user_id` | `UUID` | `NULL` | FK to `users.id` (assigned `COMPLIANCE_ANALYST`) |
| `alert_status` | `VARCHAR(32)` | `NOT NULL` | `OPEN`, `IN_REVIEW`, `RESOLVED` |
| `resolution_decision` | `VARCHAR(16)` | `NULL` | `APPROVED`, `REJECTED` (required when `RESOLVED`) |
| `details` | `JSONB` | `NOT NULL` | Alert context and analyst notes metadata |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Alert creation timestamp |
| `reviewed_at` | `TIMESTAMPTZ` | `NULL` | Required when `alert_status = 'RESOLVED'` |

### 6.14 `outbox_events` (`messaging`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key (`event_id` published to Kafka) |
| `aggregate_type` | `VARCHAR(64)` | `NOT NULL` | e.g., `PAYMENT_TRANSFER`, `REFUND`, `WALLET`, `LEDGER_TRANSACTION` |
| `aggregate_id` | `UUID` | `NOT NULL` | Partition key / aggregate identifier |
| `event_type` | `VARCHAR(64)` | `NOT NULL` | e.g., `transfer.completed`, `refund.processed`, `wallet.funded` |
| `payload` | `JSONB` | `NOT NULL` | Event payload body |
| `status` | `VARCHAR(16)` | `NOT NULL` | `PENDING`, `PROCESSING`, `PUBLISHED`, `FAILED` |
| `claim_token` | `UUID` | `NULL` | Unique per-claim fencing UUID (`NOT NULL` only while `PROCESSING`) |
| `locked_by` | `VARCHAR(128)` | `NULL` | Pod/instance identifier holding lease (`NOT NULL` only while `PROCESSING`) |
| `lease_expires_at` | `TIMESTAMPTZ` | `NULL` | Lease recovery expiration (`NOT NULL` only while `PROCESSING`) |
| `retry_count` | `INTEGER` | `NOT NULL` | Default `0` |
| `next_attempt_at` | `TIMESTAMPTZ` | `NOT NULL` | Next scheduled retry timestamp |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Outbox insertion timestamp |
| `published_at` | `TIMESTAMPTZ` | `NULL` | Confirmed Kafka publication timestamp (`NOT NULL` only when `PUBLISHED`) |

### 6.15 `processed_events` (`messaging`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `event_id` | `UUID` | `NOT NULL` | Consumed `outbox_events.id` (logical reference) |
| `consumer_group` | `VARCHAR(64)` | `NOT NULL` | Consumer group identifier (`fraud`, `notification`, `audit`) |
| `event_type` | `VARCHAR(64)` | `NOT NULL` | Consumed event type |
| `processed_at` | `TIMESTAMPTZ` | `NOT NULL` | Commit timestamp inside the consumer's ACID transaction |

### 6.16 `notifications` (`notification`, Proposed, TBD)

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `event_id` | `UUID` | `NOT NULL` | Source Kafka event UUID (logical reference) |
| `recipient_user_id` | `UUID` | `NOT NULL` | FK to `users.id` |
| `notification_type` | `VARCHAR(64)` | `NOT NULL` | e.g., `TRANSFER_SENT`, `TRANSFER_RECEIVED`, `FRAUD_ALERT` |
| `channel` | `VARCHAR(32)` | `NOT NULL` | `EMAIL`, `SMS`, `IN_APP` (channels: TBD) |
| `status` | `VARCHAR(32)` | `NOT NULL` | `PENDING`, `SENT`, `FAILED` |
| `payload` | `JSONB` | `NOT NULL` | Template variables and delivery metadata |
| `attempt_count` | `INTEGER` | `NOT NULL` | Default `0` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Creation timestamp |
| `sent_at` | `TIMESTAMPTZ` | `NULL` | External delivery timestamp (`NOT NULL` when `status = 'SENT'`) |

### 6.17 `audit_logs` (`audit`, Core Planned (MVP))

| Column | PostgreSQL Type | Nullable | Notes |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `NOT NULL` | Primary key |
| `actor_user_id` | `UUID` | `NULL` | FK to `users.id` (`NULL` for system/anonymous failed login) |
| `actor_role` | `VARCHAR(32)` | `NULL` | `USER`, `COMPLIANCE_ANALYST`, `ADMIN`, `SYSTEM` |
| `action` | `VARCHAR(64)` | `NOT NULL` | e.g., `LOGIN_FAILED`, `TRANSFER_COMPLETED`, `WALLET_FROZEN` |
| `target_type` | `VARCHAR(64)` | `NOT NULL` | Target entity category |
| `target_id` | `UUID` | `NULL` | Target entity identifier |
| `correlation_id` | `UUID` | `NULL` | Request/trace correlation ID |
| `source_ip` | `VARCHAR(45)` | `NULL` | IPv4/IPv6 client address (retention/masking policy: TBD) |
| `metadata` | `JSONB` | `NOT NULL` | Sanitized event details (never raw secrets/passwords/tokens) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | Immutable audit timestamp |

---

## 7. Primary Keys and Foreign Keys

All financial and audit foreign keys use `ON DELETE RESTRICT` (never `ON DELETE CASCADE`) to prevent accidental deletion of referenced financial records. Where cross-table currency parity is enforced declaratively, composite unique keys `(id, currency)` and composite foreign keys `(fk_id, currency)` are supported (adoption of composite currency FKs vs. trigger/service enforcement: `TBD`).

| Child Table | Primary Key | Foreign Key Column(s) | Referenced Table(s) | Delete Rule |
| :--- | :--- | :--- | :--- | :--- |
| `users` | `id` | None | None | N/A |
| `refresh_token_families` | `id` | `user_id` | `users(id)` | `RESTRICT` |
| `refresh_tokens` | `id` | `family_id`, `(replaced_by_token_id, family_id)` | `refresh_token_families(id)`, `refresh_tokens(id, family_id)` | `RESTRICT` |
| `revoked_tokens` | `jti` | `user_id` | `users(id)` | `RESTRICT` |
| `wallets` | `id` | `user_id` | `users(id)` | `RESTRICT` |
| `payment_transfers` | `id` | `initiated_by_user_id`, `source_wallet_id`, `destination_wallet_id`, `ledger_transaction_id` | `users(id)`, `wallets(id)`, `wallets(id)`, `ledger_transactions(id)` | `RESTRICT` |
| `idempotency_keys` | `id` | `user_id` | `users(id)` (`resource_id` is logical polymorphic ref) | `RESTRICT` |
| `refunds` | `id` | `payment_transfer_id`, `ledger_transaction_id`, `initiated_by_user_id` | `payment_transfers(id)`, `ledger_transactions(id)`, `users(id)` | `RESTRICT` |
| `ledger_accounts` | `id` | `wallet_id` | `wallets(id)` (nullable only for `SYSTEM_FUNDING`) | `RESTRICT` |
| `ledger_transactions` | `id` | `original_transaction_id` | `ledger_transactions(id)` (nullable self-FK) | `RESTRICT` |
| `ledger_entries` | `id` | `ledger_transaction_id`, `ledger_account_id` | `ledger_transactions(id)`, `ledger_accounts(id)` | `RESTRICT` |
| `fraud_assessments` | `id` | `payment_transfer_id`, `source_wallet_id` | `payment_transfers(id)`, `wallets(id)` | `RESTRICT` |
| `fraud_alerts` | `id` | `fraud_assessment_id`, `wallet_id`, `reviewed_by_user_id` | `fraud_assessments(id)`, `wallets(id)`, `users(id)` | `RESTRICT` |
| `outbox_events` | `id` | None (`aggregate_id` is logical reference) | Logical aggregate ID | N/A |
| `processed_events` | `id` | None (`event_id` is logical reference to `outbox_events.id`) | Logical event ID | N/A |
| `notifications` | `id` | `recipient_user_id` (`event_id` is logical reference) | `users(id)` | `RESTRICT` |
| `audit_logs` | `id` | `actor_user_id` | `users(id)` (nullable for system/anonymous events) | `RESTRICT` |

---

## 8. Relationship Cardinalities and Optionality

| Parent Entity | Child Entity | Cardinality | Optionality & Business Semantics |
| :--- | :--- | :--- | :--- |
| `users` | `refresh_token_families` | `1 : 0..N` | A user has zero or more session families; every family belongs to one user. |
| `refresh_token_families` | `refresh_tokens` | `1 : 0..N` | A family holds rotated refresh tokens; every token belongs to one family. |
| `refresh_tokens` | `refresh_tokens` | `0..1 : 0..1` | Optional same-family self-reference (`replaced_by_token_id`) forming a linear non-branching chain. |
| `users` | `wallets` | `1 : 0..N` | A user owns zero or more wallets (multi-wallet/currency policy: TBD); every wallet has one owner. |
| `wallets` | `ledger_accounts` | `0..1 : 1` | Every `WALLET` maps to **exactly one** `USER_WALLET` ledger account; `SYSTEM_FUNDING` accounts have `wallet_id IS NULL`. |
| `users` | `payment_transfers` | `1 : 0..N` | An owning user initiates zero or more transfers. |
| `wallets` | `payment_transfers` | `1 : 0..N` | A wallet acts as `source_wallet_id` or `destination_wallet_id` across many transfers. |
| `ledger_transactions` | `payment_transfers` | `1 : 0..1` | Each transfer settles via one unique `ledger_transactions` row; a `ledger_transactions` row settles 0 or 1 transfer. |
| `payment_transfers` | `refunds` | `1 : 0..N` | A completed transfer has zero, one full, or multiple partial compensating refunds. |
| `ledger_transactions` | `refunds` | `1 : 0..1` | Each refund posts one unique compensating `ledger_transactions` row. |
| `users` | `refunds` | `1 : 0..N` | An authorized actor (recipient or compliance/admin) initiates zero or more refunds. |
| `ledger_transactions` | `ledger_transactions` | `0..1 : 0..N` | Optional self-FK (`original_transaction_id`) linking compensating refunds to the original transfer's `ledger_transactions` row. |
| `ledger_transactions` | `ledger_entries` | `1 : 2..N` | Every posted transaction contains at least two entries (at least one `DEBIT` and one `CREDIT`). |
| `ledger_accounts` | `ledger_entries` | `1 : 0..N` | An account accumulates zero or more immutable debit/credit entries over time. |
| `payment_transfers` | `fraud_assessments` | `0..1 : 0..N` | Sync rejections roll back transfers (`payment_transfer_id IS NULL`); completed transfers have sync and async assessments. |
| `wallets` | `fraud_assessments` | `1 : 0..N` | Every fraud assessment evaluates a source wallet. |
| `fraud_assessments` | `fraud_alerts` | `1 : 0..N` | High-risk assessments (`REVIEW` / `REJECTED`) raise zero or more compliance alerts. |
| `wallets` | `fraud_alerts` | `1 : 0..N` | Each alert targets one wallet. |
| `users` | `fraud_alerts` | `0..1 : 0..N` | Unreviewed alerts have `reviewed_by_user_id IS NULL`; resolved alerts reference the reviewing analyst. |
| `users` | `notifications` | `1 : 0..N` | A user receives zero or more recipient-specific notifications. |
| `users` | `audit_logs` | `0..1 : 0..N` | Most audit events reference `actor_user_id`; anonymous failed logins or system jobs use `NULL`. |

---

## 9. Unique Constraints and Check Constraints

### 9.1 Unique Constraints

| Table | Unique Constraint Columns | Purpose |
| :--- | :--- | :--- |
| `users` | `(email)` | Prevent duplicate account registrations (normalized lowercase). |
| `refresh_tokens` | `(token_hash)` | Guarantee unique token lookup and prevent hash collision. |
| `refresh_tokens` | `(id, family_id)` | Composite superkey enabling same-family self-FK enforcement on `replaced_by_token_id`. |
| `refresh_tokens` | `(replaced_by_token_id) WHERE replaced_by_token_id IS NOT NULL` | Prevent branching rotation chains (at most one predecessor per replacement token). |
| `refresh_tokens` | `(family_id) WHERE revoked_at IS NULL` | Enforce at most one active unrevoked refresh token per family at any instant. |
| `wallets` | `(user_id, currency)` (TBD) | Prevent duplicate wallets per currency if one-wallet-per-currency is enforced (multi-wallet policy: TBD). |
| `payment_transfers` | `(ledger_transaction_id)` | Enforce 1:1 linkage between a transfer and its ledger transaction. |
| `payment_transfers` | `(initiated_by_user_id, idempotency_key)` | Preserve durable transfer operation identity permanently beyond `idempotency_keys` cache expiry. |
| `idempotency_keys` | `(user_id, operation_type, idempotency_key)` | Atomic single-transaction duplicate request reservation and cached response replay. |
| `refunds` | `(ledger_transaction_id)` | Enforce 1:1 linkage between a refund and its compensating ledger transaction. |
| `refunds` | `(initiated_by_user_id, idempotency_key)` | Preserve durable refund operation identity permanently beyond `idempotency_keys` cache expiry. |
| `ledger_accounts` | `(account_code)` and partial `(wallet_id) WHERE wallet_id IS NOT NULL` | Enforce unique system account codes and at-most-one ledger account per wallet. |
| `ledger_transactions` | `(transaction_type, reference_id)` | Prevent duplicate ledger transactions for the same transfer, refund, or funding reference. |
| `processed_events` | `(event_id, consumer_group)` | Persistent Kafka consumer-group deduplication. |
| `notifications` | `(event_id, recipient_user_id, notification_type, channel)` | Recipient- and channel-specific notification deduplication. |

### 9.2 Single-Row Check Constraints

| Table | Proposed `CHECK` Constraints | Purpose |
| :--- | :--- | :--- |
| `users` | `role IN ('USER', 'COMPLIANCE_ANALYST', 'ADMIN')`, `status IN ('ACTIVE', 'LOCKED', 'DISABLED')`, `failed_login_attempts >= 0`, `updated_at >= created_at` | Restrict valid roles, account states, non-negative failure counters, and timestamp monotonicity. |
| `refresh_token_families` | `expires_at > created_at`, `(revoked_at IS NULL AND revocation_reason IS NULL) OR (revoked_at IS NOT NULL AND revocation_reason IS NOT NULL)` | Enforce valid expiration window and revocation reason completeness. |
| `refresh_tokens` | `expires_at > issued_at`, `replaced_by_token_id IS NULL OR (replaced_by_token_id <> id AND revoked_at IS NOT NULL)` | Enforce positive TTL, forbid self-replacement, and require replaced tokens to be marked revoked. |
| `revoked_tokens` | `expires_at >= revoked_at` | Ensure revoked access tokens carry valid expiration metadata. |
| `wallets` | `balance >= 0`, `status IN ('ACTIVE', 'FROZEN', 'CLOSED')`, `currency ~ '^[A-Z]{3}$'`, `updated_at >= created_at` | Guarantee non-negative customer balances, valid lifecycle states, ISO currency format, and timestamp order. |
| `payment_transfers` | `amount > 0`, `source_wallet_id <> destination_wallet_id`, `status IN ('COMPLETED')`, `currency ~ '^[A-Z]{3}$'` | Reject non-positive transfers, self-transfers, invalid states, and malformed currency codes. |
| `idempotency_keys` | `operation_type IN ('TRANSFER', 'REFUND', 'SIMULATED_FUNDING')`, `status IN ('IN_PROGRESS', 'COMPLETED')`, `expires_at > created_at`, `updated_at >= created_at`, `(status = 'IN_PROGRESS') OR (status = 'COMPLETED' AND resource_id IS NOT NULL AND response_status IS NOT NULL AND response_body IS NOT NULL)` | Enforce idempotency state machine, conditional completion fields, and expiration order. |
| `refunds` | `amount > 0`, `status IN ('COMPLETED')`, `currency ~ '^[A-Z]{3}$'` | Reject non-positive refunds and invalid states/currency codes. |
| `ledger_accounts` | `(account_type = 'USER_WALLET' AND normal_balance = 'CREDIT' AND wallet_id IS NOT NULL) OR (account_type = 'SYSTEM_FUNDING' AND normal_balance = 'DEBIT' AND wallet_id IS NULL)`, `currency ~ '^[A-Z]{3}$'` | Enforce account type, normal balance, and conditional `wallet_id` nullability in one constraint. |
| `ledger_transactions` | `(transaction_type = 'REFUND' AND original_transaction_id IS NOT NULL) OR (transaction_type IN ('TRANSFER', 'SIMULATED_FUNDING') AND original_transaction_id IS NULL)`, `currency ~ '^[A-Z]{3}$'` | Enforce valid transaction types and require `original_transaction_id` strictly for refunds. |
| `ledger_entries` | `amount > 0`, `entry_type IN ('DEBIT', 'CREDIT')`, `currency ~ '^[A-Z]{3}$'` | Require positive amounts, explicit debit/credit side, and valid currency code. |
| `fraud_assessments` | `evaluation_stage IN ('SYNC_PRECHECK', 'ASYNC_SCORING')`, `decision IN ('APPROVED', 'REVIEW', 'REJECTED')`, `risk_score >= 0`, `(evaluation_stage = 'SYNC_PRECHECK') OR (evaluation_stage = 'ASYNC_SCORING' AND payment_transfer_id IS NOT NULL)` | Standardize decisions and require transfer linkage for async post-commit evaluations. |
| `fraud_alerts` | `alert_status IN ('OPEN', 'IN_REVIEW', 'RESOLVED')`, `(alert_status = 'RESOLVED' AND resolution_decision IN ('APPROVED', 'REJECTED') AND reviewed_by_user_id IS NOT NULL AND reviewed_at IS NOT NULL) OR (alert_status IN ('OPEN', 'IN_REVIEW') AND resolution_decision IS NULL)` | Enforce alert review workflow and conditional resolution metadata. |
| `outbox_events` | `status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')`, `retry_count >= 0`, `(status = 'PROCESSING' AND claim_token IS NOT NULL AND locked_by IS NOT NULL AND lease_expires_at IS NOT NULL) OR (status <> 'PROCESSING' AND claim_token IS NULL AND locked_by IS NULL AND lease_expires_at IS NULL)`, `(status = 'PUBLISHED' AND published_at IS NOT NULL) OR (status <> 'PUBLISHED' AND published_at IS NULL)` | Enforce strict outbox state machine, lease field nullability, and publication timestamp parity. |
| `notifications` | `channel IN ('EMAIL', 'SMS', 'IN_APP')`, `status IN ('PENDING', 'SENT', 'FAILED')`, `attempt_count >= 0`, `(status = 'SENT' AND sent_at IS NOT NULL) OR (status <> 'SENT' AND sent_at IS NULL)` | Validate notification channels, states, retry counts, and sent timestamp parity. |
| `audit_logs` | `actor_role IS NULL OR actor_role IN ('USER', 'COMPLIANCE_ANALYST', 'ADMIN', 'SYSTEM')` | Restrict valid actor roles on audit records. |

---

## 10. Proposed Database Indexes

| Table | Proposed Index | Access Pattern Supported |
| :--- | :--- | :--- |
| `users` | `idx_users_email` (via `UNIQUE (email)`) | Login and registration lookup. |
| `refresh_token_families` | `idx_rtf_user_id` on `(user_id)` | Listing/revoking active session families for a user. |
| `refresh_tokens` | `idx_rt_family_active` (via partial `UNIQUE (family_id) WHERE revoked_at IS NULL`) | Enforcing single active token and fast lookup per family. |
| `revoked_tokens` | `idx_revoked_tokens_expires_at` on `(expires_at)` | Periodic purge of expired `jti` revocations. |
| `wallets` | `idx_wallets_user_id` on `(user_id)` | Fetching all wallets owned by a user. |
| `payment_transfers` | `idx_pt_source_created` on `(source_wallet_id, created_at DESC)` and `idx_pt_dest_created` on `(destination_wallet_id, created_at DESC)` | Paginated sender and receiver transaction history. |
| `idempotency_keys` | `idx_idem_expires_at` on `(expires_at)` | Scheduled cleanup of expired response-cache records. |
| `refunds` | `idx_refunds_transfer_id` on `(payment_transfer_id)` | Summing prior refunds under `payment_transfers` row lock. |
| `ledger_entries` | `idx_le_tx_id` on `(ledger_transaction_id)` and `idx_le_acct_created` on `(ledger_account_id, created_at DESC)` | Transaction leg retrieval, statement queries, and snapshot balance reconciliation. |
| `fraud_assessments` | `idx_fa_transfer_id` on `(payment_transfer_id)` and `idx_fa_wallet_eval` on `(source_wallet_id, evaluated_at DESC)` | Transfer risk lookup and wallet risk history. |
| `fraud_alerts` | `idx_falerts_open` on `(alert_status, created_at) WHERE alert_status IN ('OPEN', 'IN_REVIEW')` | Compliance analyst review queue queries. |
| `outbox_events` | `idx_outbox_pending` on `(next_attempt_at, created_at) WHERE status = 'PENDING'` | Fast `FOR UPDATE SKIP LOCKED` polling of ready pending events. |
| `outbox_events` | `idx_outbox_expired_leases` on `(lease_expires_at) WHERE status = 'PROCESSING'` | Fast isolated scan for expired processing-lease recovery without mixing with pending backlog. |
| `notifications` | `idx_notif_recipient_created` on `(recipient_user_id, created_at DESC)` | In-app notification inbox retrieval (if enabled: TBD). |
| `audit_logs` | `idx_audit_actor_created` on `(actor_user_id, created_at DESC)` and `idx_audit_corr_id` on `(correlation_id)` | Security/compliance investigations and correlation tracing. |

---

## 11. Financial Integrity Constraints and Transactional Enforcement

### 11.1 Limitations of Ordinary PostgreSQL `CHECK` Constraints

Ordinary PostgreSQL `CHECK` constraints operate strictly on **one row in isolation** within a single table. Therefore, PostgreSQL `CHECK` constraints **cannot**:

- Reject an empty `ledger_transactions` row with zero `ledger_entries`.
- Enforce `SUM(DEBIT amounts) == SUM(CREDIT amounts)` across multiple `ledger_entries` rows belonging to a `ledger_transaction_id`.
- Prevent appending extra `ledger_entries` rows into a previously committed `ledger_transaction_id`.
- Enforce `SUM(refunds.amount) <= payment_transfers.amount` across multiple partial `refunds` rows.
- Enforce `wallets.balance == SUM(CREDIT) - SUM(DEBIT)` across `wallets` and `ledger_entries`.

### 11.2 Required Transactional Enforcement Strategy

PayGuard enforces cross-row and multi-table financial invariants through coordinated ACID transactions, deterministic row locking, and commit-time database triggers:

1. **One Ledger Account Per Customer Wallet:**
   - Wallet creation in `WalletService` / `LedgerService` inserts the `wallets` row and its `USER_WALLET` `ledger_accounts` row (`normal_balance = 'CREDIT'`) inside the **same PostgreSQL ACID transaction**, backed by `UNIQUE (wallet_id) WHERE wallet_id IS NOT NULL` (and optionally a `DEFERRABLE INITIALLY DEFERRED` constraint trigger on `wallets` verifying ledger-account existence at commit: `TBD`). System accounts (`SYSTEM_FUNDING`, `normal_balance = 'DEBIT'`) explicitly allow `wallet_id IS NULL`.
2. **Preventing Empty, Unbalanced, or Post-Commit Modified Ledger Transactions:**
   - `LedgerService` creates `ledger_transactions` and all corresponding `ledger_entries` inside a single ACID transaction, validating `entry_count >= 2`, currency parity, and `SUM(DEBIT) == SUM(CREDIT)` before flush.
   - At the PostgreSQL layer, a **`CONSTRAINT TRIGGER ... DEFERRABLE INITIALLY DEFERRED`** on `ledger_transactions` and `ledger_entries` verifies at `COMMIT` time that every `ledger_transaction_id` has `COUNT(*) >= 2` entries and `SUM(DEBIT) == SUM(CREDIT)`.
   - To prevent additional entries from ever being inserted into an already-posted transaction after commit, a **`BEFORE INSERT` trigger on `ledger_entries`** verifies that the referenced `ledger_transactions` row was created in the **current database transaction** (`xmin = pg_current_xact_id()::text::xid`, or matching `txid`), while `UPDATE`, `DELETE`, and `TRUNCATE` privileges are revoked from `payguard_app`.
3. **Cross-Table Currency Consistency:**
   - `TransferService`, `RefundService`, and `LedgerService` validate identical ISO-4217 currency across source/destination `wallets`, `payment_transfers`, `refunds`, `ledger_accounts`, `ledger_transactions`, and `ledger_entries` inside the locked ACID transaction. Optionally, composite `(id, currency)` unique keys and composite foreign keys enforce currency equality declaratively in PostgreSQL (`TBD`).
4. **Transfer, Refund & Ledger Reference Integrity:**
   - `payment_transfers.ledger_transaction_id` and `refunds.ledger_transaction_id` are `UNIQUE` foreign keys ensuring 1:1 settlement linkage. For refunds, `RefundService` validates `ledger_transactions.original_transaction_id == payment_transfers.ledger_transaction_id` and `ledger_transactions.reference_id == refunds.id`.
5. **Cumulative Refund Limit & Refundable Balance Protection:**
   - `RefundService` acquires `SELECT ... FOR UPDATE` on the parent `payment_transfers` row first, then locks both participating `wallets` in ascending canonical ID order (`min(id)` then `max(id)`).
   - Inside that locked transaction, it enforces `already_refunded + requested_refund <= payment_transfers.amount` AND verifies the original recipient's wallet (`destination_wallet_id` of the original transfer) is `ACTIVE` and has `balance >= requested_refund` so `wallets.balance >= 0` is preserved.
6. **Customer Liability Accounts vs. Confirmed Simulated Wallet Funding:**
   - **Customer Wallet Accounts (`USER_WALLET`):** Platform liabilities (`normal_balance = 'CREDIT'`) backed by `wallets.balance >= 0`.
   - **System Funding Accounts (`SYSTEM_FUNDING`):** Asset accounts (`normal_balance = 'DEBIT'`, `wallet_id IS NULL`) representing the simulated funding source without a customer `balance >= 0` restriction.
   - **Confirmed Simulated Funding Mechanics:** Initial wallet funding executes via balanced double-entry postings (`DEBIT` `SYSTEM_FUNDING`, `CREDIT` `USER_WALLET` + atomic `wallets.balance` increment) inside `ledger_transactions` (`transaction_type = 'SIMULATED_FUNDING'`), without requiring an additional funding-request table in MVP.

---

## 12. Double-Entry Accounting Example

The examples below reflect PayGuard's initial scope (no platform fees) and positive `NUMERIC(19,4)` amounts paired with `DEBIT`/`CREDIT` legs.

### 12.1 Example A: Confirmed Simulated Initial Wallet Funding

Suppose Alice (`wallet_alice`) is initially funded with `200.0000 USD` from the platform's simulated funding account (`SYS_FUNDING_USD`, `SYSTEM_FUNDING`):

| Entry ID | Transaction ID | Ledger Account | Account Type | Normal Balance | Entry Type | Amount (USD) | Account Balance Impact |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `le_101` | `ltx_001` | `SYS_FUNDING_USD` | `SYSTEM_FUNDING` | `DEBIT` | `DEBIT` | `200.0000` | `+200.0000` (Asset debit) |
| `le_102` | `ltx_001` | `acct_alice_usd` (`wallet_alice`) | `USER_WALLET` | `CREDIT` | `CREDIT` | `200.0000` | `+200.0000` (Wallet projection `200.0000`) |

- **Total Debits:** `200.0000` | **Total Credits:** `200.0000` | **Balanced:** Yes

### 12.2 Example B: Wallet-to-Wallet Transfer and Compensating Partial Refund

1. **Transfer (`ltx_002`, `TRANSFER`):** Alice (`wallet_alice`) transfers `150.0000 USD` to Bob (`wallet_bob`, initial balance `0.0000`):

| Entry ID | Transaction ID | Ledger Account | Account Type | Entry Type | Amount (USD) | Resulting Wallet Projection |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `le_201` | `ltx_002` | `acct_alice_usd` (`wallet_alice`) | `USER_WALLET` | `DEBIT` | `150.0000` | `50.0000` |
| `le_202` | `ltx_002` | `acct_bob_usd` (`wallet_bob`) | `USER_WALLET` | `CREDIT` | `150.0000` | `150.0000` |

- **Total Debits:** `150.0000` | **Total Credits:** `150.0000` | **Balanced:** Yes

2. **Compensating Partial Refund (`ltx_003`, `REFUND`, `original_transaction_id = ltx_002`):** `50.0000 USD` is refunded back from Bob to Alice (original `ltx_002` entries remain untouched and sealed against post-commit inserts):

| Entry ID | Transaction ID | Ledger Account | Account Type | Entry Type | Amount (USD) | Resulting Wallet Projection |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `le_301` | `ltx_003` | `acct_bob_usd` (`wallet_bob`) | `USER_WALLET` | `DEBIT` | `50.0000` | `100.0000` |
| `le_302` | `ltx_003` | `acct_alice_usd` (`wallet_alice`) | `USER_WALLET` | `CREDIT` | `50.0000` | `100.0000` |

- **Total Debits:** `50.0000` | **Total Credits:** `50.0000` | **Balanced:** Yes
- **Reconciliation Check (`REPEATABLE READ` snapshot):** `acct_alice_usd` (`SUM(CREDIT) 250.0000 - SUM(DEBIT) 150.0000 = 100.0000 == wallet_alice.balance`); `acct_bob_usd` (`150.0000 - 50.0000 = 100.0000 == wallet_bob.balance`).

---

## 13. Idempotency and Concurrency Design

### 13.1 Single-Transaction Idempotency Reservation & `READ COMMITTED` Mechanics

PayGuard uses **single-transaction idempotency reservation** inside the financial ACID transaction (replacing two-phase `REQUIRES_NEW` reservation):

1. Inside the transaction, execute `INSERT INTO idempotency_keys (id, user_id, operation_type, idempotency_key, request_hash, status, expires_at, created_at, updated_at) VALUES (..., 'IN_PROGRESS', ...) ON CONFLICT (user_id, operation_type, idempotency_key) DO NOTHING`.
2. **Concurrent `ON CONFLICT DO NOTHING` Behavior under `READ COMMITTED`:**
   - If Transaction A inserted the key and has **not yet committed**, PostgreSQL holds an index lock on `(user_id, operation_type, idempotency_key)`.
   - Concurrent Transaction B attempting `INSERT ... ON CONFLICT DO NOTHING` with the same key **blocks on the unique index** until Transaction A either commits or rolls back.
   - If Transaction A **commits** (`status = 'COMPLETED'`), Transaction B wakes up, `ON CONFLICT DO NOTHING` returns `0` inserted rows, and Transaction B executes a subsequent `SELECT` under `READ COMMITTED` that immediately observes Transaction A's committed `COMPLETED` row, validates `request_hash`, and returns the stored `response_status`/`response_body` without touching `wallets` or `ledger_entries`.
   - If Transaction A **rolls back**, Transaction B wakes up, inserts `1` row, and executes the payment cleanly.
3. **Deterministic Business Rejections vs. Transient Failures vs. Unknown Outcomes:**
   - **Deterministic Business Rejections (`INSUFFICIENT_FUNDS`, `WALLET_FROZEN`, `FRAUD_REJECTED`, `OWNERSHIP_DENIED`):** The single-transaction rollback reverts `idempotency_keys` alongside all financial writes (`audit_logs` / `fraud_assessments` persist via `REQUIRES_NEW`). Clients must **not** automatically retry `4xx` business rejections.
   - **Transient Failures (`40P01` deadlock, `55P03` lock timeout, pre-commit crash):** Transaction and `idempotency_keys` roll back cleanly; bounded retries with the original `Idempotency-Key` are safe.
   - **Unknown Commit Outcomes (timeout or crash after `COMMIT`):** `idempotency_keys (COMPLETED)` and the financial transfer are durably committed; retrying with the original `Idempotency-Key` replays the cached response safely.
4. **Durable Operation Identity Beyond Cache Expiration:**
   - `idempotency_keys` serves as a bounded-retention HTTP response cache (`expires_at`: `TBD`).
   - To prevent duplicate financial execution if a delayed retry arrives **after** `idempotency_keys` cleanup, `payment_transfers` and `refunds` permanently retain `UNIQUE (initiated_by_user_id, idempotency_key)`. Any post-TTL duplicate submission is still blocked by PostgreSQL uniqueness and must be reconciled via read-only transfer/refund history queries.

### 13.2 Concurrency & Deduplication Summary

| Table | Concurrency / Deduplication Mechanism | Purpose |
| :--- | :--- | :--- |
| `idempotency_keys` | Single-TX `INSERT ... ON CONFLICT DO NOTHING` + `SELECT` under `READ COMMITTED` | Prevents duplicate execution and serves cached replay responses within `expires_at`. |
| `payment_transfers`, `refunds` | `UNIQUE (initiated_by_user_id, idempotency_key)` | Preserves durable operation identity permanently after `idempotency_keys` pruning. |
| `wallets` | `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`) in canonical order `min(id)` then `max(id)` | Prevents lost updates and double-spending; reduces deadlock risk on bidirectional transfers. |
| `payment_transfers` (refund lock) | `SELECT ... FOR UPDATE` on parent transfer prior to locking `wallets` (`min`, `max`) | Serializes concurrent full/partial refunds and enforces cumulative refund cap and refundable balance. |
| `refresh_token_families` | `SELECT ... FOR UPDATE` on dedicated parent family row | Serializes concurrent refresh rotations and reuse-detection revocations. |
| `outbox_events` | Short claim TX (`FOR UPDATE SKIP LOCKED`), unique `claim_token`, `lease_expires_at`, bounded backoff | Prevents multi-pod duplicate publishing without holding DB locks during Kafka network I/O; guarantees at-least-once delivery. |
| `processed_events` | `INSERT ... ON CONFLICT (event_id, consumer_group) DO NOTHING` in same TX as consumer DB writes | Guarantees consumer deduplication and domain side effects commit atomically. |
| `notifications` | `UNIQUE (event_id, recipient_user_id, notification_type, channel)` | Prevents cross-recipient collisions on multi-recipient transfer events. |

---

## 14. Data Retention and Immutability Requirements

| Table(s) | Mutability Class | Retention / Archival Policy | Runtime DB Role Privileges (`payguard_app`) |
| :--- | :--- | :--- | :--- |
| `ledger_transactions`, `ledger_entries` | **Strictly Append-Only** | Long-term financial retention & future partitioning/archival (`TBD`) | `SELECT`, `INSERT` only (`UPDATE`, `DELETE`, `TRUNCATE` denied; post-commit entry inserts blocked by trigger) |
| `payment_transfers`, `refunds` | **Immutable Once Committed** | Retained permanently with ledger history (`TBD`) | `SELECT`, `INSERT` only (durable operation identity preserved) |
| `audit_logs` | **Strictly Append-Only** | Security/compliance retention window & cold archival (`TBD`) | `SELECT`, `INSERT` only (`UPDATE`, `DELETE`, `TRUNCATE` denied) |
| `fraud_assessments`, `fraud_alerts` | Append-only assessments; alert workflow updates | Retention aligned with transfer/compliance policy (`TBD`) | `SELECT`, `INSERT`, `UPDATE` (on `fraud_alerts` workflow fields) |
| `users`, `wallets`, `ledger_accounts` | Mutable lifecycle/projection state | Retained while account active + post-closure retention (`TBD`) | `SELECT`, `INSERT`, `UPDATE` (no physical `DELETE`) |
| `refresh_token_families`, `refresh_tokens`, `revoked_tokens` | Mutable revocation state | Purge expired/revoked tokens after retention grace period (`TBD`) | `SELECT`, `INSERT`, `UPDATE`, `DELETE` (cleanup job only: TBD) |
| `idempotency_keys` | Mutable until `COMPLETED` (within single TX) | Bounded response-cache retention (`expires_at`: TBD), then purged | `SELECT`, `INSERT`, `UPDATE`, `DELETE` (expiry cleanup) |
| `outbox_events`, `processed_events`, `notifications` | Mutable delivery status / deduplication log | Archive or purge `PUBLISHED` outbox and old `processed_events` after retention window (`TBD`) | `SELECT`, `INSERT`, `UPDATE`, `DELETE` (retention cleanup) |

---

## 15. Outstanding Database Design Decisions

With core MVP structural relationships, single-transaction idempotency, dedicated family locking, simulated funding via `SYSTEM_FUNDING`, and ledger constraints resolved, the following operational parameters and optional schemas remain **TBD**:

1. **UUID Generation Strategy:** Choose between application-generated `UUIDv7` (time-ordered for B-tree insert locality) vs. `UUIDv4`.
2. **Wallet Currency Registry & Multi-Wallet Scope:** Define supported ISO-4217 currencies, minor-unit scale validation rules, and whether `UNIQUE (user_id, currency)` limits users to one wallet per currency.
3. **Retention Windows & Purge Cadence:** Finalize `idempotency_keys.expires_at` duration, `refresh_token_families` / `refresh_tokens` TTLs, and archival/purge windows for `outbox_events`, `processed_events`, `revoked_tokens`, `ledger_entries`, and `audit_logs`.
4. **Operational Thresholds:** Finalize brute-force lockout counts (`failed_login_attempts`), outbox `leaseDuration` and `max_outbox_retries`, `lock_timeout` / `statement_timeout`, and reconciliation job cadence.
5. **Composite Currency Foreign Keys vs. Trigger Enforcement:** Decide whether to adopt composite `(id, currency)` foreign keys in Flyway DDL alongside service-layer currency validation.
6. **Optional Table Approvals:** Finalize adoption and exact column schemas for `revoked_tokens` (explicit `jti` table vs. session/user cutoffs), `fraud_assessments`, `fraud_alerts`, and `notifications` (plus future non-MVP `funding_requests` if an approval workflow is ever added).
