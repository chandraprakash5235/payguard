/**
 * Double-entry financial accounting module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Managing {@code USER_WALLET} liability accounts and {@code SYSTEM_FUNDING} asset accounts.</li>
 *   <li>Posting immutable, zero-sum {@code DEBIT} and {@code CREDIT} journal entries with explicit transaction sealing.</li>
 *   <li>Supporting simulated wallet funding, statement queries, and snapshot-consistent balance reconciliation.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code ledger_accounts}, {@code ledger_transactions}, and {@code ledger_entries};
 * acts as a self-contained foundational accounting module depending only on {@code common}.
 */
package com.payguard.ledger;
