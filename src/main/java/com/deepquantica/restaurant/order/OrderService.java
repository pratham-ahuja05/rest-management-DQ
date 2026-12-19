package com.deepquantica.restaurant.order;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.menu.MenuItem;
import com.deepquantica.restaurant.menu.MenuItemRepository;
import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.order.dto.OrderPreview;
import com.deepquantica.restaurant.order.dto.OrderResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Order lifecycle: CREATED -> CONFIRMED -> COMPLETED, cancel from CREATED or CONFIRMED.
 * State changes always lock the order row first, then the inventory rows (by ingredient id),
 * so two requests on the same order are serialized and can't deadlock each other.
 */
@Service
public class OrderService {

    private final RestaurantOrderRepository orderRepository;
    private final OrderIngredientConsumptionRepository consumptionRepository;
    private final MenuItemRepository menuItemRepository;
    private final InventoryService inventoryService;

    public OrderService(RestaurantOrderRepository orderRepository,
                        OrderIngredientConsumptionRepository consumptionRepository,
                        MenuItemRepository menuItemRepository,
                        InventoryService inventoryService) {
        this.orderRepository = orderRepository;
        this.consumptionRepository = consumptionRepository;
        this.menuItemRepository = menuItemRepository;
        this.inventoryService = inventoryService;
    }

    // Prices always come from the DB. No stock is touched here.
    @Transactional
    public OrderResponse create(AuthenticatedUser user, CreateOrderRequest request) {
        user.requireRole(Role.MANAGER, Role.WAITER);
        Map<Long, Integer> quantities = mergeLines(request.items());
        Map<Long, MenuItem> menuItems = loadMenuItems(user, quantities.keySet());

        RestaurantOrder order = new RestaurantOrder(user.branchId(), user.userId());
        quantities.forEach((menuItemId, quantity) -> {
            MenuItem item = menuItems.get(menuItemId);
            if (!item.isOrderable()) {
                throw ApiException.conflict("MENU_ITEM_UNAVAILABLE", item.getName() + " is currently not available");
            }
            order.addItem(new OrderItem(order, item.getId(), item.getName(), item.getPrice(), quantity));
        });
        return OrderResponse.from(orderRepository.save(order));
    }

