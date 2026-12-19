package com.deepquantica.restaurant.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Immutable audit record of a stock change. */
@Entity
@Table(name = "inventory_movement")
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "ingredient_id", nullable = false, updatable = false)
    private Long ingredientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, updatable = false, length = 32)
    private MovementType movementType;

    @Column(name = "quantity_delta", nullable = false, updatable = false, precision = 14, scale = 3)
    private BigDecimal quantityDelta;

    @Column(name = "quantity_after", nullable = false, updatable = false, precision = 14, scale = 3)
    private BigDecimal quantityAfter;

    @Column(name = "order_id", updatable = false)
    private Long orderId;

    @Column(name = "ai_action_id", updatable = false)
    private UUID aiActionId;

    @Column(name = "performed_by", nullable = false, updatable = false)
    private Long performedBy;

    @Column(length = 255, updatable = false)
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InventoryMovement() {
    }

    public InventoryMovement(BranchInventory stock, MovementType type, BigDecimal delta, Long performedBy,
                             Long orderId, UUID aiActionId, String reason) {
        this.branchId = stock.getBranchId();
        this.ingredientId = stock.getIngredientId();
        this.movementType = type;
        this.quantityDelta = delta;
        this.quantityAfter = stock.getQuantity();
        this.performedBy = performedBy;
        this.orderId = orderId;
        this.aiActionId = aiActionId;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public Long getIngredientId() {
        return ingredientId;
    }

    public MovementType getMovementType() {
        return movementType;
    }

    public BigDecimal getQuantityDelta() {
        return quantityDelta;
    }

    public BigDecimal getQuantityAfter() {
        return quantityAfter;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
