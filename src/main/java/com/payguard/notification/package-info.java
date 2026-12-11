/**
 * Event-driven transaction and security notification module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Consuming domain events asynchronously from Kafka to dispatch user transaction and security alerts.</li>
 *   <li>Enforcing recipient- and channel-specific notification deduplication alongside {@code processed_events}.</li>
 *   <li>Isolating external delivery retries and circuit breaking from synchronous payment execution.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code notifications} delivery records; notification failures never roll back
 * or block committed financial transfers or refunds.
 */
package com.payguard.notification;
