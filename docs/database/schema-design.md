# PayGuard - Physical PostgreSQL Database Schema Design

> [!NOTE]
> **Implementation Status:** All physical PostgreSQL specifications below are **Planned** or **Proposed (TBD)** based on `README.md`, `docs/architecture/system-design.md`, and `docs/database/er-diagram.md`. No executable Flyway SQL migration scripts or JPA entities exist yet. Unresolved operational thresholds, currency registries, retention periods, and optional table approvals remain **TBD**.

---

## 1. Database Design Overview

This document translates PayGuard's logical ERD (`docs/database/er-diagram.md`) and system architecture (`docs/architecture/system-design.md`) into an implementation-oriented physical **PostgreSQL** specification for **Java 25**, **Spring Boot 4.x**, **Spring Data JPA / Hibernate**, **Flyway**, and **Testcontainers**.

Core design stance:

- **PostgreSQL as Financial Source of Truth:** Authoritative ledger accounting, materialized wallet balance projections, single-transaction idempotency reservations, refresh-family locks, outbox leases, and consumer deduplication all reside in PostgreSQL.
- **Database vs. Application Boundary:** Structural integrity, zero-sum ledger sealing, currency parity, and immutability are enforced at the PostgreSQL layer, while auth/RBAC, ownership checks, currency scale rules, and synchronous fraud logic are enforced in the application layer.
- **No Executable Code Here:** This specification defines column contracts, constraints, indexes, triggers, roles, and migration ordering without generating executable Flyway `.sql` files or Java entity classes.

---

## 2. PostgreSQL Naming Conventions

| Object Type | Convention | Example |
| :--- | :--- | :--- |
| **Tables** | Plural `snake_case` | `payment_transfers`, `ledger_entries` |
| **Columns** | Singular `snake_case` | `source_wallet_id`, `created_at` |
| **Primary Keys** | `pk_<table>` (`id`, except `jti` on `revoked_tokens`) | `pk_payment_transfers` |
| **Foreign Keys** | `fk_<child>_<col>_<parent>` | `fk_le_tx_id_ledger_transactions` |
| **Unique Constraints** | `uq_<table>_<columns>` | `uq_idem_user_op_key` |
| **Check Constraints** | `chk_<table>_<rule>` | `chk_wallets_non_negative_balance` |
| **Indexes / Partial Indexes** | `idx_<table>_<purpose>` | `idx_outbox_pending`, `idx_outbox_expired_leases` |
| **Triggers / Functions** | `trg_<table>_<action>` / `fn_<purpose>` | `trg_le_prevent_mutation`, `fn_verify_posted_ledger_tx` |

---

## 3. Database Schemas and Module Ownership

- **Physical Schema Strategy:** Initial MVP tables may reside in a single application schema (e.g., `payguard` or `public`; final schema name vs. schema-per-module isolation: `TBD`), with Flyway metadata tracked in `flyway_schema_history`.
- **Module Ownership:** Each table is owned exclusively by one modular monolith package (`auth`, `wallet`, `transfer`, `ledger`, `fraud`, `messaging`, `notification`, `audit`). Cross-module JPA entity associations and cross-module SQL joins in runtime queries are prohibited.
- **Table Status Alignment:** All 17 tables from `er-diagram.md` retain their documented status (`Core Planned (MVP)` vs. `Proposed (TBD)` for `revoked_tokens`, `fraud_assessments`, `fraud_alerts`, and `notifications`).

---

## 4. PostgreSQL Data Types and Java Type Mappings

| Logical Type | PostgreSQL Physical Type | Java 25 / Hibernate Mapping | Notes |
| :--- | :--- | :--- | :--- |
| **Identifier** | `UUID` | `java.util.UUID` | Generation strategy (`UUIDv7` vs. `UUIDv4`): `TBD` |
| **Money / Balance** | `NUMERIC(19,4)` | `java.math.BigDecimal` | Exact fixed-point; Hibernate `precision = 19, scale = 4` |
| **Currency Code** | `CHAR(3)` | `String` or `CurrencyCode` value object | Uppercase ISO-4217 (`^[A-Z]{3}$`); allowed currencies: `TBD` |
| **Timestamp** | `TIMESTAMPTZ` | `java.time.Instant` | Normalized UTC; Hibernate `jdbc.time_zone = UTC` |
| **Enums / Statuses** | `VARCHAR(16..32)` | Java `enum` (`@Enumerated(EnumType.STRING)`) | Avoid PostgreSQL native `ENUM` to keep Flyway migrations reversible/simple |
| **Short Text / Hashes** | `VARCHAR(n)` | `String` | Explicit bounded lengths (`45` for IPv6, `64` SHA-256 hex, `128..255` text) |
| **Structured Metadata** | `JSONB` | `JsonNode` or typed DTO (`@JdbcTypeCode(SqlTypes.JSON)`) | Only for `payload`, `response_body`, `risk_factors`, `details`, `metadata` |
| **Counters / Status Codes** | `INTEGER` / `BOOLEAN` | `int` / `Integer` / `boolean` | Non-negative checks applied to counters |

---

## 5. Detailed Column Definitions for All 17 Documented Tables

Columns below reflect physical types, nullability, and defaults for every table in `er-diagram.md`.

