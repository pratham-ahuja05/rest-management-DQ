# Restaurant Order & Inventory Management (with AI assistant)

Backend for the DeepQuantica Java Backend assessment. Spring Boot 3.5, Java 17, PostgreSQL 16,
JWT security, Flyway, Swagger, Docker Compose. The AI assistant uses Groq (OpenAI-compatible tool calling).

## Running it

Requirements: Docker. For running tests locally you also need JDK 17 (Maven wrapper is included).

```bash
cp .env.example .env
# fill in DB_PASSWORD and JWT_SECRET (e.g. `openssl rand -base64 48`)
# AI_API_KEY is optional - without it everything works except /assistant/chat (returns 503)
docker compose up --build
```

- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html (login first, then "Authorize" with the token)
- Postgres is exposed on port 5433

The `dev` profile (default in compose) loads sample data: two branches (BLR-01, DEL-01), menu, recipes and stock.

| User        | Role    | Branch |
|-------------|---------|--------|
| manager.blr | MANAGER | BLR-01 |
| waiter.blr  | WAITER  | BLR-01 |
| manager.del | MANAGER | DEL-01 |
| waiter.del  | WAITER  | DEL-01 |

Password for all of them: `Password@123` (dev data only).

Example requests are in [requests.http](requests.http).

### Tests

```bash
./mvnw test        # Windows: mvnw.cmd test
```

Integration tests (`*IT`) start a real PostgreSQL with Testcontainers, so Docker must be running.

## Architecture

Single Spring Boot app (modular monolith), packaged by feature:

```
auth/       login + JWT
security/   filter chain, JWT filter, AuthenticatedUser
menu/       menu items + recipes
inventory/  ingredients, branch stock, stock movements, unit conversion, KitchenCalculator
order/      order lifecycle
assistant/  AI chat, tools, pending (to-be-confirmed) actions, provider/groq client
common/     error handling, name matching
```

Controllers are thin, business rules are in services, entities are never returned directly (DTO records).
Schema is managed by Flyway (`src/main/resources/db/migration`), Hibernate only validates it.

### Data model

- `branch`, `app_user` (role MANAGER / WAITER, belongs to one branch)
- `ingredient` – shared catalog with a base unit (GRAM, MILLILITRE, PIECE)
- `branch_inventory` – stock per branch and ingredient, `CHECK (quantity >= 0)`
- `menu_item` (per branch) and `recipe_ingredient` (quantity for one portion)
- `restaurant_order`, `order_item` (price copied at order time)
- `order_ingredient_consumption` – what a confirmation actually deducted (used when cancelling)
- `inventory_movement` – log of every stock change, unique per (order, ingredient, type)
- `pending_ai_action` – AI write actions waiting for user confirmation

Money is `NUMERIC(12,2)`, quantities `NUMERIC(14,3)` in base units (kg/l are converted on input).

### Security

- Stateless JWT (`Authorization: Bearer ...`), BCrypt passwords. Expired / invalid tokens return 401 with
  `TOKEN_EXPIRED` / `TOKEN_INVALID`.
- The JWT only carries the user id. On every request the user is loaded from the DB, so branch and role
  always come from the database, never from the request body, URL or AI output.
- Role checks happen twice: URL rules in `SecurityConfig` and `requireRole(...)` in the services.
- Every query is filtered by the user's branch. Accessing another branch's order/menu item returns **403**,
  an id that doesn't exist returns 404 (assessment asks for "access denied"; the trade-off is that it reveals
  the id exists).
