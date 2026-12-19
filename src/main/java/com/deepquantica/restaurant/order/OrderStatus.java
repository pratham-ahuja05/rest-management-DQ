package com.deepquantica.restaurant.order;

import java.util.Set;

/**
 * CREATED -> CONFIRMED -> COMPLETED, with cancellation allowed from CREATED and CONFIRMED.
 */
public enum OrderStatus {
    CREATED,
    CONFIRMED,
    COMPLETED,
    CANCELLED;

    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case CREATED -> Set.of(CONFIRMED, CANCELLED).contains(target);
            case CONFIRMED -> Set.of(COMPLETED, CANCELLED).contains(target);
            case COMPLETED, CANCELLED -> false;
        };
    }
}
