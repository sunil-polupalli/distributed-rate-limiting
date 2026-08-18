# Distributed Rate Limiting Service

![Java](https://img.shields.io/badge/Java-17+-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.x-brightgreen)
![Redis](https://img.shields.io/badge/Redis-7.x-red)
![License](https://img.shields.io/badge/License-MIT-green)

A production-grade, distributed rate-limiting service designed to protect REST APIs from overuse, malicious bot attacks, and unintended traffic spikes. This system is built on top of **Spring Boot** and utilizes **Redis** for state management, employing the **Sliding Window Log** algorithm for high accuracy and fairness.

---

## 📖 Table of Contents
- [Features](#-features)
- [Architecture](#-architecture)
- [Prerequisites](#-prerequisites)
- [Getting Started](#-getting-started)
- [API Reference](#-api-reference)
- [How It Works](#-how-it-works)
- [Resilience & Error Handling](#-resilience--error-handling)

---

## 🚀 Features

- **Distributed & Scalable:** Centralized state in Redis allows multiple application instances to share rate limit counters accurately.
- **High Accuracy (Sliding Window Log):** Provides smooth and exact rate limiting without the boundary anomalies found in fixed-window algorithms.
- **Atomic Operations:** Uses native Redis **Lua scripting** to guarantee atomicity and prevent race conditions under heavy concurrent loads.
- **Dynamic Configuration:** API rate limits can be configured, updated, or reset on-the-fly without application restarts.
- **Graceful Degradation:** Fails open during Redis outages to maintain core API availability.
- **Rich HTTP Headers:** Complies with standard rate-limit headers (`X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`).

---

## 🏗 Architecture

```mermaid
graph LR
    Client([Client]) -->|HTTP POST| App(Spring Boot API)
    App -->|Check Limit| Service(Rate Limiter Service)
    Service -->|EVAL Lua Script| Redis[(Redis Node)]
    Redis -->|1 or 0| Service
    Service -->|Status| App
    App -->|200 OK or 429| Client
```

---

## 🛠 Prerequisites

Ensure you have the following installed on your local development environment:
- **Java 17** or higher
- **Maven 3.6+**
- **Docker** & **Docker Compose** (For provisioning local Redis instance)
- **Git**

---

## 🚦 Getting Started

### 1. Provision Redis

A convenience script is provided to spin up a Dockerized Redis 7 instance.

```bash
# Make the script executable
chmod +x setup-redis.sh

# Spin up the container
./setup-redis.sh
```

### 2. Build the Application

Compile the project and package it into an executable JAR.

```bash
mvn clean package
```

### 3. Run the Application

```bash
mvn spring-boot:run
```
The application will boot up on `http://localhost:8080`.

---

## 📡 API Reference

### 1. Execute Protected Request
Validates the request against the rate limiter.

- **URL:** `/api/data`
- **Method:** `POST`
- **Headers:** 
  - `X-API-Key`: `String` (Required) - Unique identifier for the client.

**Response (Success - `200 OK`)**
```http
HTTP/1.1 200 OK
X-RateLimit-Limit: 10
X-RateLimit-Remaining: 9
X-RateLimit-Reset: 1716382092100

Data processed successfully
```

**Response (Rate Limited - `429 Too Many Requests`)**
```http
HTTP/1.1 429 Too Many Requests
X-RateLimit-Limit: 10
X-RateLimit-Remaining: 0
X-RateLimit-Reset: 1716382092100

Too Many Requests
```

### 2. Configure Client Rate Limits
Dynamically adjust the requests-per-minute for a specific API Key. Unconfigured keys fall back to a default of **10 req/min**.

- **URL:** `/api/rate-limit/configure`
- **Method:** `POST`
- **Content-Type:** `application/json`

**Payload:**
```json
{
  "apiKey": "client_alpha",
  "requestsPerMinute": 100
}
```

### 3. Check Status
Inspect the current state of a client's rate limit window without consuming a request token.

- **URL:** `/api/rate-limit/status/{apiKey}`
- **Method:** `GET`

**Response (`200 OK`):**
```json
{
  "limit": 100,
  "remaining": 99,
  "reset": 1716382092100
}
```

### 4. Reset Limits
Clear the request log for a specific API key immediately.

- **URL:** `/api/rate-limit/reset/{apiKey}`
- **Method:** `DELETE`

---

## 🧠 How It Works

This service implements the **Sliding Window Log** algorithm. 
1. Incoming request timestamps are stored in a **Redis Sorted Set (ZSet)**, keyed by the `X-API-Key`.
2. A **Lua Script** executes atomically on the Redis server:
   - Removes all timestamps older than the current rolling window (`ZREMRANGEBYSCORE`).
   - Counts the remaining valid timestamps (`ZCARD`).
   - If the count is below the configured limit, it adds the current timestamp (`ZADD`) and allows the request.
   - Sets a TTL (`EXPIRE`) equal to the window size to ensure orphaned data is automatically garbage collected.

Using a Lua script prevents race conditions where concurrent requests might incorrectly read the same `remaining` count before modifying the set.

---

## 🛡 Resilience & Error Handling

- **Fail-Open Policy:** If the Redis cluster becomes unreachable, the `RateLimiterService` intercepts the connection exception and defaults to allowing the request (`return true`). This prevents a caching layer outage from completely halting core business operations.
- **Memory Safety:** Every API Key entry receives a TTL. Even if an API Key sends a burst of traffic and disappears, Redis will reclaim the memory autonomously.
