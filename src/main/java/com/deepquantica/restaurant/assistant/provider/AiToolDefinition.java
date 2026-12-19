package com.deepquantica.restaurant.assistant.provider;

import com.fasterxml.jackson.databind.JsonNode;

/** A tool offered to the model: name, description and JSON-Schema parameters. */
public record AiToolDefinition(String name, String description, JsonNode parameters) {
}