### 5.1 `users` (`auth`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `email VARCHAR(255) NOT NULL`
- `password_hash VARCHAR(255) NOT NULL`
- `full_name VARCHAR(150) NOT NULL`
- `role VARCHAR(32) NOT NULL`
- `status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'`
- `failed_login_attempts INTEGER NOT NULL DEFAULT 0`
- `locked_until TIMESTAMPTZ NULL`
- `tokens_valid_after TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.2 `refresh_token_families` (`auth`, Core Planned (MVP))

- `id UUID NOT NULL` (PK, also JWT `sid`)
- `user_id UUID NOT NULL` (FK -> `users(id)`)
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `expires_at TIMESTAMPTZ NOT NULL`
- `revoked_at TIMESTAMPTZ NULL`
- `revocation_reason VARCHAR(64) NULL`

### 5.3 `refresh_tokens` (`auth`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `family_id UUID NOT NULL` (FK -> `refresh_token_families(id)`)
- `token_hash VARCHAR(128) NOT NULL`
- `replaced_by_token_id UUID NULL` (composite same-family FK `(replaced_by_token_id, family_id)` -> `refresh_tokens(id, family_id)`)
- `issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `expires_at TIMESTAMPTZ NOT NULL`
- `revoked_at TIMESTAMPTZ NULL`

### 5.4 `revoked_tokens` (`auth`, Proposed (TBD))

