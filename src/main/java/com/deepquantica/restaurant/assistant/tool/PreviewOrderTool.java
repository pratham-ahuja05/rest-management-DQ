package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.assistant.action.ActionType;
import com.deepquantica.restaurant.assistant.action.PendingActionDraft;
import com.deepquantica.restaurant.assistant.action.PendingActionService;
import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.menu.MenuItem;
import com.deepquantica.restaurant.menu.MenuService;
import com.deepquantica.restaurant.order.OrderService;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.order.dto.OrderPreview;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds an order PREVIEW from item names and quantities. It never creates the order:
 * it returns a pending action that the user must confirm via the confirmation endpoint.
 * Note the schema: no price, total, id or branch fields exist, so the model cannot supply them.
 */
@Component
public class PreviewOrderTool implements AssistantTool {

    record Item(@NotBlank @Size(max = 120) String itemName, @NotNull @Min(1) @Max(100) Integer quantity) {
    }

    record Args(@NotEmpty @Size(max = 20) List<@Valid @NotNull Item> items) {
    }

    private final ToolArgumentParser parser;
    private final NameResolver resolver;
    private final MenuService menuService;
    private final OrderService orderService;

    public PreviewOrderTool(ToolArgumentParser parser, NameResolver resolver, MenuService menuService,
                            OrderService orderService) {
        this.parser = parser;
        this.resolver = resolver;
        this.menuService = menuService;
        this.orderService = orderService;
    }

    @Override
    public String name() {
        return "preview_order";
    }

    @Override
    public String description() {
        return "Prepare an order preview for the user to confirm. Only call it when the user clearly stated "
                + "every item AND its quantity. Prices and totals are computed by the system.";
    }

    @Override
    public JsonNode parametersSchema() {
        return ToolSchemas.parse("""
                {"type": "object",
                 "properties": {
                   "items": {
                     "type": "array", "minItems": 1, "maxItems": 20,
                     "items": {
                       "type": "object",
                       "properties": {
                         "itemName": {"type": "string", "description": "Menu item name"},
                         "quantity": {"type": "integer", "minimum": 1, "maximum": 100}
                       },
                       "required": ["itemName", "quantity"],
                       "additionalProperties": false
                     }
                   }
                 },
                 "required": ["items"],
                 "additionalProperties": false}
                """);
    }

    @Override
    public Set<Role> allowedRoles() {
        return Set.of(Role.MANAGER, Role.WAITER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        Args args = parser.parse(arguments, Args.class);
        List<MenuItem> menu = menuService.activeMenu(user);

        List<OrderLineRequest> lines = new ArrayList<>();
        Map<String, List<String>> unresolved = new LinkedHashMap<>();
        for (Item item : args.items()) {
            NameMatcher.Match<MenuItem> match = resolver.menuItem(menu, item.itemName());
            if (match.isExact()) {
                lines.add(new OrderLineRequest(match.exact().getId(), item.quantity()));
            } else {
                unresolved.put(item.itemName(), match.candidates().stream().map(MenuItem::getName).toList());
            }
        }
        if (!unresolved.isEmpty()) {
            List<String> questions = new ArrayList<>();
            List<String> options = new ArrayList<>();
            unresolved.forEach((name, candidates) -> {
                questions.add(NameResolver.unresolvedQuestion("menu item", name, candidates));
                options.addAll(candidates);
            });
            return ToolResult.clarification(String.join(" ", questions), options);
        }

        OrderPreview preview = orderService.preview(user, lines);
        if (!preview.allItemsOnMenu()) {
            List<Map<String, Object>> unavailable = preview.lines().stream()
                    .filter(l -> !l.onMenu())
                    .map(l -> Map.<String, Object>of(
                            "item", l.name(),
                            "alternatives", menuService.alternatives(user, l.menuItemId(), l.quantity())))
                    .toList();
            // No preview/pending action: the order could not be created anyway.
            return ToolResult.data(Map.of(
                    "orderPreviewCreated", false,
                    "reason", "MENU_ITEM_UNAVAILABLE",
                    "unavailableItems", unavailable));
        }
        return ToolResult.confirmation(new PendingActionDraft(ActionType.CREATE_ORDER,
                PendingActionService.toPayload(preview), preview,
                "Order preview: " + preview.lines().size() + " item(s), total " + preview.totalAmount()
                        + (preview.stockSufficient() ? "" : " (warning: current stock is insufficient to confirm)")));
    }
}
