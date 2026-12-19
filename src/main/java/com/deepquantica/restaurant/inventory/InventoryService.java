package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.inventory.dto.StockAdjustmentRequest;
import com.deepquantica.restaurant.inventory.dto.StockLevelResponse;
import com.deepquantica.restaurant.inventory.dto.StockShortfall;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * All stock changes go through this class. Each one locks the branch_inventory rows first
 * (SELECT ... FOR UPDATE, ordered by ingredient id), validates against the locked values and
 * writes a movement row in the same transaction. CHECK (quantity >= 0) in the DB is the last safety net.
 */
@Service
public class InventoryService {

    private final BranchInventoryRepository inventoryRepository;
    private final InventoryLedger ledger;

    public InventoryService(BranchInventoryRepository inventoryRepository, InventoryLedger ledger) {
        this.inventoryRepository = inventoryRepository;
        this.ledger = ledger;
    }

    @Transactional(readOnly = true)
    public List<StockLevelResponse> listStock(AuthenticatedUser user) {
        user.requireRole(Role.MANAGER);
        return inventoryRepository.findAllForBranch(user.branchId()).stream()
                .map(StockLevelResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StockLevelResponse> listLowStock(AuthenticatedUser user) {
        user.requireRole(Role.MANAGER);
        return inventoryRepository.findAllForBranch(user.branchId()).stream()
                .filter(BranchInventory::isLow)
                .map(StockLevelResponse::from)
                .toList();
    }

    // unlocked snapshot, only for previews / planning
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> availableQuantities(Long branchId) {
        return inventoryRepository.findAllForBranch(branchId).stream()
                .collect(Collectors.toMap(BranchInventory::getIngredientId, BranchInventory::getQuantity));
    }

    @Transactional(readOnly = true)
    public List<BranchInventory> stockRows(Long branchId) {
        return inventoryRepository.findAllForBranch(branchId);
    }

    @Transactional
    public StockLevelResponse adjustStock(AuthenticatedUser user, Long ingredientId, StockAdjustmentRequest request) {
        user.requireRole(Role.MANAGER);
        List<BranchInventory> rows = inventoryRepository.lockForUpdate(user.branchId(), List.of(ingredientId));
        if (rows.isEmpty()) {
            throw ApiException.notFound("Ingredient #" + ingredientId + " is not tracked in your branch");
        }
        BranchInventory stock = rows.get(0);
        BigDecimal delta = MeasurementUnit.toBase(request.quantity(), request.unit(), stock.getIngredient().getBaseUnit());
        if (delta.signum() == 0) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Quantity must not be zero");
        }
        stock.applyDelta(delta);
        ledger.record(new InventoryMovement(stock, MovementType.MANUAL_ADJUSTMENT, delta, user.userId(),
                null, null, request.reason()));
        return StockLevelResponse.from(stock);
    }

    /**
     * Deducts the summed requirements of an order. Everything is checked before anything is
     * deducted, so either all ingredients are deducted or none.
     * Must run inside the caller's transaction (order row already locked).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deductForOrder(Long branchId, Long orderId, Long userId, SortedMap<Long, BigDecimal> required) {
        Map<Long, BranchInventory> locked = lockAll(branchId, required);

        List<StockShortfall> shortfalls = new ArrayList<>();
        required.forEach((ingredientId, qty) -> {
            BranchInventory stock = locked.get(ingredientId);
            BigDecimal available = stock == null ? BigDecimal.ZERO : stock.getQuantity();
            if (available.compareTo(qty) < 0) {
                String name = stock == null ? "ingredient #" + ingredientId : stock.getIngredient().getName();
                shortfalls.add(new StockShortfall(ingredientId, name, qty, available, qty.subtract(available)));
            }
        });
        if (!shortfalls.isEmpty()) {
            throw ApiException.conflict("INSUFFICIENT_STOCK", "Insufficient stock to confirm the order", shortfalls);
        }

        required.forEach((ingredientId, qty) -> {
            BranchInventory stock = locked.get(ingredientId);
            stock.applyDelta(qty.negate());
            ledger.record(new InventoryMovement(stock, MovementType.ORDER_DEDUCTION, qty.negate(), userId,
                    orderId, null, null));
        });
    }

    // Puts back exactly what was recorded at confirmation time
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreForOrder(Long branchId, Long orderId, Long userId, SortedMap<Long, BigDecimal> consumed) {
        Map<Long, BranchInventory> locked = lockAll(branchId, consumed);
        consumed.forEach((ingredientId, qty) -> {
            BranchInventory stock = locked.get(ingredientId);
            stock.applyDelta(qty);
            ledger.record(new InventoryMovement(stock, MovementType.ORDER_RESTORATION, qty, userId,
                    orderId, null, null));
        });
    }

    // Used when a manager confirms an AI "add stock" action
    @Transactional(propagation = Propagation.MANDATORY)
    public List<StockLevelResponse> addStockForAiAction(AuthenticatedUser user, UUID actionId,
                                                        SortedMap<Long, BigDecimal> additions) {
        user.requireRole(Role.MANAGER);
        Map<Long, BranchInventory> locked = lockAll(user.branchId(), additions);
        List<StockLevelResponse> result = new ArrayList<>();
        additions.forEach((ingredientId, qty) -> {
            BranchInventory stock = locked.get(ingredientId);
            if (stock == null) {
                throw ApiException.conflict("INGREDIENT_NOT_TRACKED", "Ingredient is no longer tracked in this branch");
            }
            stock.applyDelta(qty);
            ledger.record(new InventoryMovement(stock, MovementType.AI_ADDITION, qty, user.userId(),
                    null, actionId, "AI assistant (confirmed)"));
            result.add(StockLevelResponse.from(stock));
        });
        return result;
    }

    private Map<Long, BranchInventory> lockAll(Long branchId, SortedMap<Long, BigDecimal> byIngredient) {
        if (byIngredient.isEmpty()) {
            return Map.of();
        }
        return inventoryRepository.lockForUpdate(branchId, byIngredient.keySet()).stream()
                .collect(Collectors.toMap(BranchInventory::getIngredientId, Function.identity()));
    }
}
