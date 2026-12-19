-- =====================================================================
-- Restaurant order & inventory management: initial schema
-- Quantities: NUMERIC(14,3) in the ingredient's base unit (g, ml, piece)
-- Money:      NUMERIC(12,2) / NUMERIC(10,2)
-- =====================================================================

CREATE TABLE branch (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_branch_code UNIQUE (code)
);

CREATE TABLE app_user (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id      BIGINT       NOT NULL REFERENCES branch (id),
    username       VARCHAR(64)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(16)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_app_user_username UNIQUE (username),
    CONSTRAINT ck_app_user_role CHECK (role IN ('MANAGER', 'WAITER'))
);
CREATE INDEX ix_app_user_branch ON app_user (branch_id);

-- Global ingredient catalog. Stock is tracked per branch in branch_inventory.
CREATE TABLE ingredient (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name             VARCHAR(100) NOT NULL,
    normalized_name  VARCHAR(100) NOT NULL,
    base_unit        VARCHAR(16)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_ingredient_normalized_name UNIQUE (normalized_name),
    CONSTRAINT ck_ingredient_base_unit CHECK (base_unit IN ('GRAM', 'MILLILITRE', 'PIECE'))
);

CREATE TABLE branch_inventory (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id            BIGINT        NOT NULL REFERENCES branch (id),
    ingredient_id        BIGINT        NOT NULL REFERENCES ingredient (id),
    quantity             NUMERIC(14,3) NOT NULL DEFAULT 0,
    low_stock_threshold  NUMERIC(14,3) NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_branch_inventory_branch_ingredient UNIQUE (branch_id, ingredient_id),
    -- Final safety net: stock can never go negative, whatever the application does.
    CONSTRAINT ck_branch_inventory_quantity_non_negative CHECK (quantity >= 0),
    CONSTRAINT ck_branch_inventory_threshold_non_negative CHECK (low_stock_threshold >= 0)
);
CREATE INDEX ix_branch_inventory_ingredient ON branch_inventory (ingredient_id);

-- Menu items are branch-specific (managers manage the menu of their own branch).
CREATE TABLE menu_item (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id        BIGINT        NOT NULL REFERENCES branch (id),
    name             VARCHAR(120)  NOT NULL,
    normalized_name  VARCHAR(120)  NOT NULL,
    description      VARCHAR(500),
    category         VARCHAR(16)   NOT NULL,
    price            NUMERIC(10,2) NOT NULL,
    available        BOOLEAN       NOT NULL DEFAULT TRUE,
    active           BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_menu_item_branch_name UNIQUE (branch_id, normalized_name),
    CONSTRAINT ck_menu_item_price_non_negative CHECK (price >= 0),
    CONSTRAINT ck_menu_item_category CHECK (category IN ('STARTER', 'MAIN', 'BREAD', 'RICE', 'DESSERT', 'BEVERAGE'))
);
CREATE INDEX ix_menu_item_branch ON menu_item (branch_id);

-- Recipe: ingredient quantity (base unit) needed for ONE portion.
CREATE TABLE recipe_ingredient (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    menu_item_id          BIGINT        NOT NULL REFERENCES menu_item (id),
    ingredient_id         BIGINT        NOT NULL REFERENCES ingredient (id),
    quantity_per_portion  NUMERIC(12,3) NOT NULL,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_recipe_ingredient_item_ingredient UNIQUE (menu_item_id, ingredient_id),
    CONSTRAINT ck_recipe_ingredient_quantity_positive CHECK (quantity_per_portion > 0)
);
CREATE INDEX ix_recipe_ingredient_ingredient ON recipe_ingredient (ingredient_id);

