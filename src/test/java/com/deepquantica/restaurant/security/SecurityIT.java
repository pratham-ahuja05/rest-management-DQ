package com.deepquantica.restaurant.security;

import com.deepquantica.restaurant.order.OrderService;
import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.support.AbstractIntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Module A: authentication, role-based authorization, branch isolation, manipulated requests. */
class SecurityIT extends AbstractIntegrationTest {

    @Autowired
    private OrderService orderService;


    @Test
    void loginReturnsTokenAndRejectsWrongPassword() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"waiter.blr\",\"password\":\"Password@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.role").value("WAITER"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"waiter.blr\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void missingInvalidAndExpiredTokensGet401() throws Exception {
        mvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        mvc.perform(get("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));

        String expired = jwtService.generateToken(appUser("waiter.blr"), Instant.now().minus(Duration.ofHours(2)));
        mvc.perform(get("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void forgedTokenSignedWithAnotherKeyIsRejected() throws Exception {
        // Attacker claims to be a manager of another branch with a self-signed token.
        String forged = Jwts.builder()
                .issuer("restaurant-management")
                .subject(appUser("manager.del").getId().toString())
                .claim("role", "MANAGER")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor("attacker-controlled-secret-key-of-32-bytes!".getBytes(StandardCharsets.UTF_8)))
                .compact();
        mvc.perform(get("/api/v1/inventory").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }


    @Test
    void waiterCannotUseManagerEndpoints() throws Exception {
        String waiter = bearer("waiter.blr");
        mvc.perform(get("/api/v1/inventory").header(HttpHeaders.AUTHORIZATION, waiter))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/menu-items").header(HttpHeaders.AUTHORIZATION, waiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Free Food\",\"category\":\"MAIN\",\"price\":0}"))
                .andExpect(status().isForbidden());

        Long orderId = orderService.create(user("waiter.blr"), new CreateOrderRequest(
                List.of(new OrderLineRequest(menuItemId("BLR-01", "Butter Roti"), 1)))).id();
        mvc.perform(post("/api/v1/orders/" + orderId + "/cancel").header(HttpHeaders.AUTHORIZATION, waiter))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/orders/" + orderId + "/complete").header(HttpHeaders.AUTHORIZATION, waiter))
                .andExpect(status().isForbidden());
    }


    @Test
    void userCannotAccessAnotherBranchsResources() throws Exception {
        Long delhiOrder = orderService.create(user("waiter.del"), new CreateOrderRequest(
                List.of(new OrderLineRequest(menuItemId("DEL-01", "Butter Roti"), 1)))).id();
        String blrWaiter = bearer("waiter.blr");
        String blrManager = bearer("manager.blr");

        mvc.perform(get("/api/v1/orders/" + delhiOrder).header(HttpHeaders.AUTHORIZATION, blrWaiter))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(post("/api/v1/orders/" + delhiOrder + "/confirm").header(HttpHeaders.AUTHORIZATION, blrWaiter))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/orders/" + delhiOrder + "/cancel").header(HttpHeaders.AUTHORIZATION, blrManager))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/menu-items/" + menuItemId("DEL-01", "Dal Makhani"))
                        .header(HttpHeaders.AUTHORIZATION, blrWaiter))
                .andExpect(status().isForbidden());

        // Ordering a Delhi menu item from Bengaluru is refused too.
        mvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, blrWaiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + menuItemId("DEL-01", "Dal Makhani")
                                + ",\"quantity\":1}]}"))
                .andExpect(status().isForbidden());

        // The order list only contains the caller's branch.
        mvc.perform(get("/api/v1/orders?size=100").header(HttpHeaders.AUTHORIZATION, blrWaiter))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + delhiOrder + ")]").isEmpty());
    }

    @Test
    void unknownIdsReturn404() throws Exception {
        mvc.perform(get("/api/v1/orders/999999").header(HttpHeaders.AUTHORIZATION, bearer("waiter.blr")))
                .andExpect(status().isNotFound());
    }


    @Test
    void smuggledBranchIdOrPriceFieldsAreRejected() throws Exception {
        Long roti = menuItemId("BLR-01", "Butter Roti");
        String waiter = bearer("waiter.blr");

        mvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, waiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchId\":" + branchId("DEL-01") + ",\"items\":[{\"menuItemId\":" + roti
                                + ",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, waiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + roti + ",\"quantity\":1,\"unitPrice\":0.01}]}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, waiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + roti + ",\"quantity\":-3}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // A valid request is priced by the server.
        mvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, waiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + roti + ",\"quantity\":3}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(120.0))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void managerCannotDriveStockNegative() throws Exception {
        setStock("BLR-01", "cumin seeds", "100");
        mvc.perform(post("/api/v1/inventory/" + ingredientId("cumin seeds") + "/adjustments")
                        .header(HttpHeaders.AUTHORIZATION, bearer("manager.blr"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":-0.2,\"unit\":\"kg\",\"reason\":\"waste\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        mvc.perform(post("/api/v1/inventory/" + ingredientId("cumin seeds") + "/adjustments")
                        .header(HttpHeaders.AUTHORIZATION, bearer("manager.blr"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0.5,\"unit\":\"kg\",\"reason\":\"delivery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(600.0));
    }
}
