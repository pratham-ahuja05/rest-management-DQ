package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.menu.MenuItem;
import com.deepquantica.restaurant.menu.MenuService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * "Can we prepare 50 X?", "What do we need for 100 X?", "How many X can we make?".
 * All arithmetic (floor division, shortfall) is done by KitchenCalculator in Java.
 */
@Component
public class PortionPlanTool implements AssistantTool {

    record Args(@NotBlank @Size(max = 120) String itemName,
                @Min(1) @Max(10000) Integer portions) {
    }

    private final ToolArgumentParser parser;
    private final NameResolver resolver;
    private final MenuService menuService;

    public PortionPlanTool(ToolArgumentParser parser, NameResolver resolver, MenuService menuService) {
        this.parser = parser;
        this.resolver = resolver;
        this.menuService = menuService;
    }

    @Override
    public String name() {
        return "plan_portions";
    }

    @Override
    public String description() {
        return "For a menu item: the maximum number of portions current stock allows, and for a requested "
                + "number of portions the required, available and missing (shortfall) quantity of each ingredient. "
                + "Omit portions to only get the maximum.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse("""
                {"type": "object",
                 "properties": {
                   "itemName": {"type": "string"},
                   "portions": {"type": "integer", "minimum": 1, "maximum": 10000}
                 },
                 "required": ["itemName"],
                 "additionalProperties": false}
                """);
    }

    @Override
    public Set<Role> allowedRoles() {
        return Set.of(Role.MANAGER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        user.requireRole(Role.MANAGER);
        Args args = parser.parse(arguments, Args.class);
        NameMatcher.Match<MenuItem> match = resolver.menuItem(user, args.itemName());
        if (!match.isExact()) {
            var names = match.candidates().stream().map(MenuItem::getName).toList();
            return ToolResult.clarification(NameResolver.unresolvedQuestion("menu item", args.itemName(), names), names);
        }
        int portions = args.portions() == null ? 1 : args.portions();
        return ToolResult.data(menuService.portionPlan(user, match.exact().getId(), portions));
    }
}
