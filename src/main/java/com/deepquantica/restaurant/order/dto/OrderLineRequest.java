package com.deepquantica.restaurant.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** A line references a menu item and a quantity only. Prices are never accepted from the client. */
public record OrderLineRequest(
        @NotNull @Positive Long menuItemId,
        @NotNull @Min(1) @Max(OrderLineRequest.MAX_QUANTITY) Integer quantity) {

    public static final int MAX_QUANTITY = 100;
}
