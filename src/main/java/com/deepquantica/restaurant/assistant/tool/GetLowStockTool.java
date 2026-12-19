package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class GetLowStockTool implements AssistantTool {

    private final InventoryService inventoryService;

    public GetLowStockTool(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Override
    public String name() {
        return "get_low_stock_ingredients";
    }

    @Override
    public String description() {
        return "Ingredients of the user's branch at or below their low-stock threshold (running low).";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse(ToolSchemas.NO_ARGUMENTS);
    }

    @Override
    public Set<Role> allowedRoles() {
        return Set.of(Role.MANAGER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        return ToolResult.data(Map.of("lowStock", inventoryService.listLowStock(user)));
    }
}
