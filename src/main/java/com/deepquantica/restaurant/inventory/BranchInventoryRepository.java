package com.deepquantica.restaurant.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BranchInventoryRepository extends JpaRepository<BranchInventory, Long> {

    @Query("select bi from BranchInventory bi join fetch bi.ingredient i where bi.branchId = :branchId order by i.name")
    List<BranchInventory> findAllForBranch(@Param("branchId") Long branchId);

    @Query("select bi from BranchInventory bi join fetch bi.ingredient "
            + "where bi.branchId = :branchId and bi.ingredient.id = :ingredientId")
    Optional<BranchInventory> findForBranch(@Param("branchId") Long branchId, @Param("ingredientId") Long ingredientId);

    /**
     * Row-locks the stock rows of the given ingredients in ONE branch.
     * ORDER BY ingredient_id makes every transaction acquire locks in the same order,
     * which prevents deadlocks between concurrent confirmations/cancellations/adjustments.
     */
    @Query(value = "SELECT * FROM branch_inventory WHERE branch_id = :branchId AND ingredient_id IN (:ingredientIds) "
            + "ORDER BY ingredient_id FOR UPDATE", nativeQuery = true)
    List<BranchInventory> lockForUpdate(@Param("branchId") Long branchId,
                                        @Param("ingredientIds") Collection<Long> ingredientIds);

    boolean existsByBranchIdAndIngredient_Id(Long branchId, Long ingredientId);
}
