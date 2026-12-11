/**
 * Asynchronous event streaming, transactional outbox, and consumer deduplication module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Persisting domain events to {@code outbox_events} inside the caller's PostgreSQL ACID transaction.</li>
 *   <li>Relaying outbox records to Apache Kafka via short claim transactions, unique {@code claim_token} leases, and bounded backoff.</li>
 *   <li>Providing atomic consumer deduplication primitives via {@code processed_events} and Dead Letter Topic conventions.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code outbox_events} and {@code processed_events}; provides event publication
 * and deduplication infrastructure without embedding domain business rules or depending on downstream consumers.
 */
package com.payguard.messaging;
