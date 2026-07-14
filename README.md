# PayGuard

**A microservices-based payment platform for transaction processing, fraud detection, and event-driven backend
workflows.**

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)

---

## Overview

PayGuard is a backend engineering project built around a microservices architecture. It models the core parts of a
payment platform, including user management, payment processing, fraud analysis, notifications, and reconciliation.

The project is organized as a multi-module Maven repository. Each module represents a separate service with its own
responsibility, configuration, and runtime concerns.

The main goal of PayGuard is to demonstrate how a distributed backend system can be structured using Spring Boot, Kafka,
PostgreSQL, Redis, Docker, and other production-oriented tools.

---

## Main Features

- Microservices-based project structure
- API gateway for routing external requests
- User registration and authentication
- Merchant profile management
- Payment and transaction processing
- Fraud detection and risk scoring
- Kafka-based asynchronous communication
- Notification workflow support
- Reconciliation and settlement workflow support
- PostgreSQL-backed persistence
- Redis support for fast data access and caching
- Docker-based local infrastructure
- Shared protocol definitions through a dedicated proto module

---

## Architecture

At a high level, requests enter the system through the API Gateway. The gateway routes traffic to the correct backend
service. Services can store their own data and communicate asynchronously through Kafka events.

```text
Client
  |
  v
API Gateway
  |
  v
+----------------------+----------------------+----------------------+
| User Service         | Payment Service      | Fraud Engine         |
+----------------------+----------------------+----------------------+
| Notification Service | Reconciliation       | Shared Proto Module  |
+----------------------+----------------------+----------------------+
  |
  v
Kafka / PostgreSQL / Redis
```

The services are intentionally separated so that each part of the system has a clear responsibility.

---

## Repository Structure

```text
payguard
├── api-gateway
├── fraud-engine
├── notification-service
├── payguard-proto
├── payment-service
├── reconciliation-service
├── user-service
├── docker-compose.yml
├── LICENSE
├── pom.xml
└── README.md
```

---

## Modules

| Module                   | Description                                                                  |
|--------------------------|------------------------------------------------------------------------------|
| `api-gateway`            | Handles request routing and acts as the external entry point into the system |
| `user-service`           | Manages authentication, users, merchants, and profile data                   |
| `payment-service`        | Handles payment-related operations and transaction records                   |
| `fraud-engine`           | Evaluates transaction risk and supports fraud scoring workflows              |
| `notification-service`   | Handles notification-related workflows such as alerts or messages            |
| `reconciliation-service` | Supports settlement, matching, and reconciliation processes                  |
| `payguard-proto`         | Stores shared Protocol Buffer definitions used between services              |

---

## Technology Stack

| Area              | Technology                          |
|-------------------|-------------------------------------|
| Language          | Java                                |
| Framework         | Spring Boot                         |
| Build Tool        | Maven                               |
| API Gateway       | Spring Cloud Gateway                |
| Persistence       | Spring Data JPA                     |
| Database          | PostgreSQL                          |
| Messaging         | Apache Kafka                        |
| Cache             | Redis                               |
| Security          | JWT / OAuth2-style authentication   |
| Validation        | Jakarta Validation                  |
| Code Reduction    | Lombok                              |
| Contracts         | Protocol Buffers                    |
| Containers        | Docker / Docker Compose             |
| Testing           | JUnit, Mockito, Testcontainers      |
| CI/CD             | GitHub Actions                      |
| Deployment Target | Kubernetes / AWS-ready architecture |

---

## Services

| Service                | Default Port | Responsibility                                             |
|------------------------|-------------:|------------------------------------------------------------|
| API Gateway            |       `8080` | Routes requests to internal backend services               |
| User Service           |       `8081` | Handles users, authentication, and merchant profiles       |
| Payment Service        |       `8082` | Manages payment creation, processing, and transaction data |
| Fraud Engine           |       `8083` | Performs fraud checks and risk evaluation                  |
| Notification Service   |       `8084` | Sends or processes notification-related events             |
| Reconciliation Service |       `8085` | Handles reconciliation, settlement, and matching workflows |

---

## Example System Flow

A simplified payment flow may look like this:

```text
User signs in
  ↓
Client sends a payment request
  ↓
API Gateway forwards the request
  ↓
Payment Service records the transaction
  ↓
Fraud Engine evaluates the risk
  ↓
Kafka publishes related events
  ↓
Notification and reconciliation services react when needed
```

This structure keeps the services loosely coupled and allows each part of the platform to evolve independently.

---

## Prerequisites

To run the project locally, install the following:

- Java 17 or newer
- Maven 3.8 or newer
- Docker Desktop
- PostgreSQL
- Redis
- Apache Kafka

Some infrastructure components may be started through Docker Compose depending on the local configuration.

---

## Running Tests

Run all tests from the root of the repository:

```bash
mvn test
```

Run tests for a single module:

```bash
cd user-service
mvn test
```

Run integration verification if the integration profile is configured:

```bash
mvn verify -P integration-tests
```

---

## Configuration

Each service contains its own application configuration file:

```text
src/main/resources/application.yml
```

Typical configuration includes:

- server port
- database connection settings
- Kafka settings
- Redis settings
- JWT/security properties
- service-specific options

Some services may also include database initialization scripts:

```text
src/main/resources/schema.sql
```

---

## Development Guide

A good way to understand or extend the project is to start from the service boundaries.

Recommended reading order:

1. Root `pom.xml`
2. `docker-compose.yml`
3. `user-service`
4. `api-gateway`
5. `payment-service`
6. `fraud-engine`
7. `notification-service`
8. `reconciliation-service`
9. `payguard-proto`

Inside a service, follow this common Spring Boot flow:

```text
Controller
  ↓
Service
  ↓
Repository
  ↓
Entity / Database
  ↓
DTO Response
```

This makes it easier to understand how incoming requests move through the application.

---

## Project Status

Current progress:

- [x] Repository structure created
- [x] Multi-module Maven setup
- [x] Initial service layout
- [x] User service foundation
- [ ] Payment processing implementation
- [ ] Fraud scoring workflow
- [ ] Notification workflows
- [ ] Reconciliation logic
- [ ] Full integration testing
- [ ] Production deployment setup

---

## License

This project is licensed under the MIT License.

See the [LICENSE](LICENSE) file for details.

---

## Author

**Mikail Bagmaci**

---

## Summary

PayGuard is a backend-focused payment platform project built to explore distributed system design, service separation,
event-driven communication, and fraud detection workflows. It combines Spring Boot microservices with Kafka, PostgreSQL,
Redis, Docker, and shared service contracts to model a scalable payment processing architecture.