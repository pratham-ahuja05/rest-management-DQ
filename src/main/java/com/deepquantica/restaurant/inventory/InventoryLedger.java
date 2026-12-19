package com.deepquantica.restaurant.inventory;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the audit trail of stock changes. Always joins the caller's transaction,
 * so a failure here rolls back the stock change it describes (and vice versa).
 */
@Component
public class InventoryLedger {

    private final InventoryMovementRepository movementRepository;

    public InventoryLedger(InventoryMovementRepository movementRepository) {
        this.movementRepository = movementRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(InventoryMovement movement) {
        movementRepository.save(movement);
    }
}
