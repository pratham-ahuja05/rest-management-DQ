package com.deepquantica.restaurant.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {

    List<InventoryMovement> findByOrderIdOrderByIdAsc(Long orderId);

    long countByOrderIdAndMovementType(Long orderId, MovementType movementType);
}
