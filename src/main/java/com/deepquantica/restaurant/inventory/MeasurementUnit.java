package com.deepquantica.restaurant.inventory;

import com.deepquantica.restaurant.common.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/** Units accepted on input. Each converts to exactly one {@link BaseUnit}. */
public enum MeasurementUnit {
    GRAM(BaseUnit.GRAM, BigDecimal.ONE),
    KILOGRAM(BaseUnit.GRAM, BigDecimal.valueOf(1000)),
    MILLILITRE(BaseUnit.MILLILITRE, BigDecimal.ONE),
    LITRE(BaseUnit.MILLILITRE, BigDecimal.valueOf(1000)),
    PIECE(BaseUnit.PIECE, BigDecimal.ONE);

    private static final Map<String, MeasurementUnit> ALIASES = Map.ofEntries(
            Map.entry("g", GRAM), Map.entry("gm", GRAM), Map.entry("gms", GRAM), Map.entry("gram", GRAM),
            Map.entry("grams", GRAM), Map.entry("gramme", GRAM), Map.entry("grammes", GRAM),
            Map.entry("kg", KILOGRAM), Map.entry("kgs", KILOGRAM), Map.entry("kilo", KILOGRAM),
            Map.entry("kilos", KILOGRAM), Map.entry("kilogram", KILOGRAM), Map.entry("kilograms", KILOGRAM),
            Map.entry("ml", MILLILITRE), Map.entry("millilitre", MILLILITRE), Map.entry("millilitres", MILLILITRE),
            Map.entry("milliliter", MILLILITRE), Map.entry("milliliters", MILLILITRE),
            Map.entry("l", LITRE), Map.entry("ltr", LITRE), Map.entry("litre", LITRE), Map.entry("litres", LITRE),
            Map.entry("liter", LITRE), Map.entry("liters", LITRE),
            Map.entry("pc", PIECE), Map.entry("pcs", PIECE), Map.entry("piece", PIECE), Map.entry("pieces", PIECE),
            Map.entry("unit", PIECE), Map.entry("units", PIECE), Map.entry("count", PIECE), Map.entry("nos", PIECE));

    private final BaseUnit baseUnit;
    private final BigDecimal factor;

    MeasurementUnit(BaseUnit baseUnit, BigDecimal factor) {
        this.baseUnit = baseUnit;
        this.factor = factor;
    }

    public static MeasurementUnit parse(String text) {
        MeasurementUnit unit = text == null ? null : ALIASES.get(text.trim().toLowerCase(Locale.ROOT));
        if (unit == null) {
            throw ApiException.badRequest("UNKNOWN_UNIT",
                    "Unknown unit '" + text + "'. Use g, kg, ml, l or pc");
        }
        return unit;
    }

    /**
     * Converts a quantity to the ingredient's base unit, rejecting incompatible units (e.g. kg for a liquid).
     * A null/blank unit means the quantity is already in the base unit.
     */
    public static BigDecimal toBase(BigDecimal quantity, String unitText, BaseUnit target) {
        if (unitText == null || unitText.isBlank()) {
            return quantity.setScale(3, RoundingMode.UNNECESSARY);
        }
        MeasurementUnit unit = parse(unitText);
        if (unit.baseUnit != target) {
            throw ApiException.badRequest("INCOMPATIBLE_UNIT",
                    "Unit '" + unitText + "' cannot be converted to " + target.name().toLowerCase(Locale.ROOT));
        }
        try {
            return quantity.multiply(unit.factor).setScale(3, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Quantity has too many decimal places");
        }
    }

    public BaseUnit baseUnit() {
        return baseUnit;
    }
}
