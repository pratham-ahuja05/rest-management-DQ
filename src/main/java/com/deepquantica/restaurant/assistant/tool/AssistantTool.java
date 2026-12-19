package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Set;

/**
 * A capability the LLM may request. Tools never receive identity, branch or prices from the model:
 * the authenticated user is passed in by the backend, and all lookups are branch-scoped.
 * Tools are read-only or produce a preview; none of them writes business data.
 */
public interface AssistantTool {

    String name();

    String description();

    /** JSON Schema of the arguments (always with additionalProperties=false). */
    JsonNode parametersSchema();

    Set<Role> allowedRoles();

    ToolResult execute(JsonNode arguments, AuthenticatedUser user);
}
