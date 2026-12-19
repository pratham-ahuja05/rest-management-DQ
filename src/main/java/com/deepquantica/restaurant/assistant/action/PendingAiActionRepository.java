package com.deepquantica.restaurant.assistant.action;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PendingAiActionRepository extends JpaRepository<PendingAiAction, UUID> {

    /** Serializes concurrent confirmations of the same action. */
    @Query(value = "SELECT * FROM pending_ai_action WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<PendingAiAction> lockById(@Param("id") UUID id);
}
