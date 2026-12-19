package com.deepquantica.restaurant.inventory.dto;

import java.math.BigDecimal;

public record StockShortfall(Long ingredientId, String ingredientName, BigDecimal required, BigDecimal available,
                             BigDecimal missing) {
}
