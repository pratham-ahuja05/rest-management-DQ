package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.menu.MenuItem;
import com.deepquantica.restaurant.menu.MenuService;
import com.deepquantica.restaurant.menu.dto.ItemAvailabilityResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Component
public class CheckAvailabilityTool implements AssistantTool {

    record Args(@NotBlank @Size(max = 120) String itemName, @Min(1) @Max(100) Integer quantity) {
    }

    private final ToolArgumentParser parser;
    private final NameResolver resolver;
    private final MenuService menuService;
    private final InventoryService inventoryService;

    public CheckAvailabilityTool(ToolArgumentParser parser, NameResolver resolver, MenuService menuService,
                                 InventoryService inventoryService) {
        this.parser = parser;
        this.resolver = resolver;
        this.menuService = menuService;
        this.inventoryService = inventoryService;
    }

    @Override
    public String name() {
        return "check_menu_item_availability";
    }

    @Override
    public String description() {
        return "Check whether a menu item can be served: whether it is on the menu and whether current "
                + "ingredient stock covers the requested quantity. Includes alternatives when it cannot be served.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse("""
                {"type": "object",
                 "properties": {
                   "itemName": {"type": "string", "description": "Menu item name as said by the user"},
                   "quantity": {"type": "integer", "minimum": 1, "maximum": 100, "description": "Portions, default 1"}
                 },
                 "required": ["itemName"],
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
        int quantity = args.quantity() == null ? 1 : args.quantity();
        NameMatcher.Match<MenuItem> match = resolver.menuItem(user, args.itemName());
        if (!match.isExact()) {
            return ToolResult.clarification(
                    NameResolver.unresolvedQuestion("menu item", args.itemName(),
                            match.candidates().stream().map(MenuItem::getName).toList()),
                    match.candidates().stream().map(MenuItem::getName).toList());
        }
        ItemAvailabilityResponse availability = menuService.availabilityOf(match.exact(), quantity,
                inventoryService.availableQuantities(user.branchId()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("availability", availability);
        if (!availability.canFulfil()) {
            result.put("alternatives", menuService.alternatives(user, match.exact().getId(), quantity));
        }
        return ToolResult.data(result);
    }
}
