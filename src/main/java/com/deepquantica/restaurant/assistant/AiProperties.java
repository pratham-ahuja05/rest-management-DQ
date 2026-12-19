package com.deepquantica.restaurant.assistant;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

// apiKey can be empty: the app still starts, only the assistant endpoint returns an error
@Validated
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        String apiKey,
        @NotBlank String baseUrl,
        @NotBlank String model,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout,
        @Min(1) @Max(10) int maxToolIterations,
        @Min(0) @Max(3) int maxRetries,
        @NotNull Duration pendingActionTtl) {

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
