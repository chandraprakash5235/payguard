/**
 * Authentication, identity, and access control module for PayGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>User registration, password hashing, and credential verification.</li>
 *   <li>Stateless JWT issuance, OAuth2 Resource Server validation, and multi-granularity revocation.</li>
 *   <li>Refresh token rotation, family-level locking, reuse detection, and RBAC enforcement.</li>
 * </ul>
 *
 * <p>Module boundaries: owns {@code users}, {@code refresh_token_families}, {@code refresh_tokens},
 * and optional revocation records; exposes narrow identity lookup interfaces and domain events
 * without allowing direct cross-module repository access.
 */
package com.payguard.auth;
