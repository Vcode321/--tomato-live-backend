# Tomato Live — Backend starter

Java 21 + Spring Boot + PostgreSQL + Redis. This is a runnable integration starter, not yet a submission-complete implementation of every evaluation requirement.

## What is connected
- PostgreSQL via Spring Data JPA: orders and payment event records.
- Redis: rider GEO location and last-seen timestamp; order idempotency key cache.
- REST: create/get/update order, rider location, offer endpoints, payment webhook, evaluation actor hook, support lookup.
- SSE endpoint: `GET /api/orders/{id}/track` emits the current order snapshot.
- OpenAPI UI: `/docs` (JSON spec at `/v3/api-docs`).

## Run locally (Windows)
1. Install Docker Desktop and start it.
2. In this folder run: `docker compose up -d`
3. Install Maven (or import as Existing Maven Project in Eclipse).
4. Copy `.env.example` to `.env` and set environment variables in your Run Configuration. Spring does not automatically load `.env`.
5. Run `mvn spring-boot:run`.
6. Open `http://localhost:8080/docs`.

Default local DB: `tomato_live`, user `tomato`, password `tomato_local_password`.

## Important implementation gaps before evaluation
This starter deliberately exposes the remaining work rather than pretending it is finished:
- JWT authentication and role enforcement are not implemented yet. Security currently permits requests for local integration testing.
- Dispatch queue/worker, 30-second offer expiry, atomic rider capacity reservation, and accept race protection still need implementation.
- SSE currently sends one snapshot; it is not yet a continuous Redis-backed location stream.
- Support endpoint uses deterministic order lookup, not an external AI tool-calling model.
- Eval actor hook creates development actor identities; it does not yet issue signed JWTs.
- Rider offer list currently returns an empty list until dispatch is implemented.
- Add transactional outbox before production-grade DB-to-Redis dispatch.
Do not deploy this starter as a secure production service.

## Required evaluator webhook
Webhook secret default is `whsec_aiopen_r2_test` for local evaluation. Never commit production secrets.
Signature: HMAC-SHA256(secret, `${t}.${rawBody}`), header `X-Signature: t=<unix>,v1=<hex>`.

## Main flow intended
Customer creates order with Idempotency-Key -> payment webhook verifies and marks paid -> restaurant marks READY -> async dispatch worker finds nearby available rider -> offer expires in 30 seconds -> rider accepts atomically -> customer subscribes to SSE tracking -> status/location updates flow to customer.

## Suggested next completion order
1. JWT + actor tokens and role checks.
2. Dispatch queue + worker + atomic assignment/capacity transaction.
3. Offer expiry and retry to next rider.
4. Continuous SSE event publisher and ETA.
5. AI provider tool-calling integration.
6. Concurrency integration tests and 200-order/100-rider simulator.
