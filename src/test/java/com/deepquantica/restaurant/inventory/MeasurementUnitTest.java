package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.common.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeasurementUnitTest {

    @Test
    void convertsKilogramsToGramsAndLitresToMillilitres() {
        assertThat(MeasurementUnit.toBase(new BigDecimal("5"), "kg", BaseUnit.GRAM)).isEqualByComparingTo("5000");
        assertThat(MeasurementUnit.toBase(new BigDecimal("1.25"), "Litres", BaseUnit.MILLILITRE))
                .isEqualByComparingTo("1250");
        assertThat(MeasurementUnit.toBase(new BigDecimal("12"), "pcs", BaseUnit.PIECE)).isEqualByComparingTo("12");
    }

    @Test
    void blankUnitMeansBaseUnit() {
        assertThat(MeasurementUnit.toBase(new BigDecimal("30"), null, BaseUnit.GRAM)).isEqualByComparingTo("30");
    }

    @Test
    void rejectsIncompatibleUnits() {
        assertThatThrownBy(() -> MeasurementUnit.toBase(BigDecimal.ONE, "l", BaseUnit.GRAM))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("INCOMPATIBLE_UNIT");
    }

    @Test
    void rejectsUnknownUnits() {
        assertThatThrownBy(() -> MeasurementUnit.toBase(BigDecimal.ONE, "cups", BaseUnit.GRAM))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("UNKNOWN_UNIT");
    }

    @Test
    void rejectsSubMilligramPrecision() {
        assertThatThrownBy(() -> MeasurementUnit.toBase(new BigDecimal("0.0001"), "g", BaseUnit.GRAM))
                .isInstanceOf(ApiException.class);
    }
}
