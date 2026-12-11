/**
 * Payment processing, idempotency, and compensating refund module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Orchestrating atomic peer-to-peer wallet-to-wallet transfers without platform fees in the initial scope.</li>
 *   <li>Enforcing single-transaction PostgreSQL idempotency reservations and canonical request-hash validation.</li>
 *   <li>Coordinating full and partial compensating refunds under deterministic global lock ordering.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code payment_transfers}, {@code idempotency_keys}, and {@code refunds};
 * coordinates {@code wallet}, {@code ledger}, synchronous {@code fraud} pre-checks, {@code messaging},
 * and {@code audit} strictly through module service interfaces inside a single PostgreSQL ACID transaction.
 */
package com.payguard.transfer;