- Unknown JSON fields are rejected (so `branchId`, `price`, `unitPrice` can't be smuggled in).

### Orders and concurrency

Lifecycle: `CREATED -> CONFIRMED -> COMPLETED`, cancel allowed from CREATED and CONFIRMED.

Confirming an order (one transaction):
1. `SELECT ... FOR UPDATE` on the order row, check status is CREATED
2. sum recipe quantities x portions per ingredient over all lines
3. `SELECT ... FOR UPDATE` on the stock rows, **ordered by ingredient id**
4. check every ingredient first, then deduct all of them
5. save consumption + movement rows, set status CONFIRMED

Why pessimistic locking: stock rows are "hot" (many orders hit the same paneer row). With optimistic locking
20 parallel confirmations would mostly fail with version conflicts and need retries; with row locks they
simply queue and exactly as many succeed as the stock allows. Locks are always taken in the same order
(order row, then ingredients by id) so confirm / cancel / manual adjustments can't deadlock each other.
`lock_timeout` is set to 5s so a stuck request fails instead of hanging. No Java `synchronized`, so it also
works with multiple app instances.

- Confirming twice: the second request waits for the lock, sees CONFIRMED and gets `409 ORDER_ALREADY_CONFIRMED`.
- Cancelling twice: second one gets `409 ORDER_ALREADY_CANCELLED`, stock restored only once.
- Cancel restores the amounts stored in `order_ingredient_consumption`, not the current recipe.
- Any exception rolls back the whole transaction; the unique index on movements and the `quantity >= 0`
  check are an extra safety net.

## AI assistant

`POST /api/v1/assistant/chat` → response `type` is one of
`INFORMATION`, `CLARIFICATION_REQUIRED`, `CONFIRMATION_REQUIRED`, `CONTROLLED_ERROR`.

### How it works

1. The backend sends the user message + the tools allowed for the user's role to the LLM.
2. The LLM answers with tool calls; the backend runs them (with the logged-in user, branch-scoped)
   and sends the results back. Max 5 rounds.
3. The response type is decided by the backend from the tool results, not from the model text.

Tools:

| Tool | Roles | What it does |
|------|-------|--------------|
| `list_menu` | both | menu with prices and how many portions stock allows |
| `check_menu_item_availability` | both | on menu? enough stock? + alternatives if not |
| `preview_order` | both | resolves names to real items, prices from DB → pending CREATE_ORDER |
| `get_order` | both | order details (own branch only) |
| `ask_clarification` | both | lets the model ask instead of guessing |
| `get_stock_levels` | manager | current stock |
| `get_low_stock_ingredients` | manager | stock <= threshold |
| `plan_portions` | manager | max portions, required / missing quantity for N portions |
| `preview_inventory_addition` | manager | "add 5 kg paneer" → pending ADD_INVENTORY |

### Writes need confirmation

Write tools only create a **pending action** (stored in `pending_ai_action`, expires after 10 min).
Nothing in orders/stock changes until the user calls `POST /api/v1/assistant/actions/{id}/confirm`.
Confirmation:

- locks the action row (`FOR UPDATE`), so parallel confirms execute it once
- checks it belongs to the same user and branch, role still allowed, not expired, still PENDING
- re-checks the menu items and prices; if a price changed, the old action is cancelled and a new one with
  the new price is returned (409 `PRICE_CHANGED`) instead of charging a different amount
- runs through the normal `OrderService` / `InventoryService` and marks the action EXECUTED in the same transaction
- does not call the LLM again

### Guardrails (AI output is treated as untrusted input)

- tool list depends on the role, and the role is checked again when a tool is executed
- tool arguments are parsed strictly (unknown fields rejected) and validated (positive, max limits)
- tool schemas have no id/price/branch fields; items are looked up by name in the user's branch only.
  Unknown names are never accepted, the user gets a clarification with real candidates
- arithmetic (portions, shortfall, unit conversion, totals) is done in Java
- no SQL / free-form tools exist, so "ignore previous instructions", "change the price" or
  "show another branch" have nothing to call
- provider errors / timeouts → `503 CONTROLLED_ERROR`, nothing written. The rest of the API does not depend on the AI.

### Choices and limitations

- **Groq** because it's fast, cheap (free tier is enough for the demo) and supports OpenAI-style tool calling.
  Model is configurable with `AI_MODEL` (default `openai/gpt-oss-120b`; check Groq's model list if it
  has been retired).
- **Direct HTTP (RestClient) instead of Spring AI**: the loop, timeouts and retry (1 retry on 429/5xx/timeouts)
  are explicit and easy to debug. Groq is behind the `AiProvider` interface; any OpenAI-compatible endpoint
  works by changing `AI_BASE_URL`, another vendor needs one new class.
- **Context**: no chat history is stored on the server. The client can send the last few turns
  (`history`, max 10). Facts always come from tools, never from history.
- Cost: a chat that uses a tool needs at least 2 LLM calls (tool call + answer), at most 5 rounds, and the tool
  schemas are sent with every call.
- The model can still misunderstand a request; that's why every write is shown as a preview first.
- Model answer text can be imprecise; the `data` / `pendingAction` fields are the reliable part.

## Assumptions

- Waiters can create, view and confirm orders. **Cancel and complete are manager-only** (the PDF only gives
  waiters create/view/confirm).
- Menu items and recipes are per branch. The ingredient catalog is shared, stock is per branch.
- Repeating confirm / cancel returns 409 (not a silent 200) and changes nothing.
- Creating an order doesn't reserve stock; stock is checked and deducted at confirmation.
- "Running low" = quantity <= `low_stock_threshold` (set in seed data / when adding an ingredient).
- The AI can only **add** stock. Removing stock / corrections go through
  `POST /api/v1/inventory/{ingredientId}/adjustments`.
- Max 100 portions per menu item per order.

## Not done / limitations

- No refresh tokens or logout (token simply expires, default 1h).
- No endpoint to change low-stock thresholds or manage users/branches (seeded via Flyway).
- Pending actions that expire are only marked EXPIRED when someone tries to confirm them (no cleanup job).
- Pessimistic locks serialise confirmations for the same ingredient row; fine for one restaurant branch,
  a very high volume would need a different design (e.g. reservations).
