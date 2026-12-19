package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/** Lets the model return a structured clarification instead of guessing missing items or quantities. */
@Component
public class AskClarificationTool implements AssistantTool {

    public static final String NAME = "ask_clarification";

    record Args(@NotBlank @Size(max = 500) String question, @Size(max = 10) List<@Size(max = 120) String> options) {
    }

    private final ToolArgumentParser parser;

    public AskClarificationTool(ToolArgumentParser parser) {
        this.parser = parser;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "Ask the user a clarifying question when the request is ambiguous or incomplete "
                + "(e.g. a missing quantity, unit or item). Never guess instead.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse("""
                {"type": "object",
                 "properties": {
                   "question": {"type": "string"},
                   "options": {"type": "array", "items": {"type": "string"}, "maxItems": 10}
                 },
                 "required": ["question"],
                 "additionalProperties": false}
                """);
    }

    @Override
    public Set<Role> allowedRoles() {
        return Set.of(Role.MANAGER, Role.WAITER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        Args args = parser.parse(arguments, Args.class);
        return ToolResult.clarification(args.question(), args.options() == null ? List.of() : args.options());
    }
}
