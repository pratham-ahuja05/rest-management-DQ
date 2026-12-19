package com.deepquantica.restaurant.assistant.provider;

import java.util.List;

public record AiChatRequest(List<AiMessage> messages, List<AiToolDefinition> tools) {
}
