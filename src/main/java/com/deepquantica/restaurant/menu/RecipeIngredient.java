package com.deepquantica.restaurant.menu;

import com.deepquantica.restaurant.inventory.Ingredient;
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

/** Quantity of one ingredient (in its base unit) needed for ONE portion of a menu item. */
@Entity
@Table(name = "recipe_ingredient")
public class RecipeIngredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_item_id", nullable = false)
    private MenuItem menuItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Column(name = "quantity_per_portion", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityPerPortion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RecipeIngredient() {
    }

    public RecipeIngredient(MenuItem menuItem, Ingredient ingredient, BigDecimal quantityPerPortion) {
        this.menuItem = menuItem;
        this.ingredient = ingredient;
        this.quantityPerPortion = quantityPerPortion;
    }

    public Long getId() {
        return id;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public BigDecimal getQuantityPerPortion() {
        return quantityPerPortion;
    }

    public void setQuantityPerPortion(BigDecimal quantityPerPortion) {
        this.quantityPerPortion = quantityPerPortion;
    }
}
