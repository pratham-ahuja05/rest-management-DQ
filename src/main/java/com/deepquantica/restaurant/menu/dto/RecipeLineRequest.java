package com.deepquantica.restaurant.menu.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** One recipe line; {@code unit} (g, kg, ml, l, pc) is optional and defaults to the ingredient's base unit. */
public record RecipeLineRequest(
        @NotNull @Positive Long ingredientId,
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100000") @Digits(integer = 6, fraction = 3)
        BigDecimal quantity,
        @Size(max = 16) String unit) {
}
