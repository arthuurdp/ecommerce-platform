# Events

Services tell each other what happened through Kafka. This page is the contract between the service that produces an event and the services that consume it.

## Envelope

Every message is a JSON object with the same four fields:

```json
{
  "eventId": "7d0b7c1e-2f43-4a53-9a55-0f0f6f7f3c11",
  "type": "UserRegistered",
  "occurredAt": "2026-12-24T11:17:35.030662625Z",
  "payload": {
    "userId": "019b4f5e-6c1a-7a3e-8d57-3b1f0c2a9e44",
    "email": "alice@example.com"
  }
}
```

| Field | Meaning |
|---|---|
| `eventId` | UUID that identifies this event. It stays the same if the event is delivered again |
| `type` | Name of the event, which tells the consumer how to read `payload` |
| `occurredAt` | When it happened, in UTC (ISO 8601) |
| `payload` | The data of the event, described below for each type |

## Delivery rules

- **At least once.** An event can arrive more than once. Consumers store the `eventId` of each event they process and ignore repeats.
- **Ordered per key.** Events with the same key arrive in the order they happened. There is no order between different keys.
- **Not immediate.** Events are saved in the producer's database first and sent about a second later. If Kafka is down, they are sent when it comes back.

## Messages that cannot be processed

A consumer retries a failed message 3 times, one second apart. If it still fails, the message goes to a dead letter topic named after the original one, such as `catalog.events.DLT`, and the consumer moves on. A message that is not valid JSON goes there without retries.

## Changing an event

- New fields can be added to a payload, so consumers must ignore fields they do not know.
- New event types can appear on an existing topic, so consumers must skip types they do not handle.
- Existing fields are never renamed, removed or given another meaning. A change like that needs a new event type.

## Catalog

| Event | Topic | Key | Producer | Consumers |
|---|---|---|---|---|
| [`UserRegistered`](#userregistered) | `auth.events` | account ID | auth-service | user-service |
| [`ProductCreated`](#productcreated) | `catalog.events` | product ID | catalog-service | inventory-service |

### `UserRegistered`

An account was created. This includes the admin account that auth-service creates at startup.

user-service creates an empty profile for the account, unless it already has one. It ignores `email`: auth-service stays the only owner of the email.

| Field | Type | Meaning |
|---|---|---|
| `userId` | UUID | ID of the account, the same as the `sub` claim in its access tokens |
| `email` | string | Email of the account, trimmed and in lower case |

### `ProductCreated`

A product was added to the catalog. Updating, activating or deactivating a product does not send an event.

inventory-service creates the product's stock with 0 units, unless an admin has already set it.

| Field | Type | Meaning |
|---|---|---|
| `productId` | UUID | ID of the product |
