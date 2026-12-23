# OrderFlow Resilient

[![Java 21](https://img.shields.io/badge/Java-21-007396?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot 3](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3.13-FF6600?style=flat-square&logo=rabbitmq&logoColor=white)](https://www.rabbitmq.com/)
[![Redis](https://img.shields.io/badge/Redis-7.2-DC382D?style=flat-square&logo=redis&logoColor=white)](https://redis.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![React 18](https://img.shields.io/badge/React-18%20%2B%20TypeScript-61DAFB?style=flat-square&logo=react&logoColor=black)](https://react.dev/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](https://www.docker.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square)](LICENSE)

**OrderFlow Resilient** is a production-grade, fault-tolerant, event-driven Order & Payment microservices platform built to demonstrate distributed systems reliability patterns in action. It combines the **Transactional Outbox Pattern**, **Redis + PostgreSQL Idempotency Keys**, **Sliding-Window Rate Limiting**, **Dead-Letter Queues (DLQ) with live operator replay**, **Exponential Backoff Retries**, **Distributed Correlation IDs**, and a **Chaos Injection & Observability Dashboard** running in one command via Docker Compose.

---

## Architecture

```mermaid
flowchart LR
    UI["React 18 + TypeScript\nOperations & Chaos Dashboard\n(:80 / Nginx)"]
    OS["Order Service\nJava 21 / Spring Boot 3\n(:8081)"]
    PS["Payment Service\nJava 21 / Spring Boot 3\n(:8082)"]
    PG1[("PostgreSQL\norderdb")]
    PG2[("PostgreSQL\npaymentdb")]
    RD[("Redis 7\nIdempotency + Rate Limit")]
    RMQ[("RabbitMQ 3.13\nTopic Exchange + DLX/DLQ")]

    UI -->|"/api/orders, /api/outbox"| OS
    UI -->|"/api/chaos, /api/dlq, /api/payments"| PS
    OS --> RD
    OS --> PG1
    OS -->|"Outbox Relay\norder.created"| RMQ
    RMQ -->|"order.created.queue"| PS
    PS --> PG2
    RMQ -.->|"Poison / Exhausted\norder.created.dlq"| PG2
    PS -->|"payment.succeeded\npayment.failed"| RMQ
    RMQ -->|"payment.result.queue"| OS
```

### Order-to-Payment Saga Sequence

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant OrderSvc as Order Service
    participant Redis as Redis Cache
    participant OrderDB as Order PostgreSQL
    participant Broker as RabbitMQ
    participant PaySvc as Payment Service
    participant PayDB as Payment PostgreSQL

    Client->>OrderSvc: POST /api/orders (Idempotency-Key, X-Correlation-Id)
    OrderSvc->>Redis: Sliding-window rate limit check
    alt Rate limit exceeded
        OrderSvc-->>Client: 429 Too Many Requests + X-RateLimit-* headers
    end
    OrderSvc->>Redis: Lookup Idempotency-Key
    alt Duplicate retry
        Redis-->>OrderSvc: Cached response
        OrderSvc-->>Client: 200 OK (X-Idempotency-Replayed: true)
    end
    OrderSvc->>OrderDB: Single TX: INSERT orders + outbox_events + idempotency_keys
    OrderSvc->>Redis: Cache response payload (TTL 24h)
    OrderSvc-->>Client: 201 Created (PENDING)

    loop Outbox Relay Scheduler (every 1s)
        OrderSvc->>OrderDB: Fetch unpublished outbox_events (FOR UPDATE SKIP LOCKED)
        OrderSvc->>Broker: Publish order.created (with X-Correlation-Id header)
        OrderSvc->>OrderDB: Mark event published_at = NOW()
    end

    Broker->>PaySvc: Deliver order.created
    PaySvc->>PayDB: Dedupe check (processed_events UNIQUE event_id)
    alt NORMAL / SLOW mode
        PaySvc->>PayDB: INSERT payment (SUCCEEDED) + processed_events
        PaySvc->>Broker: Publish payment.succeeded
        Broker->>OrderSvc: Update order status PENDING -> CONFIRMED
    else TRANSIENT_FAILURE (exponential backoff)
        PaySvc--xBroker: Retry with exponential backoff (500ms -> 1s -> 2s)
    else POISON_MESSAGE / retries exhausted
        PaySvc->>PayDB: Persist dlq_audit row (OPEN)
        PaySvc-->>Broker: Route to order.created.dlq via orderflow.dlx
        PaySvc->>Broker: Publish payment.failed
        Broker->>OrderSvc: Update order status PENDING -> FAILED
    end
```

---

## Reliability Patterns Breakdown

| Pattern | Implementation | Failure Mode Prevented |
| :--- | :--- | :--- |
| **Transactional Outbox** | `orders` and `outbox_events` committed in one ACID transaction; scheduled relay uses `FOR UPDATE SKIP LOCKED` | Dual-write inconsistency when DB commits succeed but broker publish fails |
| **Idempotency Keys** | `Idempotency-Key` header backed by Redis (fast path) + PostgreSQL `UNIQUE` constraint (durable source of truth) | Duplicate orders/charges from network timeouts or client retries |
| **Consumer Deduplication** | `processed_events` table with unique `event_id` in `payment-service` | Double-charging on RabbitMQ at-least-once redeliveries |
| **Rate Limiting** | Redis-backed sliding-window limiter with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset` | Traffic spikes overwhelming downstream payment processors |
| **Exponential Backoff + DLQ** | Spring AMQP retry interceptor + Dead-Letter Exchange (`orderflow.dlx`) + `dlq_audit` table | Poison messages blocking consumer queues infinitely |
| **Operator DLQ Replay** | `POST /api/dlq/{id}/replay` & `POST /api/dlq/replay-all` endpoints + Chaos UI | Permanent event loss during downstream outages |
| **Correlation IDs & Structured Logs** | `X-Correlation-Id` propagated across HTTP filters, MDC, AMQP headers, and JSON logs (Logstash Logback) + Micrometer/OTel hooks | Blind debugging across asynchronous service boundaries |

---

## Quick Start (One Command)

```bash
cp .env.example .env
docker compose up --build
```

Once healthy (usually ~30–45 seconds):

| Service | URL | Notes |
| :--- | :--- | :--- |
| **Operations & Chaos Dashboard** | `http://localhost` | React 18 + Vite served by Nginx |
| **Order Service API** | `http://localhost:8081` | Health: `/actuator/health` |
| **Payment Service API** | `http://localhost:8082` | Health: `/actuator/health` |
| **RabbitMQ Management UI** | `http://localhost:15672` | User: `guest` / Pass: `guest` |

To stop and remove containers/volumes:

```bash
docker compose down -v
```

---

## Live Chaos Demo Scenarios

1. **Idempotent Retry Verification**: Open the **Order Simulator** tab, submit an order, then click **Send Duplicate Retry**. The second call returns `200 OK` with `X-Idempotency-Replayed: true` and increments **Idempotent Duplicates Blocked** without creating a second order or charge.
2. **Sliding-Window Rate Limit Burst**: Click **Burst Test (Rate Limit)** in the Order Simulator to fire 15 rapid requests against the Redis limiter (default: 10 req / 10s per client key). Watch `429 Too Many Requests` responses and `X-RateLimit-*` headers trigger live.
3. **Poison Message & DLQ Replay**:
   - Switch Payment Service fault mode to `POISON_MESSAGE` in the **Chaos & DLQ Console**.
   - Submit an order. The consumer rejects the poison payload after backoff, records it in `dlq_audit`, routes it to `order.created.dlq`, and transitions the order to `FAILED`.
   - Switch fault mode back to `NORMAL`, then click **Replay** on the failed DLQ message. The message is republished, processed cleanly, and the order recovers to `CONFIRMED`.
4. **Transient Outage Recovery**: Set fault mode to `TRANSIENT_FAILURE` to watch Spring AMQP exponential backoff retries in `docker compose logs -f payment-service`.

---

## API Reference

### Order Service (`:8081`)

| Method | Path | Headers / Body | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/orders` | `Idempotency-Key` (req), `X-Correlation-Id` (opt) | Create order atomically with outbox event |
| `GET` | `/api/orders` | — | List all orders (newest first) |
| `GET` | `/api/orders/{id}` | — | Get single order by UUID |
| `POST` | `/api/orders/{id}/cancel` | — | Cancel a `PENDING` order |
| `POST` | `/api/orders/simulate-duplicate` | `Idempotency-Key` (req) | Trigger a duplicate-retry pair for demos |
| `GET` | `/api/outbox/status` | — | Outbox pending/published counts & recent events |
| `GET` | `/api/orders/metrics` | — | Aggregated dashboard KPI metrics |
| `GET` | `/actuator/health` | — | Liveness/readiness probe |

### Payment Service (`:8082`)

| Method | Path | Body | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/chaos/fault-mode` | — | Read active fault-injection mode |
| `PUT` | `/api/chaos/fault-mode` | `{ "mode": "NORMAL\|SLOW\|TRANSIENT_FAILURE\|POISON_MESSAGE", "delayMs": 1500 }` | Switch fault-injection mode live |
| `GET` | `/api/dlq` | — | List audited dead-lettered messages |
| `POST` | `/api/dlq/{id}/replay` | — | Replay a single DLQ message |
| `POST` | `/api/dlq/replay-all` | — | Replay all `OPEN` DLQ messages |
| `GET` | `/api/payments` | — | List processed payments |
| `GET` | `/api/payments/metrics` | — | Payment, DLQ, and dedupe KPI metrics |
| `GET` | `/actuator/health` | — | Liveness/readiness probe |

---

## Local Development

```bash
# Backend unit tests
cd order-service && mvn test
cd ../payment-service && mvn test

# Frontend build
cd ../frontend && npm ci && npm run build
```

---

## Repository Structure

```text
orderflow-resilient/
├── order-service/         # Java 21 + Spring Boot 3 (Outbox, Idempotency, Rate Limiter, Saga)
├── payment-service/       # Java 21 + Spring Boot 3 (Consumer Dedupe, Backoff, Chaos, DLQ Replay)
├── frontend/              # React 18 + TypeScript + Vite + Nginx Operations & Chaos Dashboard
├── .github/workflows/     # GitHub Actions CI (Maven tests + Vite production build)
├── docker-compose.yml     # Full local stack orchestration
├── .env.example           # Environment variable defaults
└── LICENSE                # MIT License
```

---

## License

This project is licensed under the [MIT License](LICENSE).