- `jti UUID NOT NULL` (PK)
- `user_id UUID NOT NULL` (FK -> `users(id)`)
- `revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `expires_at TIMESTAMPTZ NOT NULL`
- `reason VARCHAR(64) NULL`

### 5.5 `wallets` (`wallet`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `user_id UUID NOT NULL` (FK -> `users(id)`)
- `currency CHAR(3) NOT NULL`
- `status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'`
- `balance NUMERIC(19,4) NOT NULL DEFAULT 0.0000`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.6 `payment_transfers` (`transfer`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `initiated_by_user_id UUID NOT NULL` (FK -> `users(id)`)
- `source_wallet_id UUID NOT NULL` (FK -> `wallets(id)`, composite currency FK)
- `destination_wallet_id UUID NOT NULL` (FK -> `wallets(id)`, composite currency FK)
- `ledger_transaction_id UUID NOT NULL` (unique FK -> `ledger_transactions(id)`, composite currency FK)
- `idempotency_key VARCHAR(128) NOT NULL`
- `amount NUMERIC(19,4) NOT NULL`
- `currency CHAR(3) NOT NULL`
- `status VARCHAR(32) NOT NULL DEFAULT 'COMPLETED'`
- `description VARCHAR(255) NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.7 `idempotency_keys` (`transfer`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `user_id UUID NOT NULL` (FK -> `users(id)`)
- `operation_type VARCHAR(32) NOT NULL`
- `idempotency_key VARCHAR(128) NOT NULL`
- `request_hash VARCHAR(64) NOT NULL`
- `status VARCHAR(32) NOT NULL` (`'IN_PROGRESS'` during open TX, must reach `'COMPLETED'` before commit)
- `resource_id UUID NULL`
- `response_status INTEGER NULL`
- `response_body JSONB NULL`
- `expires_at TIMESTAMPTZ NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.8 `refunds` (`transfer`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `payment_transfer_id UUID NOT NULL` (FK -> `payment_transfers(id)`, composite currency FK)
- `ledger_transaction_id UUID NOT NULL` (unique FK -> `ledger_transactions(id)`, composite currency FK)
- `initiated_by_user_id UUID NOT NULL` (FK -> `users(id)`)
- `idempotency_key VARCHAR(128) NOT NULL`
- `amount NUMERIC(19,4) NOT NULL`
- `currency CHAR(3) NOT NULL`
- `reason VARCHAR(255) NULL`
- `status VARCHAR(32) NOT NULL DEFAULT 'COMPLETED'`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.9 `ledger_accounts` (`ledger`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `wallet_id UUID NULL` (FK -> `wallets(id)`, composite currency FK)
- `account_code VARCHAR(64) NOT NULL`
- `account_type VARCHAR(32) NOT NULL` (`'USER_WALLET'`, `'SYSTEM_FUNDING'`)
- `normal_balance VARCHAR(16) NOT NULL` (`'CREDIT'`, `'DEBIT'`)
- `currency CHAR(3) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.10 `ledger_transactions` (`ledger`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `transaction_type VARCHAR(32) NOT NULL` (`'TRANSFER'`, `'REFUND'`, `'SIMULATED_FUNDING'`)
- `reference_id UUID NOT NULL`
- `original_transaction_id UUID NULL` (self-FK -> `ledger_transactions(id)`, composite currency FK)
- `initiated_by_user_id UUID NULL` (FK -> `users(id)`; `NOT NULL` for `'SIMULATED_FUNDING'`, optional/NULL otherwise)
- `idempotency_key VARCHAR(128) NULL` (`NOT NULL` for `'SIMULATED_FUNDING'` durable funding identity; `NULL` otherwise)
- `currency CHAR(3) NOT NULL`
- `posting_status VARCHAR(16) NOT NULL DEFAULT 'PENDING'` (`'PENDING'` -> `'POSTED'` explicit seal)
- `posted_at TIMESTAMPTZ NULL`
- `description VARCHAR(255) NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.11 `ledger_entries` (`ledger`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `ledger_transaction_id UUID NOT NULL` (FK -> `ledger_transactions(id)`, composite currency FK)
- `ledger_account_id UUID NOT NULL` (FK -> `ledger_accounts(id)`, composite currency FK)
- `entry_type VARCHAR(16) NOT NULL` (`'DEBIT'`, `'CREDIT'`)
- `amount NUMERIC(19,4) NOT NULL`
- `currency CHAR(3) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.12 `fraud_assessments` (`fraud`, Proposed (TBD))

- `id UUID NOT NULL` (PK)
- `payment_transfer_id UUID NULL` (FK -> `payment_transfers(id)`)
- `source_wallet_id UUID NOT NULL` (FK -> `wallets(id)`)
- `evaluation_stage VARCHAR(16) NOT NULL` (`'SYNC_PRECHECK'`, `'ASYNC_SCORING'`)
- `decision VARCHAR(16) NOT NULL` (`'APPROVED'`, `'REVIEW'`, `'REJECTED'`)
- `risk_score INTEGER NOT NULL`
- `risk_factors JSONB NOT NULL`
- `evaluated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.13 `fraud_alerts` (`fraud`, Proposed (TBD))

- `id UUID NOT NULL` (PK)
- `fraud_assessment_id UUID NOT NULL` (FK -> `fraud_assessments(id)`)
- `wallet_id UUID NOT NULL` (FK -> `wallets(id)`)
- `reviewed_by_user_id UUID NULL` (FK -> `users(id)`)
- `alert_status VARCHAR(32) NOT NULL DEFAULT 'OPEN'` (`'OPEN'`, `'IN_REVIEW'`, `'RESOLVED'`)
- `resolution_decision VARCHAR(16) NULL` (`'APPROVED'`, `'REJECTED'`)
- `details JSONB NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `reviewed_at TIMESTAMPTZ NULL`

### 5.14 `outbox_events` (`messaging`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `aggregate_type VARCHAR(64) NOT NULL`
- `aggregate_id UUID NOT NULL`
- `event_type VARCHAR(64) NOT NULL`
- `payload JSONB NOT NULL`
- `status VARCHAR(16) NOT NULL DEFAULT 'PENDING'`
- `claim_token UUID NULL`
- `locked_by VARCHAR(128) NULL`
- `lease_expires_at TIMESTAMPTZ NULL`
- `retry_count INTEGER NOT NULL DEFAULT 0`
- `next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `published_at TIMESTAMPTZ NULL`

### 5.15 `processed_events` (`messaging`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `event_id UUID NOT NULL`
- `consumer_group VARCHAR(64) NOT NULL`
- `event_type VARCHAR(64) NOT NULL`
- `processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

### 5.16 `notifications` (`notification`, Proposed (TBD))

- `id UUID NOT NULL` (PK)
- `event_id UUID NOT NULL`
- `recipient_user_id UUID NOT NULL` (FK -> `users(id)`)
- `notification_type VARCHAR(64) NOT NULL`
- `channel VARCHAR(32) NOT NULL` (`'EMAIL'`, `'SMS'`, `'IN_APP'`)
- `status VARCHAR(32) NOT NULL DEFAULT 'PENDING'`
- `payload JSONB NOT NULL`
- `attempt_count INTEGER NOT NULL DEFAULT 0`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `sent_at TIMESTAMPTZ NULL`

### 5.17 `audit_logs` (`audit`, Core Planned (MVP))

- `id UUID NOT NULL` (PK)
- `actor_user_id UUID NULL` (FK -> `users(id)`)
- `actor_role VARCHAR(32) NULL`
- `action VARCHAR(64) NOT NULL`
- `target_type VARCHAR(64) NOT NULL`
- `target_id UUID NULL`
- `correlation_id UUID NULL`
- `source_ip VARCHAR(45) NULL`
- `metadata JSONB NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`

---

## 6. Primary Keys, Foreign Keys and Unique Constraints

- **Referential Delete Rule:** All physical foreign keys use `ON DELETE RESTRICT`.
- **Single-Column PKs:** `id` on all tables except `revoked_tokens(jti)`.
- **Key Physical Foreign Keys:**
  - Auth: `refresh_token_families(user_id) -> users(id)`, `refresh_tokens(family_id) -> refresh_token_families(id)`, `refresh_tokens(replaced_by_token_id, family_id) -> refresh_tokens(id, family_id)`, `revoked_tokens(user_id) -> users(id)`.
  - Wallet/Transfer: `wallets(user_id) -> users(id)`, `idempotency_keys(user_id) -> users(id)`, `payment_transfers(initiated_by_user_id) -> users(id)`, `refunds(initiated_by_user_id) -> users(id)` (plus composite currency FKs in Section 8).
  - Ledger/Fraud/Notification/Audit: `ledger_transactions(initiated_by_user_id) -> users(id)`, `fraud_assessments(payment_transfer_id, source_wallet_id)`, `fraud_alerts(fraud_assessment_id, wallet_id, reviewed_by_user_id)`, `notifications(recipient_user_id)`, `audit_logs(actor_user_id)`.
- **Unique Constraints:**
  - `users`: `UNIQUE (email)`
  - `refresh_tokens`: `UNIQUE (token_hash)`, `UNIQUE (id, family_id)`, partial `UNIQUE (replaced_by_token_id) WHERE replaced_by_token_id IS NOT NULL`, partial `UNIQUE (family_id) WHERE revoked_at IS NULL`
  - `wallets`: `UNIQUE (id, currency)` (composite FK target); `(user_id, currency)` uniqueness: `TBD`
  - `payment_transfers`: `UNIQUE (ledger_transaction_id)`, `UNIQUE (initiated_by_user_id, idempotency_key)`, `UNIQUE (id, currency)`
  - `idempotency_keys`: `UNIQUE (user_id, operation_type, idempotency_key)`
  - `refunds`: `UNIQUE (ledger_transaction_id)`, `UNIQUE (initiated_by_user_id, idempotency_key)`
  - `ledger_accounts`: `UNIQUE (account_code)`, partial `UNIQUE (wallet_id) WHERE wallet_id IS NOT NULL`, `UNIQUE (id, currency)`
  - `ledger_transactions`: `UNIQUE (transaction_type, reference_id)`, `UNIQUE (id, currency)`, partial `UNIQUE (initiated_by_user_id, idempotency_key) WHERE transaction_type = 'SIMULATED_FUNDING'`
  - `processed_events`: `UNIQUE (event_id, consumer_group)`
  - `notifications`: `UNIQUE (event_id, recipient_user_id, notification_type, channel)`

---

## 7. CHECK Constraints, Default Values and Conditional Nullability

### 7.1 PostgreSQL `CHECK` Constraint `NULL` Semantics

In SQL three-valued logic, a PostgreSQL `CHECK` constraint fails **only** when its predicate evaluates to `FALSE`; both `TRUE` and `UNKNOWN` (caused by comparing a `NULL` column with `=`, `<>`, or `IN`) **silently pass**!

- Every conditional rule involving nullable columns must therefore assert explicit `IS NULL` or `IS NOT NULL` checks alongside value comparisons (for example, `resolution_decision IS NOT NULL AND resolution_decision IN ('APPROVED', 'REJECTED')` rather than `resolution_decision IN (...)` alone).

### 7.2 Table Check & Conditional Nullability Matrix

| Table | Enforced `CHECK` Expressions |
| :--- | :--- |
| `users` | `role IN ('USER', 'COMPLIANCE_ANALYST', 'ADMIN')`; `status IN ('ACTIVE', 'LOCKED', 'DISABLED')`; `failed_login_attempts >= 0`; `updated_at >= created_at` |
| `refresh_token_families` | `expires_at > created_at`; `(revoked_at IS NULL AND revocation_reason IS NULL) OR (revoked_at IS NOT NULL AND revocation_reason IS NOT NULL)` |
| `refresh_tokens` | `expires_at > issued_at`; `replaced_by_token_id IS NULL OR (replaced_by_token_id <> id AND revoked_at IS NOT NULL)` |
| `revoked_tokens` | `expires_at >= revoked_at` |
| `wallets` | `balance >= 0`; `status IN ('ACTIVE', 'FROZEN', 'CLOSED')`; `currency ~ '^[A-Z]{3}$'`; `updated_at >= created_at` |
| `payment_transfers` | `amount > 0`; `source_wallet_id <> destination_wallet_id`; `status IN ('COMPLETED')`; `currency ~ '^[A-Z]{3}$'` |
| `idempotency_keys` | `operation_type IN ('TRANSFER', 'REFUND', 'SIMULATED_FUNDING')`; `status IN ('IN_PROGRESS', 'COMPLETED')`; `expires_at > created_at`; `updated_at >= created_at`; `(status = 'IN_PROGRESS' AND resource_id IS NULL AND response_status IS NULL AND response_body IS NULL) OR (status = 'COMPLETED' AND resource_id IS NOT NULL AND response_status IS NOT NULL AND response_body IS NOT NULL)` |
| `refunds` | `amount > 0`; `status IN ('COMPLETED')`; `currency ~ '^[A-Z]{3}$'` |
| `ledger_accounts` | `(account_type = 'USER_WALLET' AND normal_balance = 'CREDIT' AND wallet_id IS NOT NULL) OR (account_type = 'SYSTEM_FUNDING' AND normal_balance = 'DEBIT' AND wallet_id IS NULL)`; `currency ~ '^[A-Z]{3}$'` |
| `ledger_transactions` | `transaction_type IN ('TRANSFER', 'REFUND', 'SIMULATED_FUNDING')`; `(transaction_type = 'REFUND' AND original_transaction_id IS NOT NULL) OR (transaction_type IN ('TRANSFER', 'SIMULATED_FUNDING') AND original_transaction_id IS NULL)`; `(transaction_type = 'SIMULATED_FUNDING' AND initiated_by_user_id IS NOT NULL AND idempotency_key IS NOT NULL) OR (transaction_type IN ('TRANSFER', 'REFUND') AND initiated_by_user_id IS NULL AND idempotency_key IS NULL)`; `posting_status IN ('PENDING', 'POSTED')`; `(posting_status = 'PENDING' AND posted_at IS NULL) OR (posting_status = 'POSTED' AND posted_at IS NOT NULL)`; `currency ~ '^[A-Z]{3}$'` |
| `ledger_entries` | `amount > 0`; `entry_type IN ('DEBIT', 'CREDIT')`; `currency ~ '^[A-Z]{3}$'` |
| `fraud_assessments` | `evaluation_stage IN ('SYNC_PRECHECK', 'ASYNC_SCORING')`; `decision IN ('APPROVED', 'REVIEW', 'REJECTED')`; `risk_score >= 0`; `(evaluation_stage = 'SYNC_PRECHECK' AND payment_transfer_id IS NULL) OR (evaluation_stage = 'ASYNC_SCORING' AND payment_transfer_id IS NOT NULL)` (sync pass recording policy: TBD) |
| `fraud_alerts` | `alert_status IN ('OPEN', 'IN_REVIEW', 'RESOLVED')`; `(alert_status = 'RESOLVED' AND resolution_decision IS NOT NULL AND resolution_decision IN ('APPROVED', 'REJECTED') AND reviewed_by_user_id IS NOT NULL AND reviewed_at IS NOT NULL) OR (alert_status IN ('OPEN', 'IN_REVIEW') AND resolution_decision IS NULL AND reviewed_at IS NULL)` |
| `outbox_events` | `status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')`; `retry_count >= 0`; `(status = 'PROCESSING' AND claim_token IS NOT NULL AND locked_by IS NOT NULL AND lease_expires_at IS NOT NULL) OR (status <> 'PROCESSING' AND claim_token IS NULL AND locked_by IS NULL AND lease_expires_at IS NULL)`; `(status = 'PUBLISHED' AND published_at IS NOT NULL) OR (status <> 'PUBLISHED' AND published_at IS NULL)` |
| `notifications` | `channel IN ('EMAIL', 'SMS', 'IN_APP')`; `status IN ('PENDING', 'SENT', 'FAILED')`; `attempt_count >= 0`; `(status = 'SENT' AND sent_at IS NOT NULL) OR (status <> 'SENT' AND sent_at IS NULL)` |
| `audit_logs` | `actor_role IS NULL OR actor_role IN ('USER', 'COMPLIANCE_ANALYST', 'ADMIN', 'SYSTEM')` |

---

## 8. Composite Foreign Keys for Currency Consistency

Using composite `(id, currency)` unique keys enables PostgreSQL to enforce cross-table currency consistency declaratively without cross-table subqueries:

| Child Table & Columns | Referenced Composite Parent Key | Guarantee Enforced |
| :--- | :--- | :--- |
| `ledger_accounts (wallet_id, currency)` | `wallets (id, currency)` | `USER_WALLET` ledger account currency matches its wallet (`wallet_id IS NULL` skips FK automatically in SQL `MATCH SIMPLE` mode). |
| `payment_transfers (source_wallet_id, currency)` | `wallets (id, currency)` | Transfer currency matches sender wallet currency. |
| `payment_transfers (destination_wallet_id, currency)` | `wallets (id, currency)` | Transfer currency matches receiver wallet currency. |
| `payment_transfers (ledger_transaction_id, currency)` | `ledger_transactions (id, currency)` | Transfer currency matches settling ledger transaction currency. |
| `refunds (payment_transfer_id, currency)` | `payment_transfers (id, currency)` | Refund currency matches original transfer currency. |
| `refunds (ledger_transaction_id, currency)` | `ledger_transactions (id, currency)` | Refund currency matches compensating ledger transaction currency. |
| `ledger_transactions (original_transaction_id, currency)` | `ledger_transactions (id, currency)` | Compensating refund transaction currency matches original ledger transaction (`NULL` skips FK for non-refunds). |
| `ledger_entries (ledger_transaction_id, currency)` | `ledger_transactions (id, currency)` | Every entry matches its parent transaction currency. |
| `ledger_entries (ledger_account_id, currency)` | `ledger_accounts (id, currency)` | Every entry matches the target account currency. |

---

## 9. Database Indexes and Query Access Patterns

| Index Name | Table & Definition | Access Pattern |
| :--- | :--- | :--- |
| `idx_rtf_user_id` | `refresh_token_families (user_id)` | User session listing and user-wide family revocation |
| `idx_rt_family_active` | `refresh_tokens (family_id) WHERE revoked_at IS NULL` | Unique active token enforcement and fast active lookup |
| `idx_revoked_tokens_expires` | `revoked_tokens (expires_at)` | Expired `jti` cleanup |
| `idx_wallets_user_id` | `wallets (user_id)` | Fetch user wallets |
| `idx_pt_source_created` | `payment_transfers (source_wallet_id, created_at DESC)` | Outbound transfer history pagination |
| `idx_pt_dest_created` | `payment_transfers (destination_wallet_id, created_at DESC)` | Inbound transfer history pagination |
| `idx_idem_expires_at` | `idempotency_keys (expires_at)` | Prune expired response-cache entries |
| `idx_refunds_transfer_id` | `refunds (payment_transfer_id)` | Sum existing refunds under transfer lock |
| `idx_le_tx_id` | `ledger_entries (ledger_transaction_id)` | Fetch transaction legs and verify zero-sum at commit |
| `idx_le_acct_created` | `ledger_entries (ledger_account_id, created_at DESC)` | Statement queries and `REPEATABLE READ` balance reconciliation |
| `idx_fa_transfer_id` | `fraud_assessments (payment_transfer_id)` | Transfer risk assessment lookup |
| `idx_fa_wallet_eval` | `fraud_assessments (source_wallet_id, evaluated_at DESC)` | Wallet risk history |
| `idx_falerts_open` | `fraud_alerts (alert_status, created_at) WHERE alert_status IN ('OPEN', 'IN_REVIEW')` | Compliance analyst review queue |
| `idx_outbox_pending` | `outbox_events (next_attempt_at, created_at) WHERE status = 'PENDING'` | Dedicated index for claiming ready pending events via `SKIP LOCKED` |
| `idx_outbox_expired_leases` | `outbox_events (lease_expires_at) WHERE status = 'PROCESSING'` | Dedicated index for expired processing-lease recovery |
| `idx_notif_recipient_created` | `notifications (recipient_user_id, created_at DESC)` | User notification inbox (if enabled: TBD) |
| `idx_audit_actor_created` | `audit_logs (actor_user_id, created_at DESC)` | Actor audit trail lookup |
| `idx_audit_corr_id` | `audit_logs (correlation_id)` | Cross-module trace investigation |

---

## 10. Double-Entry Ledger Posting and Explicit Sealing Mechanism

PayGuard **does not rely on PostgreSQL internal `xmin` system columns** for ledger immutability (because `xmin` is vulnerable to `VACUUM FREEZE` wraparound, dump/restore, and subtransaction edge cases). Instead, `ledger_transactions` uses an **explicit sealing workflow**:

1. **Insert Header Unsealed (`PENDING`):** `LedgerService` inserts `ledger_transactions` with `posting_status = 'PENDING'` and `posted_at = NULL`.
2. **Insert Balanced Legs:** `LedgerService` inserts all `ledger_entries` rows (`>= 2` entries). A `BEFORE INSERT` trigger on `ledger_entries` verifies the parent `ledger_transactions.posting_status = 'PENDING'`, immediately rejecting attempts to append entries to an already-`POSTED` transaction.
3. **Seal Transaction (`PENDING` -> `POSTED`):** Before exiting the service call, `LedgerService` transitions `ledger_transactions` to `posting_status = 'POSTED'`, `posted_at = NOW()`.
4. **Commit-Time Verification:** Deferrable constraint triggers verify at `COMMIT` that every touched `ledger_transactions` row is sealed (`posting_status = 'POSTED'`), has `COUNT(entries) >= 2`, and satisfies `SUM(DEBIT) == SUM(CREDIT)`.
5. **Post-Seal Immutability:** `BEFORE UPDATE` on `ledger_transactions` allows only `OLD.posting_status = 'PENDING' AND NEW.posting_status = 'POSTED'` (forbidding changes to `transaction_type`, `reference_id`, `original_transaction_id`, `currency`, or `POSTED -> PENDING`). `ledger_entries` and `ledger_accounts` forbid all `UPDATE` and `DELETE` operations.

---

## 11. Database Triggers for Financial Integrity

### 11.1 Planned Triggers

| Trigger Name | Target Table | Timing / Deferrability | Enforced Invariant |
| :--- | :--- | :--- | :--- |
| `trg_lt_enforce_seal_and_immutability` | `ledger_transactions` | `BEFORE UPDATE OR DELETE` | Allows only `PENDING -> POSTED` transition; blocks `DELETE` and any mutation after `POSTED`. |
| `trg_lt_verify_posted_and_balanced` | `ledger_transactions` | `AFTER INSERT OR UPDATE DEFERRABLE INITIALLY DEFERRED` | At `COMMIT`, asserts `posting_status = 'POSTED'`, `COUNT(ledger_entries) >= 2`, and `SUM(DEBIT) == SUM(CREDIT)`. |
| `trg_le_require_pending_tx` | `ledger_entries` | `BEFORE INSERT` | Rejects inserts unless parent `ledger_transactions.posting_status = 'PENDING'`. |
| `trg_le_block_mutation` | `ledger_entries` | `BEFORE UPDATE OR DELETE` | Rejects all updates and deletes on ledger entries. |
| `trg_la_block_mutation` | `ledger_accounts` | `BEFORE UPDATE OR DELETE` | Prevents unauthorized changes to `wallet_id`, `account_type`, `normal_balance`, `currency`, or `account_code`. |
| `trg_pt_verify_ledger_match` | `payment_transfers` | `AFTER INSERT DEFERRABLE INITIALLY DEFERRED` | Verifies linked `ledger_transactions` has `transaction_type = 'TRANSFER'`, `reference_id = payment_transfers.id`, and `SUM(DEBIT entries) = payment_transfers.amount` (trigger vs. app check: `TBD`). |
| `trg_refunds_verify_ledger_and_cap` | `refunds` | `AFTER INSERT DEFERRABLE INITIALLY DEFERRED` | Verifies linked `ledger_transactions` has `transaction_type = 'REFUND'`, `reference_id = refunds.id`, `original_transaction_id = parent.ledger_transaction_id`, `SUM(DEBIT entries) = refunds.amount`, and `SUM(refunds.amount) <= parent.amount`. |
| `trg_idem_require_completed_on_commit` | `idempotency_keys` | `AFTER INSERT OR UPDATE DEFERRABLE INITIALLY DEFERRED` | Rejects `COMMIT` if any `idempotency_keys` row remains in `IN_PROGRESS` (prevents committed incomplete reservations). |
| `trg_audit_block_mutation` | `audit_logs` | `BEFORE UPDATE OR DELETE` | Enforces append-only immutability on audit records. |

### 11.2 Database-Enforced Invariants vs. Application-Enforced Business Rules

| Layer | Enforced Rules |
| :--- | :--- |
| **Database-Enforced (PostgreSQL)** | PK/FK `RESTRICT`, `UNIQUE` constraints, `NOT NULL`, single-row `CHECK` rules, composite currency FKs, `wallets.balance >= 0`, `ledger_accounts` type/normal-balance/wallet parity, ledger seal (`PENDING -> POSTED`), non-empty zero-sum balancing, immutable `ledger_accounts`/`ledger_entries`/`audit_logs`, cumulative refund cap, and non-incomplete `idempotency_keys` at `COMMIT`. |
| **Application-Enforced (Spring Boot)** | JWT signature/revocation checks, RBAC (`USER`, `COMPLIANCE_ANALYST`, `ADMIN`), wallet ownership (`wallet.userId == currentUserId`), `ACTIVE` wallet lifecycle rules, `request_hash` matching, currency-specific minor-unit scale validation (`TBD`), canonical `min(id)`/`max(id)` lock ordering, synchronous fraud rules, and transfer/daily limits (`TBD`). |

---

## 12. Single-Transaction Idempotency and Durable Operation Identity

- **Single-Transaction Flow:** Within the financial ACID transaction, `TransferService` (or `RefundService`) executes `INSERT INTO idempotency_keys (...) VALUES (..., 'IN_PROGRESS', ...) ON CONFLICT (user_id, operation_type, idempotency_key) DO NOTHING`.
- **Concurrent `READ COMMITTED` Behavior:** If Tx1 inserted an uncommitted key, concurrent Tx2 blocks on the unique index until Tx1 finishes. On Tx1 `COMMIT`, Tx2 observes `0` inserted rows and runs `SELECT` under `READ COMMITTED`, seeing Tx1's `COMPLETED` row, validating `request_hash`, and returning the cached response. On Tx1 `ROLLBACK`, Tx2 inserts `1` row and executes normally.
- **Preventing Committed Incomplete Reservations:** `trg_idem_require_completed_on_commit` ensures no transaction can commit an `IN_PROGRESS` row; `idempotency_keys` must be updated to `COMPLETED` (with `resource_id`, `response_status`, `response_body`) before `COMMIT`.
- **Confirmed Rollbacks vs. Unknown Commit Outcomes:**
  - **Confirmed Rollbacks:** Deterministic business rejections (`INSUFFICIENT_FUNDS`, `WALLET_FROZEN`, `FRAUD_REJECTED`) and transient errors roll back `idempotency_keys` and financial tables cleanly (audit/fraud logs persist via `REQUIRES_NEW`). Clients must not auto-retry `4xx` deterministic rejections.
  - **Unknown Commit Outcomes:** On network timeout or post-commit pod crash before HTTP response, clients retry with the original `Idempotency-Key` within `expires_at` (`TBD`).
- **Durable Operation Identity Beyond Cache Expiry:** Purging expired `idempotency_keys` rows only clears HTTP response snapshots; `payment_transfers` and `refunds` permanently retain `UNIQUE (initiated_by_user_id, idempotency_key)` to block duplicate execution even after `idempotency_keys` expiration.

---

## 13. Simulated Wallet Funding and Durable Funding Deduplication

- **Ledger Representation:** Simulated initial wallet funding debits the currency-matched `SYSTEM_FUNDING` asset account (`normal_balance = 'DEBIT'`, `wallet_id IS NULL`) and credits the target `USER_WALLET` account (`normal_balance = 'CREDIT'`), while incrementing `wallets.balance` atomically.
- **Durable Funding Deduplication:**
  - `idempotency_keys` reserves `operation_type = 'SIMULATED_FUNDING'` inside the funding transaction.
  - To preserve funding deduplication **after** `idempotency_keys.expires_at` expires (without adding an extra table), `ledger_transactions` stores `(initiated_by_user_id, idempotency_key)` for `'SIMULATED_FUNDING'` enforced by partial `UNIQUE (initiated_by_user_id, idempotency_key) WHERE transaction_type = 'SIMULATED_FUNDING'`, alongside `UNIQUE (transaction_type, reference_id)`.
  - Allowed actor roles and funding caps for simulated funding remain `TBD`.

---

## 14. Refund Integrity and Global Database Lock Ordering

To prevent deadlocks across concurrent transfers, bidirectional transfers, and concurrent partial/full refunds, all financial write transactions follow one **global database lock ordering**:

1. **Level 1 (`payment_transfers`, refunds only):** `SELECT ... FROM payment_transfers WHERE id = :transferId FOR UPDATE`.
2. **Level 2 (`wallets`, always ascending UUID order):** `SELECT ... FROM wallets WHERE id IN (:walletA, :walletB) ORDER BY id ASC FOR UPDATE`.

Because transfers never lock `payment_transfers` before locking `wallets` (they only insert a brand-new `payment_transfers` row after locking `wallets`), no cyclic wait can form between transfers and refunds. Inside the lock, `RefundService` verifies `already_refunded + requested_refund <= parent_transfer.amount` and `recipient_wallet.balance >= requested_refund` (`ACTIVE` status policy for recipient refunds: `TBD`).

---

## 15. Refresh Token Rotation and Family-Level Concurrency

- **Family-Level Locking:** `AuthService` resolves `family_id` from `token_hash`, then locks the dedicated parent row `SELECT ... FROM refresh_token_families WHERE id = :familyId FOR UPDATE`.
- **Single Active Token & Same-Family Chain:** Partial `UNIQUE (family_id) WHERE revoked_at IS NULL` guarantees at most one active unrevoked token per family. Rotation inserts the new token with `revoked_at = NULL` only **after** (or inside the same atomic step after) revoking the predecessor (`revoked_at = NOW()`, `replaced_by_token_id = new_id`). Composite FK `(replaced_by_token_id, family_id) -> refresh_tokens(id, family_id)` forbids cross-family links, and `UNIQUE (replaced_by_token_id) WHERE replaced_by_token_id IS NOT NULL` prevents branching chains.
- **Reuse Detection:** Presenting any token with `revoked_at IS NOT NULL` (or an already-revoked family) revokes `refresh_token_families.revoked_at = NOW()` and all active child tokens, logs to `audit_logs`, and invalidates the Redis `sid` cache.

---

## 16. Transactional Outbox, Lease Fencing and Consumer Deduplication

- **Short Claim & Lease Fencing:** Outbox workers run a short claim transaction (`SELECT ... FROM outbox_events WHERE status = 'PENDING' AND next_attempt_at <= NOW() ORDER BY created_at FOR UPDATE SKIP LOCKED`, plus a separate expired-lease recovery query using `idx_outbox_expired_leases`), setting `status = 'PROCESSING'`, unique UUID `claim_token`, `locked_by`, and `lease_expires_at`, then **commit before calling Kafka**.
- **Fenced Completion & Backoff:** Both `PUBLISHED` completion and `PENDING` retry backoff updates require `WHERE id = :id AND status = 'PROCESSING' AND claim_token = :claimToken`.
- **Duplicate Publication Limitation:** Claim-token fencing protects **PostgreSQL row transitions** against stale workers, **not** duplicate Kafka network publications. If a worker publishes to Kafka and stalls past `lease_expires_at` before committing `PUBLISHED`, another worker will reclaim and publish the event again (at-least-once semantics).
- **Atomic Consumer Deduplication:** Every Kafka consumer inserts into `processed_events (event_id, consumer_group, ...)` with `ON CONFLICT DO NOTHING` **inside the same PostgreSQL ACID transaction** as its domain side effects (`fraud_assessments`/`fraud_alerts`/wallet freeze, `notifications`, `audit_logs`), committing DB state before acknowledging the Kafka offset (or awaiting confirmed DLT ack).

---

## 17. Database Roles and Least-Privilege Permissions

| Role | Ownership & Schema Rights | Table Privileges |
| :--- | :--- | :--- |
| **`payguard_migrator`** (TBD name) | Owns schema and all tables; runs Flyway migrations only | Full DDL/DML during migration execution; never used by runtime pods |
| **`payguard_app`** (TBD name) | Not table owner; `USAGE` on schema only (no schema `CREATE`, no `DROP`/`ALTER`); `TRUNCATE` revoked on all tables | `SELECT, INSERT, UPDATE, DELETE` on mutable tables (`users`, `refresh_token_families`, `refresh_tokens`, `wallets`, `idempotency_keys`, `outbox_events`, `fraud_alerts`, `notifications`, and `revoked_tokens` if enabled: TBD); `SELECT, INSERT` only on `payment_transfers`, `refunds`, `ledger_accounts`, `ledger_entries`, `fraud_assessments`, `processed_events`, `audit_logs`; `SELECT, INSERT` + column-restricted `UPDATE (posting_status, posted_at)` on `ledger_transactions` (or `SECURITY DEFINER` seal function: TBD) |
| **`payguard_readonly`** (Proposed, TBD) | `USAGE` on schema | `SELECT` only on permitted reporting/reconciliation views or tables |

---

## 18. Flyway Migration Dependency Order

Logical forward-only Flyway sequence (`V1__...` through `Vn__...`; exact file split: `TBD`):

1. **Roles & Extensions Check (Optional Bootstrap / Out-of-Band):** Ensure `payguard_migrator` / `payguard_app` roles and schema privileges are provisioned.
2. **Core Identity & Auth:** `users` -> `refresh_token_families` -> `refresh_tokens` (including composite self-FK and partial unique active index) -> (`revoked_tokens` if approved).
3. **Wallets & Ledger Accounts:** `wallets` -> `ledger_accounts` (with composite `(id, currency)` FKs and seeded/configured `SYSTEM_FUNDING` accounts).
4. **Ledger Core & Sealing Triggers:** `ledger_transactions` -> `ledger_entries` -> ledger sealing, immutability, and deferrable commit-time balancing triggers.
5. **Transfers, Idempotency & Refunds:** `idempotency_keys` (plus deferrable completion trigger) -> `payment_transfers` -> `refunds` -> transfer/refund ledger matching & cumulative cap triggers.
6. **Messaging & Audit:** `outbox_events` (with separate pending and expired-lease partial indexes) -> `processed_events` -> `audit_logs` (with immutability trigger).
7. **Optional Feature Tables (If Approved):** `fraud_assessments` -> `fraud_alerts` -> `notifications`.
8. **Role Grants:** Apply least-privilege `GRANT` / `REVOKE` statements for `payguard_app` (and `payguard_readonly` if used).

---

## 19. PostgreSQL and Testcontainers Validation Strategy

All physical schema guarantees must be verified against **real containerized PostgreSQL via Testcontainers** (never H2):

1. **Flyway Clean-Boot Verification:** Apply all migrations from scratch on empty PostgreSQL and validate index, FK, `CHECK`, and privilege setup.
2. **Ledger Sealing & Immutability Tests:** Verify PostgreSQL rejects empty `ledger_transactions`, unbalanced `ledger_entries`, post-commit `ledger_entries` inserts into `POSTED` transactions, `UPDATE`/`DELETE` on `ledger_entries`/`ledger_accounts`/`audit_logs`, and `POSTED -> PENDING` reversals.
3. **Currency & Reference Parity Tests:** Verify composite FKs reject mismatched currencies and triggers/service reject mismatched transfer/refund amounts or `reference_id` links.
4. **Concurrency & Idempotency Tests:**
   - Single-TX `ON CONFLICT DO NOTHING` + `READ COMMITTED` `SELECT` under parallel identical requests.
   - Deferrable trigger rejecting any transaction attempting to commit an `IN_PROGRESS` `idempotency_keys` row.
   - Post-expiry `payment_transfers`, `refunds`, and `SIMULATED_FUNDING` blocking duplicate execution after `idempotency_keys` purge.
   - Concurrent bidirectional transfers and concurrent partial refunds exceeding original amount.
5. **Refresh Family & Outbox Tests:** Concurrent rotation race serialized on `refresh_token_families` + reuse detection; outbox stale `claim_token` fenced update returning `0` rows after lease expiration.
6. **Least-Privilege Runtime Role Test:** Connect as `payguard_app` and assert `UPDATE`, `DELETE`, `TRUNCATE`, `DROP`, and `ALTER` fail on immutable tables.

---

## 20. Outstanding Decisions and Implementation Checklist

### 20.1 Remaining `TBD` Decisions

- **UUID Strategy:** `UUIDv7` vs. `UUIDv4`.
- **Currency Registry & Multi-Wallet Rule:** Supported ISO-4217 currency list, minor-unit scales, and whether `UNIQUE (user_id, currency)` is enforced on `wallets`.
- **Simulated Funding Governance:** Allowed roles (`ADMIN` vs. dev/test endpoints) and funding limits.
- **Operational Thresholds & TTLs:** `idempotency_keys.expires_at`, refresh/family TTLs, brute-force `failed_login_attempts` limit, outbox `leaseDuration` / `max_outbox_retries`, `lock_timeout`, and reconciliation cadence.
- **Trigger vs. Service Scope:** Whether `trg_pt_verify_ledger_match` / composite currency FKs are included in V1 migrations or handled alongside `LedgerService` triggers.
- **Ledger Sealing Privilege Model:** Restricted `UPDATE (posting_status, posted_at)` column grant vs. `SECURITY DEFINER` sealing function for `payguard_app`.
- **Optional Table Approvals:** Final sign-off on `revoked_tokens`, `fraud_assessments`, `fraud_alerts`, and `notifications`.

### 20.2 Pre-Implementation Checklist

- [ ] Approve optional table inclusion (`revoked_tokens`, `fraud_assessments`, `fraud_alerts`, `notifications`).
- [ ] Finalize `TBD` currency list, TTLs, and timeout thresholds.
- [ ] Write forward-only Flyway migrations following Section 18 dependency order.
- [ ] Implement JPA entities matching Section 4 and Section 5 type contracts (`BigDecimal` `NUMERIC(19,4)`, `Instant` `TIMESTAMPTZ`).
- [ ] Execute full Testcontainers PostgreSQL schema, trigger, concurrency, and least-privilege test suite.
