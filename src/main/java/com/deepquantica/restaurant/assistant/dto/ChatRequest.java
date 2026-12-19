package com.deepquantica.restaurant.assistant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A user message plus optional recent conversation (text only) supplied by the client.
 * History is context for the model, never a source of facts: tools re-read everything from the database.
 */
public record ChatRequest(
        @NotBlank @Size(max = 1000) String message,
        @Size(max = 10) List<@Valid @NotNull Turn> history) {

    public record Turn(@NotNull Speaker role, @NotBlank @Size(max = 2000) String content) {
    }

    public enum Speaker {
        USER, ASSISTANT
    }
}
