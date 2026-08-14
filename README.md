# LLM Gateway

A self-hosted **LLM API Gateway** built with **Spring Boot 4 (WebFlux)** that sits in front of a local [Ollama](https://ollama.com) instance and exposes an OpenAI-compatible REST API — with API-key auth, token-bucket rate limiting, Redis response caching, PostgreSQL request logging, and Prometheus metrics.

Built to explore what it takes to run LLM inference as a production service rather than just calling a hosted API — auth, rate limiting, caching, observability, and streaming, all handled at the gateway layer.

## Why this project

Most "AI projects" are a thin wrapper around a hosted API. This one treats the LLM as a backend resource that needs the same production concerns as any other service: authentication, rate limiting, caching, structured logging, and metrics — implemented reactively end-to-end with Spring WebFlux instead of blocking I/O.

## Features

- **OpenAI-compatible endpoints** — `/v1/chat/completions` and `/v1/models` follow the OpenAI request/response shape, so existing OpenAI SDK clients can point at this gateway with minimal changes.
- **Streaming responses** — `/v1/chat/stream` streams tokens back over Server-Sent Events (SSE) using Reactor `Flux`, non-blocking end to end.
- **API key authentication** — a reactive `WebFilter` validates a `Bearer` token on every request before it reaches a controller, with public paths (health, actuator) whitelisted.
- **Per-key rate limiting** — token-bucket algorithm (Bucket4j): 10 requests/minute sustained with a burst capacity of 15, tracked independently per API key.
- **Redis response caching** — identical prompts (hashed by model + full message history) are served from Redis on a 30-minute TTL instead of re-hitting the model, with cache hit/miss tracked as metrics.
- **PostgreSQL request logging** — every request (prompt, response, latency, cache hit/miss, status code, estimated token counts) is persisted asynchronously via Spring Data JPA, without blocking the response path.
- **Prometheus metrics** — request latency per model, cache hit/miss counters, and error counters exposed via Micrometer at `/actuator/prometheus`.
- **Tiered access** — `free` vs `premium` API key tiers gate admin-only operations (cache clearing, usage stats, recent logs).

## Architecture

```
Client
  │
  ▼
ApiKeyAuthFilter (WebFilter)  ── validates Bearer token, tags request with API key
  │
  ▼
ChatController  ── /v1/chat/completions, /v1/chat/stream, /v1/models, /v1/rate-limit
  │
  ├── RateLimiterService  ── Bucket4j token bucket, per API key
  ├── CacheService        ── Redis GET/SET on prompt-hash key (30 min TTL)
  ├── OllamaService        ── reactive WebClient → Ollama /api/generate (blocking + streaming)
  └── MetricsService        ── Micrometer counters/timers + async PostgreSQL log write
  │
  ▼
Ollama (local inference runtime)
```

## Tech stack

| Layer | Technology |
|---|---|
| Framework | Spring Boot 4.1, Spring WebFlux (fully reactive, non-blocking) |
| LLM runtime | Ollama (default model: `llama3.2:3b`, swappable per request) |
| Caching | Redis (Reactive Redis Template) |
| Persistence | PostgreSQL + Spring Data JPA |
| Rate limiting | Bucket4j (token bucket algorithm) |
| Metrics | Micrometer + Prometheus |
| Build | Maven |
| Language | Java 17 |

## API Reference

All endpoints except `/health` and `/actuator/*` require an `Authorization: Bearer <api-key>` header.

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/v1/chat/completions` | Non-streaming chat completion (OpenAI-style request/response) |
| `POST` | `/v1/chat/stream` | Streaming chat completion via SSE |
| `GET` | `/v1/models` | List available models |
| `GET` | `/v1/rate-limit` | Check remaining rate-limit tokens for the current key |
| `DELETE` | `/v1/admin/cache` | Clear the response cache (premium tier only) |
| `GET` | `/v1/admin/stats` | Aggregate usage stats — total requests, cache hit rate (premium tier only) |
| `GET` | `/v1/admin/logs/recent` | Recent request logs (premium tier only) |
| `GET` | `/health` / `/v1/health` | Public health check |

### Example request

```bash
curl -X POST http://localhost:8080/v1/chat/completions \
  -H "Authorization: Bearer test-key-123" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "llama3.2:3b",
    "messages": [
      {"role": "user", "content": "Explain reactive programming in one sentence."}
    ]
  }'
```

### Streaming example

```bash
curl -N -X POST http://localhost:8080/v1/chat/stream \
  -H "Authorization: Bearer test-key-123" \
  -H "Content-Type: application/json" \
  -d '{"model": "llama3.2:3b", "messages": [{"role": "user", "content": "Write a haiku about Kafka queues."}]}'
```

## Getting started

### Prerequisites

- Java 17+
- [Ollama](https://ollama.com) installed locally, with a model pulled: `ollama pull llama3.2:3b`
- Redis running on `localhost:6379`
- PostgreSQL running on `localhost:5432` with a `llmgateway` database/user (see `application.yaml`)

### Run

```bash
git clone https://github.com/dishankkumaryadav/llm-gateway.git
cd llm-gateway
./mvnw spring-boot:run
```

The service starts on `http://localhost:8080`. Two API keys are seeded at startup for testing:

| Key | Tier | Rate limit |
|---|---|---|
| `test-key-123` | free | 10 req/min |
| `premium-key-456` | premium | 100 req/min, admin access |

### Metrics

Prometheus-formatted metrics are exposed at `http://localhost:8080/actuator/prometheus`. Actuator health/info endpoints are available at `/actuator/health` and `/actuator/info`.

## What this project demonstrates

- Building a fully reactive request pipeline in Spring WebFlux — auth filter, service calls, caching, and database writes composed with `Mono`/`Flux` rather than blocking threads.
- Implementing infrastructure-level concerns (auth, rate limiting, caching, observability) around an LLM rather than just prompting one.
- Designing an API-compatible layer (OpenAI request/response shape) so the gateway is a drop-in replacement for existing tooling.
- Asynchronous, non-blocking audit logging that doesn't add latency to the request path.

![img.png](img.png)