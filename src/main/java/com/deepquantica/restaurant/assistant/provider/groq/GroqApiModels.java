package com.deepquantica.restaurant.assistant.provider.groq;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * Wire format of the OpenAI-compatible Chat Completions API used by Groq.
 * Kept package-private so nothing outside the provider depends on vendor types.
 */
final class GroqApiModels {

    private GroqApiModels() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ChatRequest(
            String model,
            List<Message> messages,
            List<Tool> tools,
            @JsonProperty("tool_choice") String toolChoice,
            Double temperature,
            @JsonProperty("max_completion_tokens") Integer maxCompletionTokens) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Message(
            String role,
            String content,
            @JsonProperty("tool_calls") List<ToolCall> toolCalls,
            @JsonProperty("tool_call_id") String toolCallId) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ToolCall(String id, String type, FunctionCall function) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record FunctionCall(String name, String arguments) {
    }

    record Tool(String type, FunctionDefinition function) {
    }

    record FunctionDefinition(String name, String description, JsonNode parameters) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message, @JsonProperty("finish_reason") String finishReason) {
    }
}
