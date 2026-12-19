package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.assistant.action.ActionType;
import com.deepquantica.restaurant.assistant.action.AddInventoryPayload;
import com.deepquantica.restaurant.assistant.action.PendingActionDraft;
import com.deepquantica.restaurant.common.NameMatcher;
import com.deepquantica.restaurant.inventory.BaseUnit;
import com.deepquantica.restaurant.inventory.BranchInventory;
import com.deepquantica.restaurant.inventory.MeasurementUnit;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Add 5 kg of paneer and 2 kg of butter": resolves ingredients tracked in the branch, converts
 * units in Java, and returns a pending ADD_INVENTORY action. Stock is NOT changed until confirmed.
 */
@Component
public class PreviewInventoryAdditionTool implements AssistantTool {

    static final BigDecimal MAX_BASE_QUANTITY = new BigDecimal("1000000");

    record Item(@NotBlank @Size(max = 100) String ingredientName,
                @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000000") BigDecimal quantity,
                @NotBlank @Size(max = 16) String unit) {
    }

    record Args(@NotEmpty @Size(max = 20) List<@Valid @NotNull Item> items) {
    }

    record PreviewLine(Long ingredientId, String ingredientName, BigDecimal currentQuantity,
                       BigDecimal quantityToAdd, BigDecimal quantityAfter, BaseUnit unit,
                       String requested) {
    }

    private final ToolArgumentParser parser;
    private final NameResolver resolver;

    public PreviewInventoryAdditionTool(ToolArgumentParser parser, NameResolver resolver) {
        this.parser = parser;
        this.resolver = resolver;
    }

    @Override
    public String name() {
        return "preview_inventory_addition";
    }

    @Override
    public String description() {
        return "Prepare a stock ADDITION (e.g. a delivery) for the manager to confirm. Every item needs an explicit "
                + "quantity and unit (g, kg, ml, l, pc). If the user did not give them, ask instead of guessing.";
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
                         "ingredientName": {"type": "string"},
                         "quantity": {"type": "number", "exclusiveMinimum": 0},
                         "unit": {"type": "string", "enum": ["g", "kg", "ml", "l", "pc"]}
                       },
                       "required": ["ingredientName", "quantity", "unit"],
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
        return Set.of(Role.MANAGER);
    }

    @Override
    public ToolResult execute(JsonNode arguments, AuthenticatedUser user) {
        user.requireRole(Role.MANAGER);
        Args args = parser.parse(arguments, Args.class);
        List<BranchInventory> stock = resolver.branchStock(user);

        Map<Long, BigDecimal> additions = new LinkedHashMap<>();
        Map<Long, BranchInventory> rows = new LinkedHashMap<>();
        Map<Long, List<String>> requested = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        List<String> options = new ArrayList<>();

        for (Item item : args.items()) {
            NameMatcher.Match<BranchInventory> match = resolver.stockItem(stock, item.ingredientName());
            if (!match.isExact()) {
                List<String> names = match.candidates().stream().map(s -> s.getIngredient().getName()).toList();
                problems.add(NameResolver.unresolvedQuestion("ingredient", item.ingredientName(), names));
                options.addAll(names);
                continue;
            }
            BranchInventory row = match.exact();
            BigDecimal base;
            try {
                base = MeasurementUnit.toBase(item.quantity(), item.unit(), row.getIngredient().getBaseUnit());
            } catch (com.deepquantica.restaurant.common.ApiException e) {
                problems.add(row.getIngredient().getName() + ": " + e.getMessage()
                        + " (stored in " + row.getIngredient().getBaseUnit().symbol() + ")");
                continue;
            }
            additions.merge(row.getIngredientId(), base, BigDecimal::add);
            rows.put(row.getIngredientId(), row);
            requested.computeIfAbsent(row.getIngredientId(), k -> new ArrayList<>())
                    .add(item.quantity().stripTrailingZeros().toPlainString() + " " + item.unit());
        }
        if (!problems.isEmpty()) {
            return ToolResult.clarification(String.join(" ", problems), options);
        }
        for (Map.Entry<Long, BigDecimal> e : additions.entrySet()) {
            if (e.getValue().signum() <= 0 || e.getValue().compareTo(MAX_BASE_QUANTITY) > 0) {
                return ToolResult.error("INVALID_QUANTITY",
                        rows.get(e.getKey()).getIngredient().getName() + ": quantity must be between 0 and 1000 kg/l");
            }
        }

        List<PreviewLine> preview = new ArrayList<>();
        List<AddInventoryPayload.Line> payloadLines = new ArrayList<>();
        additions.forEach((ingredientId, quantity) -> {
            BranchInventory row = rows.get(ingredientId);
            preview.add(new PreviewLine(ingredientId, row.getIngredient().getName(), row.getQuantity(), quantity,
                    row.getQuantity().add(quantity), row.getIngredient().getBaseUnit(),
                    String.join(" + ", requested.get(ingredientId))));
            payloadLines.add(new AddInventoryPayload.Line(ingredientId, row.getIngredient().getName(), quantity,
                    row.getIngredient().getBaseUnit()));
        });
        return ToolResult.confirmation(new PendingActionDraft(ActionType.ADD_INVENTORY,
                new AddInventoryPayload(payloadLines), Map.of("additions", preview),
                "Stock addition preview for " + preview.size() + " ingredient(s)"));
    }
}
