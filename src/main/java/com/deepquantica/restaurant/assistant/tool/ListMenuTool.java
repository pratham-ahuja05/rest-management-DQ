package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.menu.MenuService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

@Component
public class ListMenuTool implements AssistantTool {

    private final MenuService menuService;
    private final InventoryService inventoryService;

    public ListMenuTool(MenuService menuService, InventoryService inventoryService) {
        this.menuService = menuService;
        this.inventoryService = inventoryService;
    }

    @Override
    public String name() {
        return "list_menu";
    }

    @Override
    public String description() {
        return "List the menu of the user's branch with prices, whether each item is on the menu, "
                + "and how many portions current stock allows. Use it to find exact item names.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse(ToolSchemas.NO_ARGUMENTS);
    }

    @Override
    public Set<Role> allowedRoles() {
        return Set.of(Role.MANAGER, Role.WAITER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        Map<Long, BigDecimal> stock = inventoryService.availableQuantities(user.branchId());
        return ToolResult.data(Map.of("menu", menuService.activeMenu(user).stream()
                .map(item -> menuService.availabilityOf(item, 1, stock))
                .toList()));
    }
}
