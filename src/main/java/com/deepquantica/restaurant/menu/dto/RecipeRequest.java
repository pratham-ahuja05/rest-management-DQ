package com.deepquantica.restaurant.menu.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RecipeRequest(@NotEmpty @Size(max = 30) List<@Valid RecipeLineRequest> ingredients) {
}
