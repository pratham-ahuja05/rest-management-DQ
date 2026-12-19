package com.deepquantica.restaurant.inventory.dto;

import com.deepquantica.restaurant.inventory.BaseUnit;
import com.deepquantica.restaurant.inventory.BranchInventory;

import java.math.BigDecimal;

public record StockLevelResponse(
        Long ingredientId,
        String ingredientName,
        BaseUnit unit,
        BigDecimal quantity,
        BigDecimal lowStockThreshold,
        boolean lowStock) {

    public static StockLevelResponse from(BranchInventory stock) {
        return new StockLevelResponse(
                stock.getIngredientId(),
                stock.getIngredient().getName(),
                stock.getIngredient().getBaseUnit(),
                stock.getQuantity(),
                stock.getLowStockThreshold(),
                stock.isLow());
    }
}
