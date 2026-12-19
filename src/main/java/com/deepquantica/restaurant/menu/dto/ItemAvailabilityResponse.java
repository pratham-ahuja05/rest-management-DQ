package com.deepquantica.restaurant.menu.dto;

import java.math.BigDecimal;

// onMenu = manager switch, maxPortionsFromStock = what the ingredients allow
public record ItemAvailabilityResponse(
        Long menuItemId,
        String name,
        BigDecimal price,
        boolean onMenu,
        int maxPortionsFromStock,
        boolean canFulfil) {
}
