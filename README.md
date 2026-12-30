# E-commerce Platform

An online store built as a set of Spring Boot microservices: authentication, user profiles, product catalog, inventory, shopping cart, orders, payments and notifications. Each service owns its own PostgreSQL database (schema managed by Flyway), services talk over REST and Kafka, and the whole platform runs with Docker Compose for development and on a local Kubernetes cluster for a production-style setup. It is a backend/DevOps portfolio project: the focus is on a checkout that spans several services without a shared transaction, and on running and observing the system, not on a frontend.

**Status:** phase 3 in progress. Working: gateway, service discovery, Auth Service, Catalog Service, Inventory Service, User Service (profiles and shipping addresses), Cart Service (which checks products with the catalog over REST), and events between services through Kafka with a transactional outbox. Next: orders.

**Stack:** Java 21, Spring Boot 4, Spring Cloud (Gateway, Eureka), PostgreSQL, Flyway, Kafka, Docker, Kubernetes (kind + Helm), Prometheus, Grafana, Loki, Tempo, GitHub Actions.

**Design:** [docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md](docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md)

## Run locally

See [docs/how-to-run.md](docs/how-to-run.md). The events between services are described in [docs/events.md](docs/events.md).
