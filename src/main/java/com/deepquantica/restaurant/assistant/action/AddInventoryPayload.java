package com.deepquantica.restaurant.assistant.action;

import com.deepquantica.restaurant.inventory.BaseUnit;

import java.math.BigDecimal;
import java.util.List;

/** Stored payload of an ADD_INVENTORY action: resolved ingredient ids and base-unit quantities. */
public record AddInventoryPayload(List<Line> lines) {

    public record Line(Long ingredientId, String ingredientName, BigDecimal quantity, BaseUnit unit) {
    }
}
