package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.order.OrderService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Branch-scoped: an order of another branch yields ACCESS_DENIED, whatever the prompt says. */
@Component
public class GetOrderTool implements AssistantTool {

    record Args(@NotNull @Positive Long orderId) {
    }

    private final ToolArgumentParser parser;
    private final OrderService orderService;

    public GetOrderTool(ToolArgumentParser parser, OrderService orderService) {
        this.parser = parser;
        this.orderService = orderService;
    }

    @Override
    public String name() {
        return "get_order";
    }

    @Override
    public String description() {
        return "Get the status, items and total of an order of the user's branch by its number.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse("""
                {"type": "object",
                 "properties": {"orderId": {"type": "integer", "minimum": 1}},
                 "required": ["orderId"],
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
        return ToolResult.data(orderService.get(user, args.orderId()));
    }
}
