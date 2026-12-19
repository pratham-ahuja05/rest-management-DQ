package com.deepquantica.restaurant.assistant.provider;

/** A function call requested by the model. {@code argumentsJson} is untrusted model output. */
public record AiToolCall(String id, String name, String argumentsJson) {
}
