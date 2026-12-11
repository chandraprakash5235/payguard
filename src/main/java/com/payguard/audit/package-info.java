/**
 * Financial, operational, and security audit logging module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Recording an immutable, structured audit trail of authentication, authorization, fraud, wallet, and transfer events.</li>
 *   <li>Supporting synchronous critical-path audit persistence (including independent {@code REQUIRES_NEW} rejection logs) and async Kafka ingestion.</li>
 *   <li>Enforcing sensitive data masking so passwords, tokens, and secrets are never persisted in audit payloads.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code audit_logs}; exposes narrow audit recording interfaces and authorized
 * read-only query views without mutating or deleting historical audit records.
 */
package com.payguard.audit;
