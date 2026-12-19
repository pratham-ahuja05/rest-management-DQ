package com.deepquantica.restaurant.menu;

import com.deepquantica.restaurant.menu.dto.AvailabilityRequest;
import com.deepquantica.restaurant.menu.dto.MenuItemRequest;
import com.deepquantica.restaurant.menu.dto.MenuItemResponse;
import com.deepquantica.restaurant.menu.dto.RecipeRequest;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/menu-items")
@Tag(name = "Menu")
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping
    public List<MenuItemResponse> list(@CurrentUser AuthenticatedUser user) {
        return menuService.list(user);
    }

    @GetMapping("/{id}")
    public MenuItemResponse get(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return menuService.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MenuItemResponse create(@CurrentUser AuthenticatedUser user, @Valid @RequestBody MenuItemRequest request) {
        return menuService.create(user, request);
    }

    @PutMapping("/{id}")
    public MenuItemResponse update(@CurrentUser AuthenticatedUser user, @PathVariable Long id,
                                   @Valid @RequestBody MenuItemRequest request) {
        return menuService.update(user, id, request);
    }

    @PatchMapping("/{id}/availability")
    public MenuItemResponse setAvailability(@CurrentUser AuthenticatedUser user, @PathVariable Long id,
                                            @Valid @RequestBody AvailabilityRequest request) {
        return menuService.setAvailability(user, id, request.available());
    }

    @PutMapping("/{id}/recipe")
    public MenuItemResponse replaceRecipe(@CurrentUser AuthenticatedUser user, @PathVariable Long id,
                                          @Valid @RequestBody RecipeRequest request) {
        return menuService.replaceRecipe(user, id, request.ingredients());
    }

    // soft delete, old orders still reference the item
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        menuService.deactivate(user, id);
    }
}
