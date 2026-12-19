package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.BranchInventory;
import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.menu.MenuItem;
import com.deepquantica.restaurant.menu.MenuService;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Maps names produced by the LLM to real records of the caller's branch.
 * Hallucinated or ambiguous names never resolve: they yield candidates for a clarification question.
 */
@Component
public class NameResolver {

    private final MenuService menuService;
    private final InventoryService inventoryService;

    public NameResolver(MenuService menuService, InventoryService inventoryService) {
        this.menuService = menuService;
        this.inventoryService = inventoryService;
    }

    public NameMatcher.Match<MenuItem> menuItem(AuthenticatedUser user, String name) {
        return NameMatcher.match(name, menuService.activeMenu(user), MenuItem::getName);
    }

    public NameMatcher.Match<MenuItem> menuItem(List<MenuItem> menu, String name) {
        return NameMatcher.match(name, menu, MenuItem::getName);
    }

    public NameMatcher.Match<BranchInventory> stockItem(List<BranchInventory> stock, String name) {
        return NameMatcher.match(name, stock, s -> s.getIngredient().getName());
    }

    public List<BranchInventory> branchStock(AuthenticatedUser user) {
        return inventoryService.stockRows(user.branchId());
    }

    public static String unresolvedQuestion(String kind, String name, List<String> candidates) {
        return candidates.isEmpty()
                ? "There is no " + kind + " called '" + name + "' in this branch. Which one did you mean?"
                : "'" + name + "' is not an exact " + kind + ". Did you mean: " + String.join(", ", candidates) + "?";
    }
}
