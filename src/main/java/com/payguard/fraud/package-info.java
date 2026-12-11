/**
 * Fraud detection, risk scoring, and compliance review module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Executing fast synchronous pre-transfer checks capable of rejecting risky transfers before commit.</li>
 *   <li>Consuming committed transfer events asynchronously from Kafka for Redis velocity scoring and risk evaluation.</li>
 *   <li>Producing standardized decisions ({@code APPROVED}, {@code REVIEW}, {@code REJECTED}) and triggering wallet freezes.</li>
 * </ul>
 *
 * <p>Module boundaries: owns fraud assessment and alert state; synchronous checks block pre-commit transfers
 * without external network calls inside DB locks, while asynchronous monitoring cannot retroactively reject
 * completed payments and instead coordinates mitigation or separate compensating workflows.
 */
package com.payguard.fraud;
