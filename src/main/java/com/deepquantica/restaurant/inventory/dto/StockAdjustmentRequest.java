package com.deepquantica.restaurant.inventory.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Signed stock change: positive to add (delivery), negative to remove (waste, recount).
 * {@code unit} is optional; when omitted the quantity is in the ingredient's base unit.
 */
public record StockAdjustmentRequest(
        @NotNull @DecimalMin("-1000000") @DecimalMax("1000000") @Digits(integer = 7, fraction = 3) BigDecimal quantity,
        @Size(max = 16) String unit,
        @NotBlank @Size(max = 255) String reason) {
}
