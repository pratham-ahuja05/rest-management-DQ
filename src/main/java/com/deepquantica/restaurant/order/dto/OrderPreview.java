package com.deepquantica.restaurant.order.dto;

import java.math.BigDecimal;
import java.util.List;

public record OrderPreview(List<Line> lines, BigDecimal totalAmount, boolean allItemsOnMenu, boolean stockSufficient) {

    public record Line(Long menuItemId, String name, int quantity, BigDecimal unitPrice, BigDecimal lineTotal,
                       boolean onMenu) {
    }
}
