# PayGuard

**Production-Oriented Wallet-to-Wallet Payment Processing & Fraud Detection Platform**

![Java](https://img.shields.io/badge/Java-25-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-green)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18.1-blue)
![Jenkins](https://img.shields.io/badge/CI-Jenkins-red)
![Architecture](https://img.shields.io/badge/Architecture-Modular%20Monolith-blueviolet)
![Status](https://img.shields.io/badge/Status-Active%20Development-yellow)

> [!NOTE]
> PayGuard is under active development. The application foundation, PostgreSQL configuration, automated testing, and initial DevSecOps pipeline have been implemented. Business modules are being developed incrementally. Permanent SonarQube integration branch validation is pending.

---

## Table of Contents

- [Project Overview](#project-overview)
- [Implementation Status](#implementation-status)
- [Engineering Objectives](#engineering-objectives)
- [Core Features](#core-features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Double-Entry Ledger Accounting](#double-entry-ledger-accounting)
- [Repository Structure](#repository-structure)
- [Local Development Setup](#local-development-setup)
- [Database Migration Strategy](#database-migration-strategy)
- [Automated Testing](#automated-testing)
- [DevSecOps Pipeline](#devsecops-pipeline)
- [SonarQube Configuration](#sonarqube-configuration)
- [Git Branching Strategy](#git-branching-strategy)
- [Development Workflow](#development-workflow)
- [Development Roadmap](#development-roadmap)
- [Security Considerations](#security-considerations)
- [Architecture Documentation](#architecture-documentation)
- [Project Disclaimer](#project-disclaimer)

---

## Project Overview

PayGuard is a production-oriented backend engineering project designed to demonstrate secure, reliable, and auditable wallet-to-wallet payment processing with near-real-time fraud detection.

The platform focuses on:

- Financial consistency and transactional integrity.
- Secure user authentication and authorization.
- Concurrency-safe wallet operations.
- Immutable double-entry ledger accounting.
- Idempotent payment processing.
- Event-driven fraud detection.
- Automated testing and DevSecOps.
- Cloud-native deployment and operational reliability.

PayGuard follows a modular monolith architecture using Java 25 and Spring Boot 4.x.

Individual business modules maintain explicit boundaries while sharing a single deployable application and transactional database.

The architecture supports future extraction into independently deployable microservices when justified by business and scalability requirements.

---

## Implementation Status

| Component | Status |
|---|---|
| Git repository and documentation | Implemented |
| System architecture and ER diagram | Documented |
| Java 25 and Spring Boot foundation | Implemented |
| Maven Wrapper | Implemented |
| PostgreSQL Docker configuration | Implemented |
| Spring Data JPA configuration | Implemented |
| Flyway configuration | Implemented |
| Business database migrations | Pending integration |
| Testcontainers PostgreSQL testing | Implemented |
| Jenkins continuous integration | Implemented |
| Automated Maven build and testing | Validated |
| Gitleaks secret scanning | Validated |
| JaCoCo code coverage | Validated |
| Jenkins coverage dashboard | Validated |
| SonarQube static code analysis | Feature branch validated |
| SonarQube Quality Gate | Feature branch validated |
| Authenticated SonarQube webhook | Feature branch validated |
| Branch-specific SonarQube configuration | Feature branch validated |
| Permanent SonarQube analysis | Pending validation |
| User registration | Pending integration |
| JWT authentication and authorization | Planned |
| Wallet management | Planned |
| Wallet-to-wallet transfers | Planned |
| Double-entry ledger | Planned |
| Idempotent payment processing | Planned |
| Refund management | Planned |
| Redis rate limiting | Planned |
| Kafka event processing | Planned |
| Fraud detection | Planned |
| Transaction notifications | Planned |
| Audit logging | Planned |
| OWASP Dependency-Check | Planned |
| Application Docker image | Planned |
| Trivy vulnerability scanning | Planned |
| OWASP ZAP security testing | Planned |
| Prometheus and Grafana | Planned |
| Kubernetes and AWS deployment | Planned |

Implementation status refers to the current development work. Features are not considered released until integrated into the appropriate Git branch.

---

## Engineering Objectives

### Financial Correctness

Every financial movement must be backed by balanced ledger entries and persisted within an atomic PostgreSQL transaction.

### Idempotency

Repeated payment requests must not create duplicate transfers or duplicate ledger postings.

### Concurrency Safety

PostgreSQL row-level locking and deterministic lock ordering will protect wallet balances against concurrent updates and double-spending.

### Security

Authentication, authorization, credential protection, rate limiting, automated security scanning, and auditability are core engineering requirements.

### Reliability

The platform will use transactional outbox processing, event deduplication, controlled retries, and compensating transactions to improve reliability.

### Maintainability

Business modules will maintain clear responsibilities, documented interfaces, automated tests, and consistent development conventions.

---

## Core Features

The following business capabilities represent the target architecture.

### Identity and Access Management

- Secure user registration.
- Password hashing using BCrypt.
- JWT-based authentication.
- Refresh token rotation and revocation.
- Role-based access control.
- Account locking and authentication auditing.

Supported roles:

- USER
- ADMIN
- COMPLIANCE_ANALYST

### Wallet Management

- Wallet creation and lifecycle management.
- Available balance tracking.
- Wallet status validation.
- Wallet freezing and closure.
- Concurrency-safe balance updates.

The initial scope uses one wallet per user. Multi-wallet and multi-currency capabilities may be introduced later.

### Wallet-to-Wallet Transfers

- Atomic peer-to-peer transfers.
- Available balance validation.
- Transfer limit validation.
- Self-transfer prevention.
- Mandatory idempotency keys.
- Deterministic database locking.
- Transaction status tracking.

The initial transfer scope excludes platform fees and external banking integrations.

### Double-Entry Ledger

- Immutable financial journal.
- Balanced debit and credit entries.
- Complete transaction history.
- Balance reconciliation.
- Compensating entries for corrections and refunds.

### Refund Management

- Full and partial refunds.
- Original transaction references.
- Refund amount validation.
- Prevention of duplicate or excessive refunds.
- Compensating ledger transactions.

### Fraud Detection

- Transaction velocity checks.
- Suspicious transaction detection.
- Configurable transaction limits.
- Risk scoring.
- Compliance alerts.
- Controlled wallet freezing workflows.

### Event-Driven Processing

- Transactional outbox pattern.
- Kafka-based event publication.
- Consumer deduplication.
- Retry and dead-letter handling.
- Asynchronous fraud evaluation and notifications.

### Rate Limiting

- Redis-backed request counters.
- User-specific request limits.
- Atomic rate-limit operations.
- HTTP 429 responses.
- Remaining request and retry information.

### Notifications and Audit

- Transfer notifications.
- Refund notifications.
- Fraud and security alerts.
- Authentication audit events.
- Financial transaction audit trails.

---

## Technology Stack

| Category | Technology | Purpose |
|---|---|---|
| Language | Java 25 | Backend application development |
| Framework | Spring Boot 4.2.0 | Application foundation |
| REST APIs | Spring MVC | HTTP API development |
| Security | Spring Security | Authentication and authorization |
| Authentication | JWT | Planned access token authentication |
| Persistence | Spring Data JPA / Hibernate | Database access |
| Database | PostgreSQL 18.1 | Transactional system of record |
| Database migrations | Flyway | Version-controlled schema management |
| In-memory store | Redis | Planned caching and rate limiting |
| Event streaming | Apache Kafka | Planned asynchronous processing |
| Build tool | Maven Wrapper | Reproducible build execution |
| Testing | JUnit and Mockito | Automated testing |
| Integration testing | Testcontainers | Container-backed integration testing |
| Code coverage | JaCoCo 0.8.14 | Coverage measurement |
| Continuous integration | Jenkins | Automated build and verification |
| Secret scanning | Gitleaks 8.24.3 | Git history secret detection |
| Static analysis | SonarQube Community Build | Code quality and security analysis |
| Containerization | Docker and Docker Compose | Local infrastructure |
| Dependency scanning | OWASP Dependency-Check | Planned vulnerability scanning |
| Container scanning | Trivy | Planned image vulnerability scanning |
| Dynamic security testing | OWASP ZAP | Planned API security testing |
| Monitoring | Prometheus | Planned metrics collection |
| Visualization | Grafana | Planned operational dashboards |
| Orchestration | Kubernetes | Planned container deployment |
| Cloud | AWS | Planned cloud infrastructure |

The presence of a dependency or technology in the project does not imply that its complete business functionality has been implemented.

---

## System Architecture

PayGuard uses a package-by-feature modular monolith.

The following diagram represents the target business architecture.

```mermaid
flowchart TD
    Client[API Clients] --> Security[API and Security Layer]

    subgraph PayGuard[PayGuard Modular Monolith]
        Security --> Auth[Identity and Authentication]
        Security --> Wallet[Wallet Management]
        Security --> Transfer[Transfer and Refund Management]

        Transfer --> Wallet
        Transfer --> Ledger[Double-Entry Ledger]
        Transfer --> Fraud[Fraud Pre-checks]
        Transfer --> Outbox[Transactional Outbox]

        KafkaConsumer[Event Consumers] --> Fraud
        KafkaConsumer --> Notification[Notifications]
        KafkaConsumer --> Audit[Audit Logging]
    end

    Auth --> PostgreSQL[(PostgreSQL)]
    Wallet --> PostgreSQL
    Ledger --> PostgreSQL
    Transfer --> PostgreSQL
    Outbox --> PostgreSQL

    Security --> Redis[(Redis)]
    Fraud --> Redis

    PostgreSQL --> Relay[Outbox Relay]
    Relay --> Kafka[Apache Kafka]
    Kafka --> KafkaConsumer
```

### Architectural Principles

- Explicit module boundaries.
- Communication through defined module interfaces.
- Single ACID transaction boundary for financial operations.
- PostgreSQL as the authoritative financial system of record.
- Redis must not be responsible for financial correctness.
- Asynchronous processing for secondary business workflows.
- No unnecessary external network calls inside financial database transactions.
- Future microservice extraction based on actual operational requirements.

---

## Double-Entry Ledger Accounting

Every completed financial transaction must contain balanced debit and credit entries.

### Accounting Invariants

1. Total debits must equal total credits within the same currency.
2. Ledger entries must remain immutable.
3. Refunds and corrections must use compensating entries.
4. Wallet balance projections must remain consistent with ledger records.
5. Financial operations must execute within atomic database transactions.
6. Duplicate requests must not generate duplicate financial entries.

### Example Transfer

Alice transfers INR 1,000 to Bob.

| Entry | Wallet | Type | Amount | Balance Impact |
|---|---|---|---:|---:|
| LE-001 | Alice | DEBIT | 1,000.00 | -1,000.00 |
| LE-002 | Bob | CREDIT | 1,000.00 | +1,000.00 |

Total debits: INR 1,000.00

Total credits: INR 1,000.00

Net balance movement: INR 0.00

The transfer record, wallet balance projections, ledger entries, and outbox event must commit together.

This example illustrates wallet balance movements. The detailed accounting model and account classifications are defined during ledger implementation.

### Concurrency Control

Wallet rows will be locked using PostgreSQL pessimistic locking.

Locks will be acquired in deterministic wallet ID order to reduce deadlock risk.

### Idempotency

Every transfer request will require an idempotency key.

The platform will persist the key, request fingerprint, and processing outcome so that repeated requests can be handled safely.

---

## Repository Structure

The following structure reflects the tracked files in the current DevSecOps development branch.

```text
payguard/
├── .env.example
├── .gitattributes
├── .gitignore
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── Jenkinsfile
├── README.md
├── compose.yaml
├── mvnw
├── mvnw.cmd
├── pom.xml
├── docs/
│   ├── architecture/
│   │   └── system-design.md
│   ├── database/
│   │   ├── er-diagram.md
│   │   └── schema-design.md
│   └── decisions/
│       └── ADR-001-modular-monolith.md
├── infra/
│   └── sonarqube/
│       ├── .env.example
│       └── compose.yaml
└── src/
    ├── main/
    │   ├── java/com/payguard/
    │   │   ├── PayguardApplication.java
    │   │   ├── audit/
    │   │   ├── auth/
    │   │   ├── common/
    │   │   ├── fraud/
    │   │   ├── ledger/
    │   │   ├── messaging/
    │   │   ├── notification/
    │   │   ├── transfer/
    │   │   └── wallet/
    │   └── resources/
    │       └── application.properties
    └── test/
        └── java/com/payguard/
            ├── PayguardApplicationTests.java
            ├── TestPayguardApplication.java
            └── TestcontainersConfiguration.java
```

Business module directories currently contain package-level foundation files. Business implementations will be introduced through dedicated feature branches.

Generated files, local environment files, and security scan reports are intentionally excluded from version control.

---

## Local Development Setup

### Prerequisites

- Java 25
- Git
- Docker Desktop or a compatible Docker Engine
- Maven Wrapper
- An IDE such as IntelliJ IDEA

Jenkins and SonarQube are required only for the local CI environment.

### Clone the Repository

```bash
git clone https://github.com/chandraprakash5235/payguard.git
cd payguard
git switch develop
```

The DevSecOps pipeline is available on the integration branch after the corresponding pull request has been merged.

### Configure Environment Variables

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Linux or macOS:

```bash
cp .env.example .env
```

Update the local `.env` file with the appropriate database configuration and a secure password.

Never commit the actual `.env` file.

The local PostgreSQL host port is configured to use 5433 in the current development environment to avoid conflicts with an existing PostgreSQL installation.

### Start PostgreSQL

```bash
docker compose up -d postgres
docker compose ps
```

### Verify Java and Maven

Windows:

```powershell
java -version
.\mvnw.cmd -version
```

Linux or macOS:

```bash
java -version
./mvnw -version
```

### Build the Application

Windows:

```powershell
.\mvnw.cmd -B -ntp clean verify
```

Linux or macOS:

```bash
./mvnw -B -ntp clean verify
```

### Start the Application

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux or macOS:

```bash
./mvnw spring-boot:run
```

Ensure the required local infrastructure and environment configuration are available before starting the application.

### Stop Local Infrastructure

```bash
docker compose stop
```

Do not remove persistent database volumes unless an intentional database reset is required.

---

## Database Migration Strategy

PayGuard uses Flyway for database schema versioning.

The intended migration strategy includes:

- Version-controlled SQL migrations.
- Forward-only schema evolution.
- Explicit database constraints.
- Unique constraints for idempotency.
- Referential integrity.
- Transactional consistency.
- No modification of previously applied migrations.

Migration naming convention:

```text
V1__create_users_table.sql
V2__create_wallets_table.sql
V3__create_transfers_table.sql
```

These filenames illustrate the planned convention. Business migration files are not yet integrated into the current CI branch.

Flyway maintains migration execution history in the `flyway_schema_history` table.

---

## Automated Testing

PayGuard uses automated testing to verify application behavior and infrastructure compatibility.

### Current Testing Foundation

- Spring Boot application context testing.
- PostgreSQL integration testing using Testcontainers.
- Maven Surefire test execution.
- JUnit report publication.
- JaCoCo coverage measurement.

### Planned Testing

- Service-layer unit tests.
- REST controller tests.
- Authentication and authorization tests.
- Database constraint tests.
- Concurrent wallet transfer tests.
- Idempotency tests.
- Ledger invariant tests.
- Kafka producer and consumer tests.
- Redis rate-limiting tests.
- End-to-end payment workflow tests.

Testcontainers allows integration tests to use isolated database containers without relying on the local application database.

### Coverage Reports

After a successful Maven verification build:

```text
target/site/jacoco/index.html
target/site/jacoco/jacoco.xml
```

JUnit reports are generated under:

```text
target/surefire-reports/
```

Coverage thresholds will be introduced as business modules are integrated.

---

## DevSecOps Pipeline

PayGuard uses Jenkins for automated continuous integration and incremental security validation.

### Current Pipeline

```mermaid
flowchart TD
    A[GitHub Commit] --> B[Jenkins SCM Polling]
    B --> C[Checkout]
    C --> D[Configure SonarQube]
    D --> E[Gitleaks Secret Scan]
    E --> F[Environment Verification]
    F --> G[Maven Build and Test]
    G --> H[JUnit and JaCoCo Reports]
    H --> I[SonarQube Code Analysis]
    I --> J{Quality Gate}
    J -->|Passed| K[Archive JAR and Fingerprint]
    J -->|Failed| L[Pipeline Failure]
```

### Pipeline Stages

| Stage | Responsibility |
|---|---|
| Checkout | Retrieve the configured Git revision |
| Configure SonarQube | Select project and credential identifiers based on the branch |
| Gitleaks Secret Scan | Detect secrets in Git history |
| Environment Verification | Verify Java, Git, Docker and Maven |
| Build and Test | Execute Maven clean verify |
| Archive Coverage Reports | Publish JaCoCo coverage and archive reports |
| SonarQube Code Analysis | Perform static code analysis |
| SonarQube Quality Gate | Enforce the configured quality gate |
| Archive Artifact | Archive and fingerprint the application JAR |

JUnit results are published through the Build and Test stage post actions.

### Jenkins Infrastructure

The current development environment uses:

- Docker-based Jenkins controller.
- Dedicated Windows Jenkins build agent.
- Java 25.
- Docker-enabled build environment.
- Maven Wrapper.
- Jenkins-managed credentials.

SCM polling configuration:

```text
H/2 * * * *
```

Jenkins periodically checks GitHub for source code changes.

### Gitleaks

Gitleaks scans repository history for potentially exposed secrets.

The pipeline uses:

```text
ghcr.io/gitleaks/gitleaks:v8.24.3
```

Generated report:

```text
security-reports/gitleaks-report.json
```

Reports are redacted and archived in Jenkins.

Detected secrets cause the pipeline to fail.

### JaCoCo

JaCoCo records code coverage during automated test execution.

The Maven lifecycle prepares the Java agent during initialization and generates coverage reports during verification.

Coverage results are published in Jenkins and imported into SonarQube.

### Pipeline Failure Handling

The current pipeline prevents successful artifact publication when mandatory verification stages fail.

Validated scenarios include:

- Successful CI execution.
- Secret detection failure.
- SonarQube Quality Gate failure.
- Aborted build before workspace allocation.
- Recovery after restoring the normal Quality Gate configuration.

Unexpected agent disconnection during an active build requires additional validation.

### Planned DevSecOps Extensions

```mermaid
flowchart TD
    A[Validated CI Build] --> B[Dependency Vulnerability Scan]
    B --> C[Docker Image Build]
    C --> D[Trivy Image Scan]
    D --> E[Deploy to Test Environment]
    E --> F[OWASP ZAP Security Testing]
    F --> G[Container Registry]
    G --> H[Kubernetes Deployment]
    H --> I[Monitoring and Feedback]
```

These stages are planned and are not part of the currently validated pipeline.

---

## SonarQube Configuration

SonarQube provides static code analysis and Quality Gate evaluation.

### Local Infrastructure

The SonarQube environment is maintained separately from the application database.

```text
infra/sonarqube/
├── .env.example
└── compose.yaml
```

Components:

- SonarQube Community Build 26.3.0.120487.
- PostgreSQL 18.1.
- Dedicated Docker bridge network.
- Persistent database and SonarQube volumes.
- PostgreSQL health checks.
- Localhost-restricted SonarQube port.

### Start SonarQube

Windows PowerShell:

```powershell
cd infra/sonarqube

Copy-Item .env.example .env
```

Replace the placeholder database password with a secure value before starting the infrastructure.

```powershell
docker compose config --quiet
docker compose up -d
docker compose ps
```

For an existing installation, retain the existing environment file and database credentials.

SonarQube dashboard:

```text
http://localhost:9000
```

### Branch-Specific Analysis

| Git Branch | SonarQube Project | Status |
|---|---|---|
| feature/devsecops-ci | payguard-ci-validation | Validated |
| develop | payguard | Pending runtime validation |
| master | Not configured | Planned |

The current Jenkinsfile explicitly rejects unsupported branches.

Separate SonarQube projects are used to isolate validation analysis from permanent integration analysis.

This approach accommodates the branch-analysis limitations of the current Community Build setup.

### Quality Gate

The pipeline uses the SonarQube Quality Gate result to determine whether the build may continue to artifact publication.

A successful analysis upload alone is not sufficient. The Quality Gate must return an acceptable result.

### Webhook Authentication

SonarQube sends analysis completion notifications to Jenkins using an authenticated webhook.

Separate webhook credentials are maintained for the validation and permanent projects.

The webhook secret and analysis token are stored in Jenkins credentials and are never committed to Git.

Permanent project webhook authentication remains pending runtime validation.

---

## Git Branching Strategy

PayGuard follows a controlled feature-branch development workflow.

| Branch | Responsibility |
|---|---|
| master | Stable releases |
| develop | Integration of validated features |
| feature/* | Feature implementation |
| fix/* | Bug fixes |
| docs/* | Documentation updates |

```mermaid
flowchart LR
    Feature[Feature Branch] -->|Pull Request| Develop[Develop]
    Develop -->|Release Pull Request| Master[Master]
```

### Branching Rules

- Create feature branches from develop.
- Commit changes using meaningful commit messages.
- Validate changes through automated testing.
- Review pull requests before merging.
- Merge validated features into develop.
- Promote stable integration changes to master through release pull requests.
- Avoid direct development commits to master.

GitHub branch protection and Jenkins build-status reporting are planned repository hardening improvements.

---

## Development Workflow

Each feature follows a structured engineering process.

```mermaid
flowchart LR
    Design --> Implement
    Implement --> Test
    Test --> Commit
    Commit --> Push
    Push --> CI
    CI --> Review
    Review --> Merge
    Merge --> Document
```

### Conventional Commits

Examples:

```text
feat(auth): implement secure user registration
fix(transfer): enforce deterministic wallet lock ordering
ci: integrate SonarQube quality gate
infra: configure PostgreSQL using Docker Compose
docs: update implementation status
test: verify duplicate transfer prevention
```

### Development Principles

- Understand the design before implementing code.
- Keep changes focused and reviewable.
- Write automated tests for business behavior.
- Use CI results to verify changes.
- Maintain accurate architecture documentation.
- Avoid committing credentials or generated artifacts.

---

## Development Roadmap

### Phase 0: Project Foundation

- [x] Git repository initialization
- [x] Architecture documentation
- [x] Database ER diagram
- [x] Schema design documentation
- [x] Modular monolith architecture decision

### Phase 1: Application and Database Foundation

- [x] Java 25 and Spring Boot setup
- [x] Maven Wrapper
- [x] Package-by-feature structure
- [x] PostgreSQL configuration
- [x] Docker Compose infrastructure
- [x] Flyway configuration
- [x] Testcontainers foundation
- [ ] Integrate business database migrations

### Phase 2: DevSecOps Foundation

- [x] Jenkins infrastructure
- [x] GitHub SCM polling
- [x] Automated build and testing
- [x] Gitleaks secret scanning
- [x] Negative security gate testing
- [x] Security report archiving
- [x] JaCoCo integration
- [x] Jenkins coverage dashboard
- [x] SonarQube feature branch integration
- [ ] Permanent SonarQube project validation
- [ ] OWASP Dependency-Check
- [ ] Docker application image
- [ ] Trivy vulnerability scanning
- [ ] OWASP ZAP security testing
- [ ] Continuous deployment

### Phase 3: Identity and Security

- [ ] Integrate secure user registration
- [ ] Login and authentication
- [ ] JWT access tokens
- [ ] Refresh token rotation
- [ ] Role-based access control
- [ ] Account locking
- [ ] Authentication audit logging

### Phase 4: Financial Core

- [ ] Wallet management
- [ ] Double-entry ledger
- [ ] Wallet-to-wallet transfers
- [ ] Idempotency
- [ ] Concurrency control
- [ ] Refund management
- [ ] Financial reconciliation

### Phase 5: Event-Driven Architecture

- [ ] Transactional outbox
- [ ] Kafka event publication
- [ ] Consumer deduplication
- [ ] Fraud detection
- [ ] Redis rate limiting
- [ ] Notifications
- [ ] Audit processing

### Phase 6: Observability and Cloud Deployment

- [ ] Prometheus metrics
- [ ] Grafana dashboards
- [ ] Structured logging
- [ ] Kubernetes manifests
- [ ] AWS infrastructure
- [ ] Deployment automation
- [ ] Operational alerting
- [ ] Backup and recovery validation

---

## Security Considerations

Security is treated as a continuous engineering responsibility.

### Implemented Controls

- Git ignore rules for sensitive local files.
- Environment-based database credential configuration.
- Jenkins-managed analysis tokens and webhook secrets.
- Automated Git history secret scanning.
- Redacted security reports.
- SonarQube static analysis.
- Quality Gate enforcement.
- Localhost-restricted SonarQube access.
- Separate SonarQube validation and integration projects.

### Planned Controls

- JWT authentication and token revocation.
- Least-privilege authorization.
- Secure credential rotation policies.
- Dependency vulnerability scanning.
- Container image scanning.
- Dynamic API security testing.
- GitHub branch protection.
- Centralized audit logging.
- Production TLS configuration.
- Backup and disaster recovery procedures.

### Sensitive Files

The following files and generated directories must not be committed:

```text
.env
.env.*
application-local.properties
*.pem
*.key
*.p12
*.jks
target/
security-reports/
```

The `.env.example` template is intentionally tracked.

A successful CI build does not guarantee that the application is free of vulnerabilities or ready for production use.

---

## Architecture Documentation

Detailed design documentation is available in the repository.

| Document | Description |
|---|---|
| [System Design](docs/architecture/system-design.md) | High-level system architecture |
| [ER Diagram](docs/database/er-diagram.md) | Database entity relationships |
| [Schema Design](docs/database/schema-design.md) | Database structure and constraints |
| [ADR-001](docs/decisions/ADR-001-modular-monolith.md) | Modular monolith architecture decision |

Architecture documentation represents design decisions and target capabilities. Implementation status is tracked separately.

---

## Project Disclaimer

PayGuard is a software engineering portfolio and reference architecture project intended to demonstrate production-oriented payment processing, financial consistency, fraud detection, and DevSecOps practices.

PayGuard is not:

- A licensed payment processor.
- A bank or regulated financial institution.
- A certified payment gateway.
- A PCI-DSS or SOC 2 certified financial product.
- An authorized platform for processing real monetary funds.

Do not use this project to process real funds or sensitive financial information without appropriate regulatory approvals, security audits, compliance controls, and certified infrastructure.

---

## Author

**Chandra Prakash**

Java Backend Developer

Focus areas:

- Java and Spring Boot
- Payment processing systems
- Distributed system design
- Event-driven architecture
- DevSecOps and cloud engineering

GitHub: [chandraprakash5235](https://github.com/chandraprakash5235)

---

**PayGuard | Financial Correctness | Security | Reliability | Continuous Engineering**