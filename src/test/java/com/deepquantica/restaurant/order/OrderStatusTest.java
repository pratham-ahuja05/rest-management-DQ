package com.deepquantica.restaurant.order;

import org.junit.jupiter.api.Test;

import static com.deepquantica.restaurant.order.OrderStatus.CANCELLED;
import static com.deepquantica.restaurant.order.OrderStatus.COMPLETED;
import static com.deepquantica.restaurant.order.OrderStatus.CONFIRMED;
import static com.deepquantica.restaurant.order.OrderStatus.CREATED;
import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusTest {

    @Test
    void allowsOnlyTheDocumentedLifecycle() {
        assertThat(CREATED.canTransitionTo(CONFIRMED)).isTrue();
        assertThat(CREATED.canTransitionTo(CANCELLED)).isTrue();
        assertThat(CONFIRMED.canTransitionTo(COMPLETED)).isTrue();
        assertThat(CONFIRMED.canTransitionTo(CANCELLED)).isTrue();

        assertThat(CREATED.canTransitionTo(COMPLETED)).isFalse();
        assertThat(CONFIRMED.canTransitionTo(CONFIRMED)).isFalse();
        assertThat(COMPLETED.canTransitionTo(CANCELLED)).isFalse();
        assertThat(CANCELLED.canTransitionTo(CANCELLED)).isFalse();
        assertThat(CANCELLED.canTransitionTo(CONFIRMED)).isFalse();
    }
}
