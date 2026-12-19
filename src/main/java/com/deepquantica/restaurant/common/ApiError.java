package com.deepquantica.restaurant.common;

import java.time.Instant;

/** Uniform error body for every non-2xx response. */
public record ApiError(String code, String message, Instant timestamp, Object details) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Instant.now(), null);
    }

    public static ApiError of(String code, String message, Object details) {
        return new ApiError(code, message, Instant.now(), details);
    }
}
