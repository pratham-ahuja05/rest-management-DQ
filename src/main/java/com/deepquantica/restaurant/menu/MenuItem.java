package com.deepquantica.restaurant.menu;

import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.KitchenCalculator.RecipeLine;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Entity
@Table(name = "menu_item")
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 120)
    private String normalizedName;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private MenuCategory category;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** Manager switch: is the item offered right now (independent of stock)? */
    @Column(nullable = false)
    private boolean available = true;

    /** Soft delete: inactive items stay referenced by historical orders. */
    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "menuItem", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RecipeIngredient> recipe = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MenuItem() {
    }

    public MenuItem(Long branchId, String name, String description, MenuCategory category, BigDecimal price,
                    boolean available) {
        this.branchId = branchId;
        rename(name);
        this.description = description;
        this.category = category;
        this.price = price;
        this.available = available;
    }

    public void rename(String newName) {
        this.name = newName.trim();
        this.normalizedName = NameMatcher.normalize(newName);
    }

    /** Can a waiter put it on a new order (ignoring stock)? */
    public boolean isOrderable() {
        return active && available;
    }

    public List<RecipeLine> recipeLines() {
        return recipe.stream()
                .sorted(Comparator.comparing(r -> r.getIngredient().getId()))
                .map(r -> new RecipeLine(r.getIngredient().getId(), r.getIngredient().getName(),
                        r.getIngredient().getBaseUnit(), r.getQuantityPerPortion()))
                .toList();
    }

    public Long getId() {
        return id;
    }

    public Long getBranchId() {
        return branchId;
    }

    public String getName() {
        return name;
    }

    public String getNormalizedName() {
        return normalizedName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public MenuCategory getCategory() {
        return category;
    }

    public void setCategory(MenuCategory category) {
        this.category = category;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<RecipeIngredient> getRecipe() {
        return recipe;
    }
}
