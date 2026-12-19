package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.assistant.action.PendingActionDraft;

import java.util.List;

/**
 * Structured tool outcome. The assistant derives the response type from these outcomes
 * (not from the model's free text).
 */
public record ToolResult(Outcome outcome, Object data, Clarification clarification, PendingActionDraft draft,
                         String errorCode, String errorMessage) {

    public enum Outcome {
        DATA, CLARIFICATION, CONFIRMATION, ERROR
    }

    public record Clarification(String question, List<String> options) {
    }

    public static ToolResult data(Object data) {
        return new ToolResult(Outcome.DATA, data, null, null, null, null);
    }

    public static ToolResult clarification(String question, List<String> options) {
        return new ToolResult(Outcome.CLARIFICATION, null, new Clarification(question, options), null, null, null);
    }

    public static ToolResult confirmation(PendingActionDraft draft) {
        return new ToolResult(Outcome.CONFIRMATION, draft.preview(), null, draft, null, null);
    }

    public static ToolResult error(String code, String message) {
        return new ToolResult(Outcome.ERROR, null, null, null, code, message);
    }
}
