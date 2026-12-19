package com.deepquantica.restaurant.assistant.action;

import com.deepquantica.restaurant.user.Role;

import java.util.Set;

/** Write operations the assistant can propose. Each is re-authorized when confirmed. */
public enum ActionType {
    CREATE_ORDER(Set.of(Role.MANAGER, Role.WAITER)),
    ADD_INVENTORY(Set.of(Role.MANAGER));

    private final Set<Role> allowedRoles;

    ActionType(Set<Role> allowedRoles) {
        this.allowedRoles = allowedRoles;
    }

    public boolean isAllowedFor(Role role) {
        return allowedRoles.contains(role);
    }
}
