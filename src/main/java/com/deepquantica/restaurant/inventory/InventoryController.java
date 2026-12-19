package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.inventory.dto.CreateIngredientRequest;
import com.deepquantica.restaurant.inventory.dto.StockAdjustmentRequest;
import com.deepquantica.restaurant.inventory.dto.StockLevelResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final IngredientService ingredientService;

    public InventoryController(InventoryService inventoryService, IngredientService ingredientService) {
        this.inventoryService = inventoryService;
        this.ingredientService = ingredientService;
    }

    @PostMapping("/api/v1/ingredients")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start tracking an ingredient in your branch (stock starts at 0)")
    public StockLevelResponse addIngredient(@CurrentUser AuthenticatedUser user,
                                            @Valid @RequestBody CreateIngredientRequest request) {
        return ingredientService.trackIngredient(user, request);
    }

    @GetMapping("/api/v1/inventory")
    public List<StockLevelResponse> stock(@CurrentUser AuthenticatedUser user) {
        return inventoryService.listStock(user);
    }

    @GetMapping("/api/v1/inventory/low-stock")
    public List<StockLevelResponse> lowStock(@CurrentUser AuthenticatedUser user) {
        return inventoryService.listLowStock(user);
    }

    @PostMapping("/api/v1/inventory/{ingredientId}/adjustments")
    @Operation(summary = "Add (positive) or remove (negative) stock, unit g/kg/ml/l/pc")
    public StockLevelResponse adjust(@CurrentUser AuthenticatedUser user, @PathVariable Long ingredientId,
                                     @Valid @RequestBody StockAdjustmentRequest request) {
        return inventoryService.adjustStock(user, ingredientId, request);
    }
}
