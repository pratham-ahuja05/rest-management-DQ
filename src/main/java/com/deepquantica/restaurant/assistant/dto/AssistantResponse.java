package com.deepquantica.restaurant.assistant.dto;

import com.deepquantica.restaurant.assistant.action.PendingActionView;
import com.deepquantica.restaurant.assistant.tool.ToolResult.Clarification;

/**
 * type and data come from the backend (tool results), message is the model's wording.
 */
public record AssistantResponse(
        ResponseType type,
        String message,
        Object data,
        Clarification clarification,
        PendingActionView pendingAction,
        String errorCode) {

    public enum ResponseType {
        INFORMATION, CLARIFICATION_REQUIRED, CONFIRMATION_REQUIRED, CONTROLLED_ERROR
    }

    public static AssistantResponse controlledError(String code, String message) {
        return new AssistantResponse(ResponseType.CONTROLLED_ERROR, message, null, null, null, code);
    }
}
