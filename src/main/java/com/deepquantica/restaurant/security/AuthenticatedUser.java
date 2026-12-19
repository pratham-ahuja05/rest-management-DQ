package com.deepquantica.restaurant.security;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.user.AppUser;
import com.deepquantica.restaurant.user.Role;

import java.util.Arrays;

/**
 * The trusted identity of the caller, built from the persisted user row on every request.
 * Branch and role come from the database, never from request bodies, URLs or AI output.
 * Services receive this explicitly and enforce role checks themselves (defence in depth).
 */
public record AuthenticatedUser(Long userId, String username, Long branchId, Role role) {

    public static AuthenticatedUser from(AppUser user) {
        return new AuthenticatedUser(user.getId(), user.getUsername(), user.getBranchId(), user.getRole());
    }

    public void requireRole(Role... allowed) {
        if (Arrays.stream(allowed).noneMatch(r -> r == role)) {
            throw ApiException.forbidden("This operation is not permitted for role " + role);
        }
    }

    public boolean hasRole(Role r) {
        return role == r;
    }
}
