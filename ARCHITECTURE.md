# Architecture

```text
Client / Evaluator
      |
      v
Spring Boot modular monolith
  | Orders API ---- PostgreSQL (orders, payment_events)
  | Rider API ----- Redis GEO + last_seen
  | Payment API --- HMAC verification -> PostgreSQL event dedupe
  | Dispatch ------ Redis queue (to implement) -> worker (to implement)
  | Tracking ------ SSE endpoint (snapshot starter; stream publisher to implement)
  | Support ------- order lookup (AI tool calling to implement)
  | OpenAPI -------- /docs
```

## Data ownership
- PostgreSQL is the source of truth for orders, payment events, and assignments.
- Redis is a fast, ephemeral index for live rider locations, availability, offers, and dispatch work.
- Never rely on Redis alone for permanent payment/order state.

## Key trade-offs
- Modular monolith is easier to run and debug than microservices under a short build window.
- Redis GEO supports nearby-rider lookup; database transaction/locking must still decide the winner.
- SSE is appropriate for one-way server-to-customer tracking; WebSocket is unnecessary unless clients must send frequent messages back.
- A transactional outbox is recommended to avoid losing dispatch events between a PostgreSQL commit and Redis enqueue.
