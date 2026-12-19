package com.deepquantica.restaurant.order.dto;

import com.deepquantica.restaurant.order.OrderItem;
import com.deepquantica.restaurant.order.OrderStatus;
import com.deepquantica.restaurant.order.RestaurantOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        OrderStatus status,
        BigDecimal totalAmount,
        List<Line> items,
        Long createdBy,
        Instant createdAt,
        Instant confirmedAt,
        Instant completedAt,
        Instant cancelledAt) {

    public record Line(Long menuItemId, String name, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {

        static Line from(OrderItem item) {
            return new Line(item.getMenuItemId(), item.getItemName(), item.getUnitPrice(), item.getQuantity(),
                    item.getLineTotal());
        }
    }

    public static OrderResponse from(RestaurantOrder order) {
        return new OrderResponse(order.getId(), order.getStatus(), order.getTotalAmount(),
                order.getItems().stream().map(Line::from).toList(),
                order.getCreatedBy(), order.getCreatedAt(), order.getConfirmedAt(), order.getCompletedAt(),
                order.getCancelledAt());
    }
}
