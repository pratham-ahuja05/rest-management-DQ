package com.deepquantica.restaurant.assistant.action;

import java.time.Instant;
import java.util.UUID;

public record PendingActionView(UUID actionId, ActionType actionType, ActionStatus status, Instant expiresAt,
                                Object preview) {

    public static PendingActionView of(PendingAiAction action, Object preview) {
        return new PendingActionView(action.getId(), action.getActionType(), action.getStatus(),
                action.getExpiresAt(), preview);
    }
}
