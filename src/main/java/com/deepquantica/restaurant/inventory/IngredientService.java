package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.dto.CreateIngredientRequest;
import com.deepquantica.restaurant.inventory.dto.StockLevelResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class IngredientService {

    private final IngredientRepository ingredientRepository;
    private final BranchInventoryRepository inventoryRepository;

    public IngredientService(IngredientRepository ingredientRepository, BranchInventoryRepository inventoryRepository) {
        this.ingredientRepository = ingredientRepository;
        this.inventoryRepository = inventoryRepository;
    }

    // Ingredients are a shared catalog, stock is per branch
    @Transactional
    public StockLevelResponse trackIngredient(AuthenticatedUser user, CreateIngredientRequest request) {
        user.requireRole(Role.MANAGER);
        Ingredient ingredient = ingredientRepository.findByNormalizedName(NameMatcher.normalize(request.name()))
                .orElseGet(() -> ingredientRepository.save(new Ingredient(request.name(), request.baseUnit())));
        if (ingredient.getBaseUnit() != request.baseUnit()) {
            throw ApiException.conflict("INCOMPATIBLE_UNIT",
                    ingredient.getName() + " already exists with base unit " + ingredient.getBaseUnit());
        }
        if (inventoryRepository.existsByBranchIdAndIngredient_Id(user.branchId(), ingredient.getId())) {
            throw ApiException.conflict("INGREDIENT_ALREADY_TRACKED",
                    ingredient.getName() + " is already tracked in your branch");
        }
        BranchInventory stock = inventoryRepository.save(new BranchInventory(user.branchId(), ingredient,
                BigDecimal.ZERO, request.lowStockThreshold()));
        return StockLevelResponse.from(stock);
    }
}
