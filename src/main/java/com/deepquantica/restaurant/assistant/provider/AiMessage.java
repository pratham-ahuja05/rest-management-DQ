package com.deepquantica.restaurant.assistant.provider;

import java.util.List;

/** A chat message in provider-neutral form. */
public record AiMessage(Role role, String content, List<AiToolCall> toolCalls, String toolCallId) {

    public enum Role {
        SYSTEM, USER, ASSISTANT, TOOL
    }

    public static AiMessage system(String content) {
        return new AiMessage(Role.SYSTEM, content, null, null);
    }

    public static AiMessage user(String content) {
        return new AiMessage(Role.USER, content, null, null);
    }

    public static AiMessage assistant(String content) {
        return new AiMessage(Role.ASSISTANT, content, null, null);
    }

    public static AiMessage assistantToolCalls(String content, List<AiToolCall> toolCalls) {
        return new AiMessage(Role.ASSISTANT, content, toolCalls, null);
    }

    public static AiMessage toolResult(String toolCallId, String content) {
        return new AiMessage(Role.TOOL, content, null, toolCallId);
    }

    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
