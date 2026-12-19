package com.deepquantica.restaurant.menu.dto;

import com.deepquantica.restaurant.menu.MenuCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Create or fully update a menu item. The recipe is optional on create (can be set later). */
public record MenuItemRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String description,
        @NotNull MenuCategory category,
        @NotNull @DecimalMin("0.00") @DecimalMax("100000.00") @Digits(integer = 6, fraction = 2) BigDecimal price,
        Boolean available,
        @Valid @Size(max = 30) List<RecipeLineRequest> recipe) {
}
