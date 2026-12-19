package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.common.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/** Stock of one ingredient in one branch, in the ingredient's base unit. */
@Entity
@Table(name = "branch_inventory")
public class BranchInventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "low_stock_threshold", nullable = false, precision = 14, scale = 3)
    private BigDecimal lowStockThreshold;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BranchInventory() {
    }

    public BranchInventory(Long branchId, Ingredient ingredient, BigDecimal quantity, BigDecimal lowStockThreshold) {
        this.branchId = branchId;
        this.ingredient = ingredient;
        this.quantity = quantity;
        this.lowStockThreshold = lowStockThreshold;
    }

    /** Must only be called on a row locked with SELECT ... FOR UPDATE. */
    public void applyDelta(BigDecimal delta) {
        BigDecimal result = quantity.add(delta);
        if (result.signum() < 0) {
            throw ApiException.conflict("INSUFFICIENT_STOCK",
                    "Stock of " + ingredient.getName() + " cannot become negative");
        }
        this.quantity = result;
    }

    public boolean isLow() {
        return quantity.compareTo(lowStockThreshold) <= 0;
    }

    public Long getId() {
        return id;
    }

    public Long getBranchId() {
        return branchId;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public Long getIngredientId() {
        return ingredient.getId();
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getLowStockThreshold() {
        return lowStockThreshold;
    }

    public void setLowStockThreshold(BigDecimal lowStockThreshold) {
        this.lowStockThreshold = lowStockThreshold;
    }
}
