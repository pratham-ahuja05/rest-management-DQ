package com.deepquantica.restaurant.common;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Matches a name typed by a user (or produced by the LLM) against real DB records.
 * Only an exact match (ignoring case, extra spaces and a trailing "s") is accepted.
 * Anything else returns a few candidates so we can ask the user instead of guessing.
 */
public final class NameMatcher {

    private NameMatcher() {
    }

    public record Match<T>(T exact, List<T> candidates) {
        public boolean isExact() {
            return exact != null;
        }
    }

    public static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static <T> Match<T> match(String query, Collection<T> records, Function<T, String> nameOf) {
        String q = normalize(query);
        if (q.isEmpty()) {
            return new Match<>(null, List.of());
        }
        String singular = q.endsWith("s") ? q.substring(0, q.length() - 1) : q;
        for (T record : records) {
            String name = normalize(nameOf.apply(record));
            if (name.equals(q) || name.equals(singular)) {
                return new Match<>(record, List.of());
            }
        }
        List<T> candidates = records.stream()
                .filter(r -> sharesWord(normalize(nameOf.apply(r)), q))
                .limit(5)
                .toList();
        return new Match<>(null, candidates);
    }

    private static boolean sharesWord(String name, String query) {
        List<String> words = Arrays.asList(name.split(" "));
        return name.contains(query) || Arrays.stream(query.split(" "))
                .anyMatch(w -> w.length() >= 4 && (words.contains(w) || words.contains(w.replaceAll("s$", ""))));
    }
}
