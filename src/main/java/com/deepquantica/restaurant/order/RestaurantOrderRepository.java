package com.deepquantica.restaurant.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RestaurantOrderRepository extends JpaRepository<RestaurantOrder, Long> {

    Optional<RestaurantOrder> findByIdAndBranchId(Long id, Long branchId);

    /**
     * Locks the order row (branch-scoped). Concurrent confirm/cancel/complete requests for the
     * same order queue here, and each re-reads the status after acquiring the lock.
     */
    @Query(value = "SELECT * FROM restaurant_order WHERE id = :id AND branch_id = :branchId FOR UPDATE",
            nativeQuery = true)
    Optional<RestaurantOrder> lockInBranch(@Param("id") Long id, @Param("branchId") Long branchId);

    Page<RestaurantOrder> findByBranchId(Long branchId, Pageable pageable);

    Page<RestaurantOrder> findByBranchIdAndStatus(Long branchId, OrderStatus status, Pageable pageable);
}
