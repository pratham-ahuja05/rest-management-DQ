package com.deepquantica.restaurant.order;

import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an order (status CREATED). Prices are taken from the menu, never from the request")
    public OrderResponse create(@CurrentUser AuthenticatedUser user, @Valid @RequestBody CreateOrderRequest request) {
        return orderService.create(user, request);
    }

    @GetMapping
    public Page<OrderResponse> list(@CurrentUser AuthenticatedUser user,
                                    @RequestParam(required = false) OrderStatus status,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return orderService.list(user, status, page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return orderService.get(user, id);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm and deduct ingredients. 409 INSUFFICIENT_STOCK or ORDER_ALREADY_CONFIRMED")
    public OrderResponse confirm(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return orderService.confirm(user, id);
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Manager: mark a confirmed order completed")
    public OrderResponse complete(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return orderService.complete(user, id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Manager: cancel; restores stock exactly once if the order was confirmed")
    public OrderResponse cancel(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return orderService.cancel(user, id);
    }
}
