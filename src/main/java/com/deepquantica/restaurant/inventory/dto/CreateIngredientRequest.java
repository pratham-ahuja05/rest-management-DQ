package com.deepquantica.restaurant.inventory.dto;

import com.deepquantica.restaurant.inventory.BaseUnit;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Starts tracking an ingredient in the manager's branch. If the ingredient does not exist in the
 * global catalog yet, it is created with {@code baseUnit}. Initial stock is zero; use an adjustment to add stock.
 */
public record CreateIngredientRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull BaseUnit baseUnit,
        @NotNull @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 7, fraction = 3) BigDecimal lowStockThreshold) {
}
