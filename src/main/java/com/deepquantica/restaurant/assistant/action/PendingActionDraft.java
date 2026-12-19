package com.deepquantica.restaurant.assistant.action;

/**
 * A validated write proposal produced by a tool. {@code payload} holds backend-resolved ids and
 * quantities (never raw model output); {@code preview} is what the user is asked to confirm.
 */
public record PendingActionDraft(ActionType type, Object payload, Object preview, String summary) {
}
