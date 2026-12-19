package com.deepquantica.restaurant.order;

import com.deepquantica.restaurant.inventory.InventoryLedger;
import com.deepquantica.restaurant.inventory.InventoryMovement;
import com.deepquantica.restaurant.inventory.InventoryMovementRepository;
import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Scenario: failure in the middle of inventory deduction -> every change is rolled back. */
@Import(OrderRollbackIT.FailureInjection.class)
class OrderRollbackIT extends AbstractIntegrationTest {

    private static final String BLR = "BLR-01";

    /**
     * Ledger that can be told to fail after N successful writes.
     * Controlled through methods (not fields) because the bean is a transactional proxy.
     */
    public static class FailingLedger extends InventoryLedger {
        private final AtomicInteger writesBeforeFailure = new AtomicInteger(-1);

        public FailingLedger(InventoryMovementRepository repository) {
            super(repository);
        }

        public void failAfter(int successfulWrites) {
            writesBeforeFailure.set(successfulWrites);
        }

        public void disarm() {
            writesBeforeFailure.set(-1);
        }

        @Override
        public void record(InventoryMovement movement) {
            if (writesBeforeFailure.getAndDecrement() == 0) {
                throw new IllegalStateException("Simulated failure during inventory deduction");
            }
            super.record(movement);
        }
    }

    @TestConfiguration
    static class FailureInjection {
        @Bean
        @Primary
        FailingLedger failingLedger(InventoryMovementRepository repository) {
            return new FailingLedger(repository);
        }
    }

    @Autowired
    private OrderService orderService;
    @Autowired
    private FailingLedger ledger;
    @Autowired
    private OrderIngredientConsumptionRepository consumptionRepository;
    @Autowired
    private InventoryMovementRepository movementRepository;

    @AfterEach
    void disarm() {
        ledger.disarm();
    }

    @Test
    void failureDuringDeductionRollsBackEverything() {
        setStock(BLR, "paneer", "5000");
        setStock(BLR, "butter", "5000");
        setStock(BLR, "tomato puree", "5000");
        setStock(BLR, "fresh cream", "5000");
        AuthenticatedUser waiter = user("waiter.blr");
        Long orderId = orderService.create(waiter, new CreateOrderRequest(List.of(
                new OrderLineRequest(menuItemId(BLR, "Paneer Butter Masala"), 2)))).id();

        ledger.failAfter(2); // two ingredients deducted and recorded, then failure

        assertThatThrownBy(() -> orderService.confirm(waiter, orderId))
                .hasMessageContaining("Simulated failure");

        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("5000");
        assertThat(stock(BLR, "butter")).isEqualByComparingTo("5000");
        assertThat(stock(BLR, "tomato puree")).isEqualByComparingTo("5000");
        assertThat(stock(BLR, "fresh cream")).isEqualByComparingTo("5000");
        assertThat(movementRepository.findByOrderIdOrderByIdAsc(orderId)).isEmpty();
        assertThat(consumptionRepository.findByOrderId(orderId)).isEmpty();
        assertThat(orderService.get(waiter, orderId).status()).isEqualTo(OrderStatus.CREATED);

        // After the failure is gone the same order confirms normally (deducted exactly once).
        ledger.disarm();
        orderService.confirm(waiter, orderId);
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("4600");
    }
}
