package com.deepquantica.restaurant.order;

import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.inventory.InventoryMovementRepository;
import com.deepquantica.restaurant.inventory.MovementType;
import com.deepquantica.restaurant.inventory.dto.StockShortfall;
import com.deepquantica.restaurant.order.dto.CreateOrderRequest;
import com.deepquantica.restaurant.order.dto.OrderLineRequest;
import com.deepquantica.restaurant.order.dto.OrderResponse;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Acceptance scenarios for Module B, against a real PostgreSQL.
 * Paneer Butter Masala recipe (seed): paneer 200 g, butter 30 g, tomato puree 100 ml, fresh cream 30 ml.
 */
class OrderConcurrencyIT extends AbstractIntegrationTest {

    private static final String BLR = "BLR-01";

    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderIngredientConsumptionRepository consumptionRepository;
    @Autowired
    private InventoryMovementRepository movementRepository;

    private AuthenticatedUser waiter;
    private AuthenticatedUser manager;
    private Long paneerButterMasala;
    private Long butterRoti;

    @BeforeEach
    void setUp() {
        waiter = user("waiter.blr");
        manager = user("manager.blr");
        paneerButterMasala = menuItemId(BLR, "Paneer Butter Masala");
        butterRoti = menuItemId(BLR, "Butter Roti");
        setStock(BLR, "paneer", "10000");
        setStock(BLR, "butter", "10000");
        setStock(BLR, "tomato puree", "10000");
        setStock(BLR, "fresh cream", "10000");
        setStock(BLR, "wheat flour", "20000");
    }

    private OrderResponse createOrder(Long menuItemId, int quantity) {
        return orderService.create(waiter,
                new CreateOrderRequest(List.of(new OrderLineRequest(menuItemId, quantity))));
    }

