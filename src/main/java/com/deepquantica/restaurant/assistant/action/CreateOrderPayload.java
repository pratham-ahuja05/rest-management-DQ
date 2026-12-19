package com.deepquantica.restaurant.assistant.action;

import java.math.BigDecimal;
import java.util.List;

/** Stored payload of a CREATE_ORDER action: resolved menu ids plus the prices the user saw. */
public record CreateOrderPayload(List<Line> lines, BigDecimal totalAmount) {

    public record Line(Long menuItemId, String itemName, int quantity, BigDecimal unitPrice) {
    }
}
