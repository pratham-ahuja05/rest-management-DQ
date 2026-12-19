package com.deepquantica.restaurant.assistant.action;

import com.deepquantica.restaurant.assistant.AiProperties;
import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.inventory.InventoryService;
import com.deepquantica.restaurant.order.OrderService;
import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.order.dto.OrderPreview;
import com.deepquantica.restaurant.order.dto.OrderResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Two-step confirmation for AI-proposed writes.
 * Confirmation never calls the LLM: it executes the stored, backend-validated payload after
 * re-checking ownership, branch, role, expiry, status and current business rules,
 * all inside ONE transaction together with the PENDING -> EXECUTED transition.
 */
@Service
public class PendingActionService {

    private final PendingAiActionRepository repository;
    private final OrderService orderService;
    private final InventoryService inventoryService;
    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;

    public PendingActionService(PendingAiActionRepository repository, OrderService orderService,
                                InventoryService inventoryService, ObjectMapper objectMapper,
                                AiProperties aiProperties) {
        this.repository = repository;
        this.orderService = orderService;
        this.inventoryService = inventoryService;
        this.objectMapper = objectMapper;
        this.aiProperties = aiProperties;
    }

    /** Persists a proposal. Touches only pending_ai_action, never business tables. */
    @Transactional
    public PendingActionView create(AuthenticatedUser user, PendingActionDraft draft) {
        if (!draft.type().isAllowedFor(user.role())) {
            throw ApiException.forbidden("Action " + draft.type() + " is not permitted for role " + user.role());
        }
        PendingAiAction action = new PendingAiAction(user.userId(), user.branchId(), draft.type(),
                objectMapper.valueToTree(draft.payload()), Instant.now().plus(aiProperties.pendingActionTtl()));
        return PendingActionView.of(repository.save(action), draft.preview());
    }

    @Transactional
    public ActionOutcome confirm(AuthenticatedUser user, UUID actionId) {
        PendingAiAction action = lockOwned(user, actionId);
        requirePending(action);
        if (action.isExpiredAt(Instant.now())) {
            action.markExpired();
            return ActionOutcome.expired(action.getId());
        }
        if (!action.getActionType().isAllowedFor(user.role())) {
            throw ApiException.forbidden("Your role no longer permits this action");
        }
        return switch (action.getActionType()) {
            case CREATE_ORDER -> executeCreateOrder(user, action);
            case ADD_INVENTORY -> executeAddInventory(user, action);
        };
    }

    private ActionOutcome executeCreateOrder(AuthenticatedUser user, PendingAiAction action) {
        CreateOrderPayload payload = read(action, CreateOrderPayload.class);
        List<OrderLineRequest> lines = payload.lines().stream()
                .map(l -> new OrderLineRequest(l.menuItemId(), l.quantity()))
                .toList();

        // Re-validate with current data: branch ownership, availability, prices.
        OrderPreview current = orderService.preview(user, lines);
        if (!current.allItemsOnMenu()) {
            throw ApiException.conflict("MENU_ITEM_UNAVAILABLE",
                    "An item in this order is no longer available", current);
        }
        if (pricesChanged(payload, current)) {
            action.markCancelled("PRICE_CHANGED");
            PendingActionView replacement = create(user, new PendingActionDraft(ActionType.CREATE_ORDER,
                    toPayload(current), current, "Updated order preview with current prices"));
            return ActionOutcome.priceChanged(action.getId(), replacement);
        }

        OrderResponse order = orderService.create(user, new CreateOrderRequest(lines));
        if (order.totalAmount().compareTo(payload.totalAmount()) != 0) {
            // A price changed between the check above and the insert: roll everything back.
            throw ApiException.conflict("PRICE_CHANGED", "Menu prices changed, please retry");
        }
        action.markExecuted(order.id());
        return ActionOutcome.executed(action.getId(), order);
    }

    private ActionOutcome executeAddInventory(AuthenticatedUser user, PendingAiAction action) {
        AddInventoryPayload payload = read(action, AddInventoryPayload.class);
        SortedMap<Long, BigDecimal> additions = new TreeMap<>();
        payload.lines().forEach(l -> additions.merge(l.ingredientId(), l.quantity(), BigDecimal::add));
        var stock = inventoryService.addStockForAiAction(user, action.getId(), additions);
        action.markExecuted(null);
        return ActionOutcome.executed(action.getId(), Map.of("updatedStock", stock));
    }


    private PendingAiAction lockOwned(AuthenticatedUser user, UUID actionId) {
        PendingAiAction action = repository.lockById(actionId)
                .orElseThrow(() -> ApiException.notFound("Action not found"));
        // Only the user who requested the preview, in the same branch, may confirm it.
        if (!action.getUserId().equals(user.userId()) || !action.getBranchId().equals(user.branchId())) {
            throw ApiException.forbidden("Access denied");
        }
        return action;
    }

    private static void requirePending(PendingAiAction action) {
        switch (action.getStatus()) {
            case PENDING -> {
            }
            case EXECUTED -> throw ApiException.conflict("ACTION_ALREADY_EXECUTED",
                    "This action has already been executed",
                    action.getResultResourceId() == null ? null : Map.of("resultResourceId", action.getResultResourceId()));
            case EXPIRED -> throw ApiException.conflict("ACTION_EXPIRED", "This action has expired");
            case CANCELLED -> throw ApiException.conflict("ACTION_CANCELLED",
                    "This action was cancelled (" + action.getStatusReason() + ")");
        }
    }

    private static boolean pricesChanged(CreateOrderPayload payload, OrderPreview current) {
        if (payload.totalAmount().compareTo(current.totalAmount()) != 0) {
            return true;
        }
        Map<Long, BigDecimal> currentPrices = new TreeMap<>();
        current.lines().forEach(l -> currentPrices.put(l.menuItemId(), l.unitPrice()));
        return payload.lines().stream()
                .anyMatch(l -> currentPrices.get(l.menuItemId()) == null
                        || currentPrices.get(l.menuItemId()).compareTo(l.unitPrice()) != 0);
    }

    public static CreateOrderPayload toPayload(OrderPreview preview) {
        return new CreateOrderPayload(preview.lines().stream()
                .map(l -> new CreateOrderPayload.Line(l.menuItemId(), l.name(), l.quantity(), l.unitPrice()))
                .toList(), preview.totalAmount());
    }

    private <T> T read(PendingAiAction action, Class<T> type) {
        try {
            return objectMapper.treeToValue(action.getPayload(), type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt payload for action " + action.getId(), e);
        }
    }
}
