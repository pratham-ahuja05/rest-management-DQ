package com.deepquantica.restaurant.auth.dto;

import com.deepquantica.restaurant.user.Role;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String username,
        Role role,
        Long branchId) {
}
