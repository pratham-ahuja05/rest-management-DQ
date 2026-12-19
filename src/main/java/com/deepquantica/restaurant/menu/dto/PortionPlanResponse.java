package com.deepquantica.restaurant.menu.dto;

import com.deepquantica.restaurant.inventory.KitchenCalculator.IngredientRequirement;

import java.util.List;

public record PortionPlanResponse(
        String name,
        int requestedPortions,
        int maxPortionsFromStock,
        boolean canPrepare,
        List<IngredientRequirement> ingredients) {
}
