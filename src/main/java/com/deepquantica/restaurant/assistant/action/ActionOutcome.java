package com.deepquantica.restaurant.assistant.action;

import java.util.UUID;

/**
 * Result of confirming an action. Non-EXECUTED outcomes are returned (not thrown) so that the
 * status change they cause (EXPIRED, CANCELLED + replacement action) is committed.
 */
public record ActionOutcome(Kind kind, UUID actionId, String code, String message, Object result,
                            PendingActionView replacementAction) {

    public enum Kind {
        EXECUTED, EXPIRED, PRICE_CHANGED
    }

    public static ActionOutcome executed(UUID actionId, Object result) {
        return new ActionOutcome(Kind.EXECUTED, actionId, "ACTION_EXECUTED", "Action executed", result, null);
    }

    public static ActionOutcome expired(UUID actionId) {
        return new ActionOutcome(Kind.EXPIRED, actionId, "ACTION_EXPIRED",
                "This action has expired. Ask the assistant again.", null, null);
    }

    public static ActionOutcome priceChanged(UUID actionId, PendingActionView replacement) {
        return new ActionOutcome(Kind.PRICE_CHANGED, actionId, "PRICE_CHANGED",
                "Menu prices changed since the preview. Review and confirm the updated action.", null, replacement);
    }
}
