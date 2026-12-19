package com.deepquantica.restaurant.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class NameMatcherTest {

    private final List<String> menu = List.of("Paneer Butter Masala", "Butter Roti", "Butter Chicken", "Jeera Rice");

    @Test
    void exactMatchIgnoresCaseWhitespaceAndSimplePlural() {
        assertThat(NameMatcher.match("  paneer   butter masala ", menu, Function.identity()).exact())
                .isEqualTo("Paneer Butter Masala");
        assertThat(NameMatcher.match("Butter Rotis", menu, Function.identity()).exact()).isEqualTo("Butter Roti");
    }

    @Test
    void hallucinatedItemNeverResolves() {
        NameMatcher.Match<String> match = NameMatcher.match("Margherita Pizza", menu, Function.identity());
        assertThat(match.isExact()).isFalse();
        assertThat(match.candidates()).isEmpty();
    }

    @Test
    void partialNameReturnsCandidatesInsteadOfGuessing() {
        NameMatcher.Match<String> match = NameMatcher.match("butter", menu, Function.identity());
        assertThat(match.isExact()).isFalse();
        assertThat(match.candidates()).contains("Butter Roti", "Butter Chicken", "Paneer Butter Masala");
    }
}
