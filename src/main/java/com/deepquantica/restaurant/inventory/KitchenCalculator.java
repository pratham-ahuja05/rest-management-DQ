package com.deepquantica.restaurant.inventory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * Deterministic kitchen arithmetic. Never delegated to the LLM.
 * <ul>
 *   <li>max portions = min over ingredients of floor(available / perPortion)</li>
 *   <li>shortfall    = max(0, perPortion * portions - available)</li>
 * </ul>
 */
public final class KitchenCalculator {

    private KitchenCalculator() {
    }

    public record RecipeLine(Long ingredientId, String ingredientName, BaseUnit unit, BigDecimal perPortion) {
    }

    public record IngredientRequirement(Long ingredientId, String ingredientName, BaseUnit unit,
                                        BigDecimal perPortion, BigDecimal required,
                                        BigDecimal available, BigDecimal shortfall) {
    }

    /** @return the number of whole portions the stock allows; 0 for an empty recipe */
    public static int maxPortions(List<RecipeLine> recipe, Map<Long, BigDecimal> stock) {
        if (recipe.isEmpty()) {
            return 0;
        }
        long max = Long.MAX_VALUE;
        for (RecipeLine line : recipe) {
            BigDecimal available = stock.getOrDefault(line.ingredientId(), BigDecimal.ZERO);
            long portions = available.divide(line.perPortion(), 0, RoundingMode.FLOOR).longValueExact();
            max = Math.min(max, portions);
        }
        return (int) Math.min(max, Integer.MAX_VALUE);
    }

    public static List<IngredientRequirement> requirements(List<RecipeLine> recipe, int portions,
                                                           Map<Long, BigDecimal> stock) {
        BigDecimal count = BigDecimal.valueOf(portions);
        return recipe.stream()
                .map(line -> {
                    BigDecimal required = line.perPortion().multiply(count);
                    BigDecimal available = stock.getOrDefault(line.ingredientId(), BigDecimal.ZERO);
                    BigDecimal shortfall = required.subtract(available).max(BigDecimal.ZERO);
                    return new IngredientRequirement(line.ingredientId(), line.ingredientName(), line.unit(),
                            line.perPortion(), required, available, shortfall);
                })
                .toList();
    }
}
