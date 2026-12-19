package com.deepquantica.restaurant.menu;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    @Query("select distinct m from MenuItem m left join fetch m.recipe r left join fetch r.ingredient "
            + "where m.id = :id and m.branchId = :branchId")
    Optional<MenuItem> findInBranch(@Param("id") Long id, @Param("branchId") Long branchId);

    @Query("select distinct m from MenuItem m left join fetch m.recipe r left join fetch r.ingredient "
            + "where m.id in :ids and m.branchId = :branchId")
    List<MenuItem> findAllInBranch(@Param("ids") Collection<Long> ids, @Param("branchId") Long branchId);

    @Query("select distinct m from MenuItem m left join fetch m.recipe r left join fetch r.ingredient "
            + "where m.branchId = :branchId and m.active = true order by m.name")
    List<MenuItem> findActiveInBranch(@Param("branchId") Long branchId);

    boolean existsByBranchIdAndNormalizedName(Long branchId, String normalizedName);
}