    @Test
    void twentyConcurrentConfirmationsWithStockForFive_exactlyFiveSucceed() throws Exception {
        setStock(BLR, "paneer", "1000"); // 1000 g / 200 g = 5 portions
        List<Long> orderIds = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            orderIds.add(createOrder(paneerButterMasala, 1).id());
        }

        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger confirmed = new AtomicInteger();
        Map<String, AtomicInteger> failures = new ConcurrentHashMap<>();
        List<Future<?>> futures = new ArrayList<>();
        for (Long orderId : orderIds) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    orderService.confirm(waiter, orderId);
                    confirmed.incrementAndGet();
                } catch (ApiException e) {
                    failures.computeIfAbsent(e.getCode(), k -> new AtomicInteger()).incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown(); // release all 20 at once
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(confirmed.get()).isEqualTo(5);
        assertThat(failures).containsOnlyKeys("INSUFFICIENT_STOCK");
        assertThat(failures.get("INSUFFICIENT_STOCK").get()).isEqualTo(15);
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("0");
        assertThat(orderIds.stream().filter(id -> orderService.get(waiter, id).status() == OrderStatus.CONFIRMED))
                .hasSize(5);
    }

    @Test
    void sameOrderConfirmedConcurrently_inventoryDeductedOnce() throws Exception {
        Long orderId = createOrder(paneerButterMasala, 2).id();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger confirmed = new AtomicInteger();
        AtomicInteger alreadyConfirmed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    orderService.confirm(waiter, orderId);
                    confirmed.incrementAndGet();
                } catch (ApiException e) {
                    if ("ORDER_ALREADY_CONFIRMED".equals(e.getCode())) {
                        alreadyConfirmed.incrementAndGet();
                    }
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(confirmed.get()).isEqualTo(1);
        assertThat(alreadyConfirmed.get()).isEqualTo(9);
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("9600"); // 10000 - 2 x 200, once
        assertThat(movementRepository.countByOrderIdAndMovementType(orderId, MovementType.ORDER_DEDUCTION))
                .isEqualTo(4); // one movement per ingredient
    }

    @Test
    void confirmedOrderCancelledTwice_inventoryRestoredOnce() {
        Long orderId = createOrder(paneerButterMasala, 3).id();
        orderService.confirm(waiter, orderId);
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("9400");

        // The recipe changes after confirmation: restoration must still use the recorded consumption.
        jdbc.update("UPDATE recipe_ingredient SET quantity_per_portion = 999 WHERE menu_item_id = ? "
                + "AND ingredient_id = ?", paneerButterMasala, ingredientId("paneer"));
        try {
            orderService.cancel(manager, orderId);
            assertThat(stock(BLR, "paneer")).isEqualByComparingTo("10000");

            assertThatThrownBy(() -> orderService.cancel(manager, orderId))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo("ORDER_ALREADY_CANCELLED");
            assertThat(stock(BLR, "paneer")).isEqualByComparingTo("10000");
            assertThat(movementRepository.countByOrderIdAndMovementType(orderId, MovementType.ORDER_RESTORATION))
                    .isEqualTo(4);
        } finally {
            jdbc.update("UPDATE recipe_ingredient SET quantity_per_portion = 200 WHERE menu_item_id = ? "
                    + "AND ingredient_id = ?", paneerButterMasala, ingredientId("paneer"));
        }
    }

    @Test
    void cancellingCreatedOrderDoesNotTouchInventory() {
        Long orderId = createOrder(paneerButterMasala, 1).id();
        orderService.cancel(manager, orderId);

        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("10000");
        assertThat(movementRepository.findByOrderIdOrderByIdAsc(orderId)).isEmpty();
    }

    @Test
    void completedOrderCannotBeCancelledOrCompletedAgain() {
        Long orderId = createOrder(paneerButterMasala, 1).id();
        orderService.confirm(waiter, orderId);
        orderService.complete(manager, orderId);

        assertThatThrownBy(() -> orderService.cancel(manager, orderId))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_ORDER_STATE");
        assertThatThrownBy(() -> orderService.complete(manager, orderId))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_ORDER_STATE");
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("9800"); // completion deducts nothing more
    }

    @Test
    void sharedIngredientsAreAggregatedAndConfirmationIsAllOrNothing() {
        // 2 x PBM (30 g butter) + 4 x Butter Roti (10 g butter) = 100 g butter needed
        setStock(BLR, "butter", "90");
        Long orderId = orderService.create(waiter, new CreateOrderRequest(List.of(
                new OrderLineRequest(paneerButterMasala, 2),
                new OrderLineRequest(butterRoti, 4)))).id();

        assertThatThrownBy(() -> orderService.confirm(waiter, orderId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("INSUFFICIENT_STOCK");
                    @SuppressWarnings("unchecked")
                    List<StockShortfall> shortfalls = (List<StockShortfall>) e.getDetails();
                    assertThat(shortfalls).singleElement().satisfies(s -> {
                        assertThat(s.ingredientName()).isEqualTo("Butter");
                        assertThat(s.required()).isEqualByComparingTo("100");
                        assertThat(s.missing()).isEqualByComparingTo("10");
                    });
                });

        // Nothing was deducted, not even the ingredients that were sufficient.
        assertThat(stock(BLR, "butter")).isEqualByComparingTo("90");
        assertThat(stock(BLR, "paneer")).isEqualByComparingTo("10000");
        assertThat(stock(BLR, "wheat flour")).isEqualByComparingTo("20000");
        assertThat(orderService.get(waiter, orderId).status()).isEqualTo(OrderStatus.CREATED);
        assertThat(consumptionRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void orderTotalUsesServerSidePrices() {
        OrderResponse order = orderService.create(waiter, new CreateOrderRequest(List.of(
                new OrderLineRequest(paneerButterMasala, 2),
                new OrderLineRequest(butterRoti, 4))));
        assertThat(order.totalAmount()).isEqualByComparingTo("720.00"); // 2 x 280 + 4 x 40
    }
}
