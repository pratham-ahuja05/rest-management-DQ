package com.deepquantica.restaurant.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderIngredientConsumptionRepository extends JpaRepository<OrderIngredientConsumption, Long> {

    List<OrderIngredientConsumption> findByOrderId(Long orderId);
}
