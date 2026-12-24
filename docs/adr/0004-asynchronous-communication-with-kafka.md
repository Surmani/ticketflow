# 0004. Asynchronous communication with Kafka

- **Status:** Accepted
- **Date:** 2026-12-24

## Context
A purchase spans several services: an order is created, a payment is processed, a ticket is
issued and the customer is notified. Chaining synchronous HTTP calls would make the slowest or
least available service a bottleneck for the whole flow.

## Decision
Services publish domain events (`OrderCreated`, `PaymentConfirmed`, `PaymentFailed`,
`TicketIssued`) to Apache Kafka. Events are written with the **transactional outbox** pattern, so a
database change and its event are never out of sync. Topics are created explicitly; automatic
topic creation is disabled.

## Consequences
- A temporary failure in one service does not break the purchase flow; events are processed
  when it recovers.
- New consumers can react to existing events without changing the producers.
- Consumers must be idempotent, because events can be delivered more than once.
- The flow is eventually consistent and harder to debug than synchronous calls.

## Alternatives considered
- **Synchronous REST between services:** simpler, but tightly couples availability.
- **RabbitMQ:** a good fit for task queues; Kafka was chosen for its durable, replayable event log.
