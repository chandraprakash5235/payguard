/**
 * Wallet lifecycle and balance projection management module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Customer wallet provisioning and lifecycle transitions ({@code ACTIVE}, {@code FROZEN}, {@code CLOSED}).</li>
 *   <li>Authoritative ownership validation and PostgreSQL row-level pessimistic locking ({@code SELECT ... FOR UPDATE}).</li>
 *   <li>Maintaining materialized {@code wallets.balance} projections synchronized with the double-entry ledger.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code wallets}; never exposes raw repositories to external modules
 * and relies on PostgreSQL row locks rather than Redis for financial correctness.
 */
package com.payguard.wallet;
