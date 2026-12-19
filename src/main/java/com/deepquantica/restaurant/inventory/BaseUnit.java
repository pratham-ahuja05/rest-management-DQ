package com.deepquantica.restaurant.inventory;

/** Unit in which an ingredient's stock and recipe quantities are stored. */
public enum BaseUnit {
    GRAM("g"),
    MILLILITRE("ml"),
    PIECE("pc");

    private final String symbol;

    BaseUnit(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }
}
