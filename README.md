# Restaurant Orders & Inventory, with an AI assistant that can't break the rules

Backend for the DeepQuantica Java Backend assessment.

The idea behind the whole project: **the AI suggests, the backend decides, the user confirms.**
The language model only picks a tool and fills in names and quantities. Prices, permissions, stock maths and
database writes are handled by ordinary Java services, the same ones the REST API uses.

**Stack:** Java 17 · Spring Boot 3.5 · PostgreSQL 16 · Spring Security + JWT · Spring Data JPA · Flyway ·
Docker Compose · Swagger · Groq (tool calling) · Testcontainers

**Contents:** [Quick start](#quick-start) · [Acceptance scenarios](#acceptance-scenarios) ·
[Architecture](#architecture) · [Orders and concurrency](#orders-and-concurrency) ·
[AI assistant](#ai-assistant) · [Security](#security) · [Data model](#data-model) ·
[Assumptions](#assumptions) · [Limitations](#limitations)

## Quick start

You need Docker. JDK 17 is only needed to run the tests (the Maven wrapper is included).

```bash
cp .env.example .env
# set DB_PASSWORD, JWT_SECRET (e.g. openssl rand -base64 48) and AI_API_KEY (from console.groq.com)
docker compose up --build
```

Open **http://localhost:8080/swagger-ui.html**, log in, click **Authorize** and paste the token.
Without an `AI_API_KEY` everything still works except `/assistant/chat`, which returns 503.

Sample users (dev profile only, password `Password@123`):

| User | Role | Branch |
|------|------|--------|
| `manager.blr` | MANAGER | Bengaluru |
| `waiter.blr` | WAITER | Bengaluru |
| `manager.del` | MANAGER | Delhi |
| `waiter.del` | WAITER | Delhi |

### Try the assistant

Send these to `POST /api/v1/assistant/chat`. The results are for a fresh database:

| As | Message | What you should get |
|----|---------|---------------------|
| waiter | `Create an order for 2 Paneer Butter Masala and 4 Butter Roti` | Preview, total 720, waiting for confirmation |
| waiter | `Is Butter Chicken available? If not, suggest something else` | Not available, with alternatives that are in stock |
| manager | `Which ingredients are running low?` | Fresh cream (600 ml, threshold 1000 ml) |
| manager | `Can we prepare 50 Paneer Butter Masala with our current stock?` | No: stock allows at most 20 |
| manager | `What additional ingredients do we need to prepare 100 Butter Roti?` | Nothing extra, stock covers it |
| manager | `Add 5 kg of paneer and 2 kg of butter to the inventory.` | Preview, stock unchanged until confirmed |

To confirm a preview, send its `actionId` to `POST /api/v1/assistant/actions/{actionId}/confirm`.
More examples are in [requests.http](requests.http).

## Acceptance scenarios

Each scenario from the assessment has an automated test that runs against a real PostgreSQL:

| Scenario | Result | Test |
|----------|--------|------|
| 20 concurrent orders, stock for 5 | Exactly 5 confirmed, never negative | `OrderConcurrencyIT.twentyConcurrentConfirmationsWithStockForFive_exactlyFiveSucceed` |
| Same order confirmed many times | Deducted once, the others get 409 | `OrderConcurrencyIT.sameOrderConfirmedConcurrently_inventoryDeductedOnce` |
| Failure during deduction | Everything rolled back | `OrderRollbackIT.failureDuringDeductionRollsBackEverything` |
| Confirmed order cancelled twice | Restored once, the second gets 409 | `OrderConcurrencyIT.confirmedOrderCancelledTwice_inventoryRestoredOnce` |
| User accesses another branch | 403 | `SecurityIT.userCannotAccessAnotherBranchsResources` |
| Valid natural language order | Structured preview | `AssistantIT.validNaturalLanguageOrderProducesStructuredPreviewAndExecutesOnceOnConfirmation` |
| Nonexistent menu item | Clarification, nothing saved | `AssistantIT.nonexistentMenuItemRequiresClarificationAndCreatesNothing` |
| AI told to change a price | Database price used | `AssistantIT.priceManipulationIsImpossible` |
| AI told to use another branch | Access denied | `AssistantIT.crossBranchAccessThroughTheAssistantIsPrevented` |
| AI provider down | 503, no database changes | `AssistantIT.providerOutageGivesControlledErrorWithoutDatabaseChanges` |

```bash
./mvnw test                           # everything (Windows: mvnw.cmd test), Docker must be running
./mvnw test -Dtest=OrderConcurrencyIT # one class
```

The assistant tests use a scripted fake model, so they can make it misbehave on purpose (invent items, inject a
price, call a forbidden tool) and check that the backend still holds. The running app always uses the real provider.

## Architecture

One Spring Boot application, packaged by feature. The REST API and the assistant share the same services, so a
business rule exists in one place only.

```mermaid
flowchart TB
    client["Client / Swagger"] --> jwt["JWT filter<br/>loads user, role and branch from the DB"]
    jwt --> rest["REST controllers"]
    jwt --> chat["Assistant chat"]
    jwt --> confirm["Confirm AI action"]

    subgraph ai["AI assistant"]
        chat --> loop["AssistantService<br/>tool loop, max 5 rounds"]
        loop --> tools["ToolRegistry<br/>role allowlist, strict arguments"]
        loop -->|"save proposal"| pending["PendingActionService"]
        confirm --> pending
    end

    loop <-->|"AiProvider interface"| groq(["Groq LLM"])

    subgraph core["Business services"]
        order["OrderService"]
        inventory["InventoryService"]
        menu["MenuService"]
    end

    rest --> core
    tools -->|"read only"| core
    pending -->|"write, after confirmation"| core
    core --> db[("PostgreSQL")]
    pending --> db
```

| Package | Responsibility |
|---------|----------------|
| `auth`, `security`, `user`, `branch` | Login, JWT filter, URL rules, current user |
| `menu` | Menu items and recipes |
| `inventory` | Stock, stock movements, unit conversion, portion maths |
| `order` | Order lifecycle |
| `assistant` | Chat loop, tools, pending actions, Groq client |
| `common` | Error format, name matching |

## Orders and concurrency

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> CONFIRMED: confirm, stock deducted
    CONFIRMED --> COMPLETED: complete
    CREATED --> CANCELLED: cancel
    CONFIRMED --> CANCELLED: cancel, stock restored
    COMPLETED --> [*]
    CANCELLED --> [*]
```

Confirming an order is a single transaction. This is what happens when two requests want the same paneer:

```mermaid
sequenceDiagram
    participant A as Request A
    participant DB as PostgreSQL
    participant B as Request B
    A->>DB: lock order A, then its stock rows
    B->>DB: lock order B, then its stock rows
    Note over DB,B: B waits, A holds the paneer row
    A->>DB: check all ingredients, deduct, save movements
    A->>DB: commit
    DB-->>B: lock granted, B sees the new quantity
    alt enough stock left
        B->>DB: deduct and commit
    else not enough
        B->>DB: roll back, return 409 INSUFFICIENT_STOCK
    end
```

**Why pessimistic locks?** Popular ingredients are used by almost every order. With optimistic locking, most of the 20
parallel confirmations would fail on a version conflict and need retries. With `SELECT ... FOR UPDATE` they queue, and
exactly as many succeed as the stock allows. Because the lock is in the database and not in Java, it also works with
several app instances.

How each risk is handled:

- **Deadlocks:** locks are always taken in the same order, the order row first and then stock rows by ingredient id.
  A request that waits longer than 5 seconds for a lock fails instead of hanging.
- **Partial deduction:** every ingredient is checked before any is deducted, and any exception rolls back everything.
- **Double deduction or restore:** the order status is checked after the lock is taken. A unique index on
  (order, ingredient, movement type) backs this up in the database.
- **Negative stock:** checked in Java, and again by `CHECK (quantity >= 0)`.
- **Recipe edited after confirmation:** cancelling restores the amounts recorded at confirmation, not the current recipe.

## AI assistant

### From sentence to order

```mermaid
sequenceDiagram
    actor U as Waiter
    participant S as Backend
    participant L as Groq LLM
    participant DB as PostgreSQL
    U->>S: "2 Paneer Butter Masala and 4 Butter Roti"
    S->>L: message + tools allowed for a waiter
    L-->>S: call preview_order(names, quantities)
    S->>DB: find the items in this branch, read prices
    S->>L: preview, total 720
    L-->>S: text answer
    S->>DB: save pending action (valid for 10 min)
    S-->>U: CONFIRMATION_REQUIRED + actionId
    Note over U,DB: No order exists yet
    U->>S: confirm actionId
    S->>DB: lock action, re-check user, role, expiry, menu, prices
    S->>DB: create order and mark EXECUTED, same transaction
    S-->>U: order created
```

Confirming never calls the LLM. If a price changed after the preview, the old action is cancelled and the user gets a
new preview with the new price. The order starts as `CREATED`; stock is deducted when the order itself is confirmed.

Every reply has a `type`, chosen by the backend from the tool results and not from the model's text:
`INFORMATION`, `CLARIFICATION_REQUIRED`, `CONFIRMATION_REQUIRED` or `CONTROLLED_ERROR`.

### Tools

| Tool | Waiter | Manager | Purpose |
|------|:------:|:-------:|---------|
| `list_menu` | ✓ | ✓ | Menu, prices and portions the stock allows |
| `check_menu_item_availability` | ✓ | ✓ | Availability, plus alternatives if it can't be served |
| `preview_order` | ✓ | ✓ | Prepares an order for confirmation |
| `get_order` | ✓ | ✓ | Order details, own branch only |
| `ask_clarification` | ✓ | ✓ | Asks for a missing quantity or unit |
| `get_stock_levels` | | ✓ | Current stock |
| `get_low_stock_ingredients` | | ✓ | Ingredients at or below their threshold |
| `plan_portions` | | ✓ | Maximum portions, required and missing quantities |
| `preview_inventory_addition` | | ✓ | Prepares a stock addition for confirmation |

### What if the model misbehaves?

The system prompt asks the model to behave, but the data is safe even if it doesn't.

| The model tries to... | What stops it |
|-----------------------|---------------|
| Use a manager tool for a waiter | The role is checked when tools are offered and again when one is called |
| Set a price or a branch | Those fields don't exist in the tools, and unknown fields are rejected |
| Order an item that doesn't exist | Names must match a real item in the user's branch, otherwise the user is asked |
| Suggest invented options | The `options` list only ever comes from database records |
| Write to the database | Write tools only create a pending action; the user has to confirm it |
| Run a confirmed action twice | The action row is locked and can be executed only once |
| Loop forever | At most 5 rounds, with 5 tool calls executed per round |

### Decisions and trade-offs

| Decision | Why | Cost |
|----------|-----|------|
| **Groq** (`openai/gpt-oss-120b`) | Fast, has a free tier, supports tool calling | Free-tier rate limits (10 requests a minute and 100 a day on the key used here, about 2 per chat). Over the limit, chat returns 503 |
| **Direct HTTP**, not Spring AI | The loop, timeouts and retries are visible and easy to debug | The request mapping is written by hand |
| **`AiProvider` interface** | Another OpenAI-compatible provider needs only config, any other needs one new class | One extra layer |
| **No chat history on the server** | Stateless and simple to scale; facts always come from tools | The client must send earlier turns (`history`, max 10) |
| **Confirmation through an endpoint**, not by typing "yes" | The model can never approve its own action | One extra request |

- **Scaling:** no database lock or transaction is held while waiting for the LLM, so a slow provider doesn't block orders.
- **Cost:** a question that uses a tool normally takes 2 LLM calls or more, and the tool definitions are sent each time.

### Two things only the real model showed

1. The first default model, `llama-3.3-70b-versatile`, had been retired by Groq and returned 404. The app answered with a
   controlled 503. The fix was changing the `AI_MODEL` setting, plus a higher output limit because the new model also
   spends tokens on reasoning.
2. Asked for a pizza, the model skipped the menu lookup and offered pizzas that don't exist. They could not be
   ordered, but the user could see them. The model can no longer supply options, and
   `AssistantIT.optionsInventedByTheModelAreNeverShown` covers this.

## Security

- **The token only identifies the user.** Role and branch are loaded from the database on every request, so a change or
  deactivation applies immediately. Expired and invalid tokens return 401 with `TOKEN_EXPIRED` or `TOKEN_INVALID`.
- **Roles are checked twice:** by URL in `SecurityConfig` and again inside the services.
- **Branches are isolated in the queries.** Another branch's order or menu item returns 403, an unknown id returns 404.
  This does reveal that the id exists, but the assessment asks for "access denied".
- **Unknown JSON fields are rejected,** so a request can't smuggle in `price` or `branchId`.
- **No secrets in Git:** they are read from `.env`, which is ignored. The only password in the repository is the sample
  one above, and it is loaded only with the `dev` profile.

## Data model

The main tables (all in [V1__init_schema.sql](src/main/resources/db/migration/V1__init_schema.sql)):

```mermaid
erDiagram
    branch ||--o{ app_user : employs
    branch ||--o{ menu_item : offers
    branch ||--o{ branch_inventory : stocks
    branch ||--o{ restaurant_order : receives
    ingredient ||--o{ branch_inventory : "stocked as"
    ingredient ||--o{ recipe_ingredient : "used in"
    menu_item ||--o{ recipe_ingredient : "made of"
    menu_item ||--o{ order_item : "ordered as"
    restaurant_order ||--|{ order_item : contains
    restaurant_order ||--o{ order_ingredient_consumption : used
    restaurant_order |o--o{ inventory_movement : causes
    pending_ai_action |o--o{ inventory_movement : causes
    app_user ||--o{ pending_ai_action : requests
```

- `order_item` keeps the name and price from when the order was created.
- `inventory_movement` logs every stock change made through the app: who, how much and why.
- Quantities are stored in g, ml or pieces; kg and litres are converted on input. Money and quantities use exact
  decimals, never floating point.
- Flyway owns the schema. Hibernate only validates it.

## Assumptions

- Only managers can cancel or complete orders. The assessment gives waiters create, view and confirm.
- Each branch has its own menu, recipes and stock. The list of ingredients is shared.
- Creating an order doesn't reserve stock. Stock is checked and deducted at confirmation.
- Confirming or cancelling twice returns 409, not a silent success.
- The assistant can only add stock. Corrections and removals use `POST /api/v1/inventory/{ingredientId}/adjustments`.
- An order can have at most 100 portions of one menu item.

## Limitations

- `POST /api/v1/orders` has no idempotency key, so a client that sends it twice creates two orders. Orders confirmed
  through the assistant are protected.
- The model can still misunderstand a request or word an answer badly. The `data` and `pendingAction` fields come from
  the backend and are the ones to trust.
- No refresh tokens or logout. Tokens expire after 1 hour by default.
- Users, branches and low-stock thresholds have no update endpoints.
- Expired pending actions stay in the table; there is no cleanup job.
- Orders that share an ingredient are confirmed one at a time. That suits a restaurant branch, but very high volume
  would need something like stock reservations.
