/**
 * Domain-neutral shared primitives, value objects, and base contracts for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Providing shared exception types, standardized API error contracts, correlation ID utilities, and clock abstractions.</li>
 *   <li>Supplying monetary value representations backed by exact {@link java.math.BigDecimal} arithmetic.</li>
 * </ul>
 *
 * <p>Module boundaries: leaf module with zero dependencies on any other {@code com.payguard} domain module;
 * must remain strictly free of business workflow logic, JPA entities, and repositories.
 */
package com.payguard.common;
