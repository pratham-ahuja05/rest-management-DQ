package com.deepquantica.restaurant.assistant.provider;

/** The assistant message returned by the provider (text and/or tool calls). */
public record AiChatResponse(AiMessage message) {
}