    // Read-only preview used by the AI assistant (and re-checked when an AI action is confirmed)
    @Transactional(readOnly = true)
    public OrderPreview preview(AuthenticatedUser user, List<OrderLineRequest> lines) {
        user.requireRole(Role.MANAGER, Role.WAITER);
        Map<Long, Integer> quantities = mergeLines(lines);
        Map<Long, MenuItem> menuItems = loadMenuItems(user, quantities.keySet());

        List<OrderPreview.Line> previewLines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        boolean allOnMenu = true;
        for (Map.Entry<Long, Integer> e : quantities.entrySet()) {
            MenuItem item = menuItems.get(e.getKey());
            BigDecimal lineTotal = item.getPrice().multiply(BigDecimal.valueOf(e.getValue()));
            previewLines.add(new OrderPreview.Line(item.getId(), item.getName(), e.getValue(), item.getPrice(),
                    lineTotal, item.isOrderable()));
            total = total.add(lineTotal);
            allOnMenu &= item.isOrderable();
        }

        // combined requirement of all lines vs. current stock (just a hint, the real check is at confirm)
        Map<Long, BigDecimal> stock = inventoryService.availableQuantities(user.branchId());
        boolean stockSufficient = aggregateRequirements(quantities, menuItems).entrySet().stream()
                .allMatch(e -> stock.getOrDefault(e.getKey(), BigDecimal.ZERO).compareTo(e.getValue()) >= 0);
        return new OrderPreview(previewLines, total, allOnMenu, stockSufficient);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(AuthenticatedUser user, Long orderId) {
        user.requireRole(Role.MANAGER, Role.WAITER);
        RestaurantOrder order = orderRepository.findByIdAndBranchId(orderId, user.branchId())
                .orElseThrow(() -> notInBranch(orderId));
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> list(AuthenticatedUser user, OrderStatus status, int page, int size) {
        user.requireRole(Role.MANAGER, Role.WAITER);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RestaurantOrder> orders = status == null
                ? orderRepository.findByBranchId(user.branchId(), pageable)
                : orderRepository.findByBranchIdAndStatus(user.branchId(), status, pageable);
        return orders.map(OrderResponse::from);
    }

    /**
     * CREATED -> CONFIRMED and deduct ingredients.
     * A second confirm of the same order waits on the row lock, then sees CONFIRMED and gets 409,
     * so stock is never deducted twice.
     */
    @Transactional
    public OrderResponse confirm(AuthenticatedUser user, Long orderId) {
        user.requireRole(Role.MANAGER, Role.WAITER);
        RestaurantOrder order = lockOrder(user, orderId);
        if (order.getStatus() != OrderStatus.CREATED) {
            String code = order.getStatus() == OrderStatus.CONFIRMED ? "ORDER_ALREADY_CONFIRMED" : "INVALID_ORDER_STATE";
            throw ApiException.conflict(code, "Order #" + orderId + " is " + order.getStatus(),
                    Map.of("currentStatus", order.getStatus()));
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        order.getItems().forEach(i -> quantities.put(i.getMenuItemId(), i.getQuantity()));
        Map<Long, MenuItem> menuItems = menuItemRepository.findAllInBranch(quantities.keySet(), user.branchId())
                .stream().collect(Collectors.toMap(MenuItem::getId, Function.identity()));
        for (MenuItem item : menuItems.values()) {
            if (item.getRecipe().isEmpty()) {
                throw ApiException.conflict("RECIPE_MISSING", item.getName() + " has no recipe defined");
            }
        }

        SortedMap<Long, BigDecimal> required = aggregateRequirements(quantities, menuItems);
        inventoryService.deductForOrder(user.branchId(), order.getId(), user.userId(), required);
        // remember exactly what was used, so a cancel can give back the same amounts
        required.forEach((ingredientId, qty) ->
                consumptionRepository.save(new OrderIngredientConsumption(order.getId(), ingredientId, qty)));
        order.confirm(user.userId());
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse complete(AuthenticatedUser user, Long orderId) {
        user.requireRole(Role.MANAGER);
        RestaurantOrder order = lockOrder(user, orderId);
        order.complete(user.userId());
        return OrderResponse.from(order);
    }

    /**
     * Cancel. If the order was CONFIRMED the recorded consumption is restored
     * (not recalculated from the current recipe). A second cancel gets 409.
     */
    @Transactional
    public OrderResponse cancel(AuthenticatedUser user, Long orderId) {
        user.requireRole(Role.MANAGER);
        RestaurantOrder order = lockOrder(user, orderId);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("ORDER_ALREADY_CANCELLED", "Order #" + orderId + " is already cancelled");
        }
        boolean wasConfirmed = order.getStatus() == OrderStatus.CONFIRMED;
        order.cancel(user.userId()); // throws 409 for COMPLETED
        if (wasConfirmed) {
            SortedMap<Long, BigDecimal> consumed = new TreeMap<>();
            consumptionRepository.findByOrderId(order.getId())
                    .forEach(c -> consumed.put(c.getIngredientId(), c.getQuantity()));
            inventoryService.restoreForOrder(user.branchId(), order.getId(), user.userId(), consumed);
        }
        return OrderResponse.from(order);
    }

    private RestaurantOrder lockOrder(AuthenticatedUser user, Long orderId) {
        return orderRepository.lockInBranch(orderId, user.branchId()).orElseThrow(() -> notInBranch(orderId));
    }

    // Cross-branch id -> 403 ("access denied"), unknown id -> 404
    private ApiException notInBranch(Long orderId) {
        return orderRepository.existsById(orderId)
                ? ApiException.forbidden("Access denied")
                : ApiException.notFound("Order #" + orderId + " not found");
    }

    // same menu item twice in one request -> one line with the summed quantity
    private static Map<Long, Integer> mergeLines(List<OrderLineRequest> lines) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (OrderLineRequest line : lines) {
            merged.merge(line.menuItemId(), line.quantity(), Integer::sum);
        }
        if (merged.values().stream().anyMatch(q -> q > OrderLineRequest.MAX_QUANTITY)) {
            throw ApiException.badRequest("INVALID_QUANTITY",
                    "At most " + OrderLineRequest.MAX_QUANTITY + " portions per menu item");
        }
        return merged;
    }

    private Map<Long, MenuItem> loadMenuItems(AuthenticatedUser user, Set<Long> ids) {
        Map<Long, MenuItem> found = menuItemRepository.findAllInBranch(ids, user.branchId()).stream()
                .collect(Collectors.toMap(MenuItem::getId, Function.identity()));
        for (Long id : ids) {
            if (!found.containsKey(id)) {
                throw menuItemRepository.existsById(id)
                        ? ApiException.forbidden("Access denied")
                        : ApiException.notFound("Menu item #" + id + " not found");
            }
        }
        return found;
    }

    // recipe qty x portions, summed per ingredient over all lines (TreeMap = sorted by ingredient id)
    private static SortedMap<Long, BigDecimal> aggregateRequirements(Map<Long, Integer> quantities,
                                                                     Map<Long, MenuItem> menuItems) {
        SortedMap<Long, BigDecimal> required = new TreeMap<>();
        quantities.forEach((menuItemId, qty) -> menuItems.get(menuItemId).recipeLines().forEach(line ->
                required.merge(line.ingredientId(), line.perPortion().multiply(BigDecimal.valueOf(qty)),
                        BigDecimal::add)));
        return required;
    }
}
