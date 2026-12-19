package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.inventory.KitchenCalculator.IngredientRequirement;
import com.deepquantica.restaurant.inventory.KitchenCalculator.RecipeLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KitchenCalculatorTest {

    // Paneer Butter Masala: paneer 200 g, butter 30 g
    private final List<RecipeLine> paneerButterMasala = List.of(
            new RecipeLine(1L, "Paneer", BaseUnit.GRAM, new BigDecimal("200")),
            new RecipeLine(2L, "Butter", BaseUnit.GRAM, new BigDecimal("30")));

    @Test
    void maxPortionsIsTheMinimumOfFlooredRatios() {
        // paneer 1000/200 = 5, butter 100/30 = 3.33 -> 3
        Map<Long, BigDecimal> stock = Map.of(1L, new BigDecimal("1000"), 2L, new BigDecimal("100"));
        assertThat(KitchenCalculator.maxPortions(paneerButterMasala, stock)).isEqualTo(3);
    }

    @Test
    void missingIngredientMeansZeroPortions() {
        assertThat(KitchenCalculator.maxPortions(paneerButterMasala, Map.of(1L, new BigDecimal("1000")))).isZero();
    }

    @Test
    void emptyRecipeMeansZeroPortions() {
        assertThat(KitchenCalculator.maxPortions(List.of(), Map.of())).isZero();
    }

    @Test
    void requirementsReportShortfallNeverNegative() {
        Map<Long, BigDecimal> stock = Map.of(1L, new BigDecimal("12000"), 2L, new BigDecimal("1000"));
        List<IngredientRequirement> req = KitchenCalculator.requirements(paneerButterMasala, 50, stock);

        IngredientRequirement paneer = req.get(0);
        assertThat(paneer.required()).isEqualByComparingTo("10000");
        assertThat(paneer.shortfall()).isEqualByComparingTo("0");

        IngredientRequirement butter = req.get(1);
        assertThat(butter.required()).isEqualByComparingTo("1500");
        assertThat(butter.shortfall()).isEqualByComparingTo("500");
    }
}
