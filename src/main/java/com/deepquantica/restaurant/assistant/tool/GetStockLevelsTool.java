package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class GetStockLevelsTool implements AssistantTool {

    record Args() {
    }

    private final ToolArgumentParser parser;
    private final InventoryService inventoryService;

    public GetStockLevelsTool(ToolArgumentParser parser, InventoryService inventoryService) {
        this.parser = parser;
        this.inventoryService = inventoryService;
    }

    @Override
    public String name() {
        return "get_stock_levels";
    }

    @Override
    public String description() {
        return "Current ingredient stock of the user's branch (quantities in g, ml or pc).";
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
        parser.parse(arguments, Args.class); // rejects anything extra, e.g. a "branchId"
        return ToolResult.data(Map.of("stock", inventoryService.listStock(user)));
    }
}
