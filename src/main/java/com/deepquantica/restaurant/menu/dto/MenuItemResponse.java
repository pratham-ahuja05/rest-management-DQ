package com.deepquantica.restaurant.menu.dto;

import com.deepquantica.restaurant.inventory.BaseUnit;
import com.deepquantica.restaurant.menu.MenuCategory;
import com.deepquantica.restaurant.menu.MenuItem;

import java.math.BigDecimal;
import java.util.List;

public record MenuItemResponse(
        Long id,
        String name,
        String description,
        MenuCategory category,
        BigDecimal price,
        boolean available,
        boolean active,
        List<RecipeLine> recipe) {

    public record RecipeLine(Long ingredientId, String ingredientName, BigDecimal quantityPerPortion, BaseUnit unit) {
    }

    public static MenuItemResponse from(MenuItem item) {
        List<RecipeLine> recipe = item.recipeLines().stream()
                .map(l -> new RecipeLine(l.ingredientId(), l.ingredientName(), l.perPortion(), l.unit()))
                .toList();
        return new MenuItemResponse(item.getId(), item.getName(), item.getDescription(), item.getCategory(),
                item.getPrice(), item.isAvailable(), item.isActive(), recipe);
    }
}
