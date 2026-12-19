package com.deepquantica.restaurant.menu;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.BranchInventoryRepository;
import com.deepquantica.restaurant.inventory.Ingredient;
import com.deepquantica.restaurant.inventory.IngredientRepository;
import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.inventory.KitchenCalculator;
import com.deepquantica.restaurant.inventory.KitchenCalculator.RecipeLine;
import com.deepquantica.restaurant.inventory.MeasurementUnit;
import com.deepquantica.restaurant.menu.dto.ItemAvailabilityResponse;
import com.deepquantica.restaurant.menu.dto.MenuItemRequest;
import com.deepquantica.restaurant.menu.dto.MenuItemResponse;
import com.deepquantica.restaurant.menu.dto.PortionPlanResponse;
import com.deepquantica.restaurant.menu.dto.RecipeLineRequest;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MenuService {

    private final MenuItemRepository menuItemRepository;
    private final IngredientRepository ingredientRepository;
    private final BranchInventoryRepository inventoryRepository;
    private final InventoryService inventoryService;

    public MenuService(MenuItemRepository menuItemRepository, IngredientRepository ingredientRepository,
                       BranchInventoryRepository inventoryRepository, InventoryService inventoryService) {
        this.menuItemRepository = menuItemRepository;
        this.ingredientRepository = ingredientRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional(readOnly = true)
    public List<MenuItemResponse> list(AuthenticatedUser user) {
        return activeMenu(user).stream().map(MenuItemResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MenuItemResponse get(AuthenticatedUser user, Long id) {
        return MenuItemResponse.from(loadInBranch(user, id));
    }

    @Transactional(readOnly = true)
    public List<MenuItem> activeMenu(AuthenticatedUser user) {
        return menuItemRepository.findActiveInBranch(user.branchId());
    }

    @Transactional
    public MenuItemResponse create(AuthenticatedUser user, MenuItemRequest request) {
        user.requireRole(Role.MANAGER);
        if (menuItemRepository.existsByBranchIdAndNormalizedName(user.branchId(), NameMatcher.normalize(request.name()))) {
            throw ApiException.conflict("DUPLICATE_MENU_ITEM", "A menu item with this name already exists");
        }
        MenuItem item = new MenuItem(user.branchId(), request.name(), request.description(), request.category(),
                request.price(), request.available() == null || request.available());
        if (request.recipe() != null) {
            applyRecipe(user, item, request.recipe());
        }
        return MenuItemResponse.from(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemResponse update(AuthenticatedUser user, Long id, MenuItemRequest request) {
        user.requireRole(Role.MANAGER);
        MenuItem item = loadInBranch(user, id);
        String newName = NameMatcher.normalize(request.name());
        if (!newName.equals(item.getNormalizedName())
                && menuItemRepository.existsByBranchIdAndNormalizedName(user.branchId(), newName)) {
            throw ApiException.conflict("DUPLICATE_MENU_ITEM", "A menu item with this name already exists");
        }
        item.rename(request.name());
        item.setDescription(request.description());
        item.setCategory(request.category());
        item.setPrice(request.price()); // existing orders keep their own price copy
        if (request.available() != null) {
            item.setAvailable(request.available());
        }
        if (request.recipe() != null) {
            applyRecipe(user, item, request.recipe());
        }
        return MenuItemResponse.from(item);
    }

    @Transactional
    public MenuItemResponse setAvailability(AuthenticatedUser user, Long id, boolean available) {
        user.requireRole(Role.MANAGER);
        MenuItem item = loadInBranch(user, id);
        item.setAvailable(available);
        return MenuItemResponse.from(item);
    }

    @Transactional
    public void deactivate(AuthenticatedUser user, Long id) {
        user.requireRole(Role.MANAGER);
        loadInBranch(user, id).setActive(false);
    }

    @Transactional
    public MenuItemResponse replaceRecipe(AuthenticatedUser user, Long id, List<RecipeLineRequest> lines) {
        user.requireRole(Role.MANAGER);
        MenuItem item = loadInBranch(user, id);
        applyRecipe(user, item, lines);
        return MenuItemResponse.from(item);
    }

    // ---- availability / planning (used by the assistant)

    public ItemAvailabilityResponse availabilityOf(MenuItem item, int quantity, Map<Long, BigDecimal> stock) {
        int maxPortions = KitchenCalculator.maxPortions(item.recipeLines(), stock);
        boolean onMenu = item.isOrderable();
        return new ItemAvailabilityResponse(item.getId(), item.getName(), item.getPrice(), onMenu, maxPortions,
                onMenu && maxPortions >= quantity);
    }

    // other items of the branch that can be served right now, same category first
    @Transactional(readOnly = true)
    public List<ItemAvailabilityResponse> alternatives(AuthenticatedUser user, Long id, int quantity) {
        MenuItem original = loadInBranch(user, id);
        Map<Long, BigDecimal> stock = inventoryService.availableQuantities(user.branchId());
        return activeMenu(user).stream()
                .filter(m -> !m.getId().equals(original.getId()))
                .sorted(Comparator.comparing((MenuItem m) -> m.getCategory() != original.getCategory())
                        .thenComparing(MenuItem::getName))
                .map(m -> availabilityOf(m, quantity, stock))
                .filter(ItemAvailabilityResponse::canFulfil)
                .limit(3)
                .toList();
    }

    @Transactional(readOnly = true)
    public PortionPlanResponse portionPlan(AuthenticatedUser user, Long id, int portions) {
        user.requireRole(Role.MANAGER);
        MenuItem item = loadInBranch(user, id);
        Map<Long, BigDecimal> stock = inventoryService.availableQuantities(user.branchId());
        List<RecipeLine> recipe = item.recipeLines();
        int max = KitchenCalculator.maxPortions(recipe, stock);
        return new PortionPlanResponse(item.getName(), portions, max, !recipe.isEmpty() && max >= portions,
                KitchenCalculator.requirements(recipe, portions, stock));
    }

    // Cross-branch id -> 403, unknown id -> 404
    public MenuItem loadInBranch(AuthenticatedUser user, Long id) {
        return menuItemRepository.findInBranch(id, user.branchId())
                .orElseThrow(() -> menuItemRepository.existsById(id)
                        ? ApiException.forbidden("Access denied")
                        : ApiException.notFound("Menu item #" + id + " not found"));
    }

    // Updates rows in place instead of delete + insert (unique key on menu_item_id, ingredient_id)
    private void applyRecipe(AuthenticatedUser user, MenuItem item, List<RecipeLineRequest> lines) {
        Map<Long, BigDecimal> desired = new HashMap<>();
        Map<Long, Ingredient> ingredients = new HashMap<>();
        for (RecipeLineRequest line : lines) {
            Ingredient ingredient = ingredientRepository.findById(line.ingredientId())
                    .orElseThrow(() -> ApiException.badRequest("UNKNOWN_INGREDIENT",
                            "Ingredient #" + line.ingredientId() + " does not exist"));
            if (!inventoryRepository.existsByBranchIdAndIngredient_Id(user.branchId(), ingredient.getId())) {
                throw ApiException.badRequest("INGREDIENT_NOT_TRACKED",
                        ingredient.getName() + " is not tracked in your branch inventory");
            }
            if (desired.containsKey(ingredient.getId())) {
                throw ApiException.badRequest("DUPLICATE_INGREDIENT", ingredient.getName() + " appears twice");
            }
            desired.put(ingredient.getId(), MeasurementUnit.toBase(line.quantity(), line.unit(), ingredient.getBaseUnit()));
            ingredients.put(ingredient.getId(), ingredient);
        }

        item.getRecipe().removeIf(r -> !desired.containsKey(r.getIngredient().getId()));
        for (RecipeIngredient existing : item.getRecipe()) {
            existing.setQuantityPerPortion(desired.remove(existing.getIngredient().getId()));
        }
        desired.forEach((ingredientId, qty) ->
                item.getRecipe().add(new RecipeIngredient(item, ingredients.get(ingredientId), qty)));
    }
}