CREATE TABLE restaurant_order (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id     BIGINT        NOT NULL REFERENCES branch (id),
    status        VARCHAR(16)   NOT NULL,
    total_amount  NUMERIC(12,2) NOT NULL,
    created_by    BIGINT        NOT NULL REFERENCES app_user (id),
    confirmed_by  BIGINT        REFERENCES app_user (id),
    confirmed_at  TIMESTAMPTZ,
    completed_by  BIGINT        REFERENCES app_user (id),
    completed_at  TIMESTAMPTZ,
    cancelled_by  BIGINT        REFERENCES app_user (id),
    cancelled_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_restaurant_order_status CHECK (status IN ('CREATED', 'CONFIRMED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_restaurant_order_total_non_negative CHECK (total_amount >= 0)
);
CREATE INDEX ix_restaurant_order_branch_status ON restaurant_order (branch_id, status);
CREATE INDEX ix_restaurant_order_branch_created ON restaurant_order (branch_id, created_at DESC);

-- Order lines keep a snapshot of the name and the server-side price at creation time.
CREATE TABLE order_item (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id      BIGINT        NOT NULL REFERENCES restaurant_order (id),
    menu_item_id  BIGINT        NOT NULL REFERENCES menu_item (id),
    item_name     VARCHAR(120)  NOT NULL,
    unit_price    NUMERIC(10,2) NOT NULL,
    quantity      INTEGER       NOT NULL,
    line_total    NUMERIC(12,2) NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_item_order_menu_item UNIQUE (order_id, menu_item_id),
    CONSTRAINT ck_order_item_quantity CHECK (quantity BETWEEN 1 AND 100),
    CONSTRAINT ck_order_item_unit_price CHECK (unit_price >= 0),
    CONSTRAINT ck_order_item_line_total CHECK (line_total >= 0)
);
CREATE INDEX ix_order_item_menu_item ON order_item (menu_item_id);

-- Exact quantities deducted at confirmation; used to restore stock on cancellation
-- (independent of later recipe changes).
CREATE TABLE order_ingredient_consumption (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id       BIGINT        NOT NULL REFERENCES restaurant_order (id),
    ingredient_id  BIGINT        NOT NULL REFERENCES ingredient (id),
    quantity       NUMERIC(14,3) NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_consumption_order_ingredient UNIQUE (order_id, ingredient_id),
    CONSTRAINT ck_order_consumption_quantity_positive CHECK (quantity > 0)
);

-- AI write actions waiting for explicit user confirmation.
CREATE TABLE pending_ai_action (
    id                  UUID         PRIMARY KEY,
    user_id             BIGINT       NOT NULL REFERENCES app_user (id),
    branch_id           BIGINT       NOT NULL REFERENCES branch (id),
    action_type         VARCHAR(32)  NOT NULL,
    payload             JSONB        NOT NULL,
    status              VARCHAR(16)  NOT NULL,
    status_reason       VARCHAR(64),
    result_resource_id  BIGINT,
    expires_at          TIMESTAMPTZ  NOT NULL,
    executed_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_pending_ai_action_type CHECK (action_type IN ('CREATE_ORDER', 'ADD_INVENTORY')),
    CONSTRAINT ck_pending_ai_action_status CHECK (status IN ('PENDING', 'EXECUTED', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT ck_pending_ai_action_executed CHECK (status <> 'EXECUTED' OR executed_at IS NOT NULL)
);
CREATE INDEX ix_pending_ai_action_user_status ON pending_ai_action (user_id, status);

-- Audit ledger of every stock change.
CREATE TABLE inventory_movement (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id       BIGINT        NOT NULL REFERENCES branch (id),
    ingredient_id   BIGINT        NOT NULL REFERENCES ingredient (id),
    movement_type   VARCHAR(32)   NOT NULL,
    quantity_delta  NUMERIC(14,3) NOT NULL,
    quantity_after  NUMERIC(14,3) NOT NULL,
    order_id        BIGINT        REFERENCES restaurant_order (id),
    ai_action_id    UUID          REFERENCES pending_ai_action (id),
    performed_by    BIGINT        NOT NULL REFERENCES app_user (id),
    reason          VARCHAR(255),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_inventory_movement_type
        CHECK (movement_type IN ('ORDER_DEDUCTION', 'ORDER_RESTORATION', 'MANUAL_ADJUSTMENT', 'AI_ADDITION')),
    CONSTRAINT ck_inventory_movement_delta_non_zero CHECK (quantity_delta <> 0),
    CONSTRAINT ck_inventory_movement_after_non_negative CHECK (quantity_after >= 0),
    CONSTRAINT ck_inventory_movement_order_link
        CHECK ((movement_type IN ('ORDER_DEDUCTION', 'ORDER_RESTORATION')) = (order_id IS NOT NULL)),
    CONSTRAINT ck_inventory_movement_ai_link
        CHECK ((movement_type = 'AI_ADDITION') = (ai_action_id IS NOT NULL))
);
-- An order can deduct / restore each ingredient at most once.
CREATE UNIQUE INDEX uq_inventory_movement_order_ingredient_type
    ON inventory_movement (order_id, ingredient_id, movement_type) WHERE order_id IS NOT NULL;
-- A confirmed AI action can add each ingredient at most once.
CREATE UNIQUE INDEX uq_inventory_movement_ai_action_ingredient
    ON inventory_movement (ai_action_id, ingredient_id) WHERE ai_action_id IS NOT NULL;
CREATE INDEX ix_inventory_movement_branch_ingredient
    ON inventory_movement (branch_id, ingredient_id, created_at DESC);
