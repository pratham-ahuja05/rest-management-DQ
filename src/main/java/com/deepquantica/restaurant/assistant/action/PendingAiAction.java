package com.deepquantica.restaurant.assistant.action;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/** A write proposed by the assistant, waiting for explicit confirmation by the same user. */
@Entity
@Table(name = "pending_ai_action")
public class PendingAiAction implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, updatable = false, length = 32)
    private ActionType actionType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false, columnDefinition = "jsonb")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ActionStatus status;

    @Column(name = "status_reason", length = 64)
    private String statusReason;

    @Column(name = "result_resource_id")
    private Long resultResourceId;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PendingAiAction() {
    }

    public PendingAiAction(Long userId, Long branchId, ActionType actionType, JsonNode payload, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.branchId = branchId;
        this.actionType = actionType;
        this.payload = payload;
        this.status = ActionStatus.PENDING;
        this.expiresAt = expiresAt;
    }

    public boolean isExpiredAt(Instant now) {
        return now.isAfter(expiresAt);
    }

    public void markExecuted(Long resultResourceId) {
        this.status = ActionStatus.EXECUTED;
        this.executedAt = Instant.now();
        this.resultResourceId = resultResourceId;
    }

    public void markExpired() {
        this.status = ActionStatus.EXPIRED;
        this.statusReason = "EXPIRED";
    }

    public void markCancelled(String reason) {
        this.status = ActionStatus.CANCELLED;
        this.statusReason = reason;
    }

    @Override
    public UUID getId() {
        return id;
    }

    /** Ids are assigned in Java, so tell Spring Data when the entity is new (persist, not merge). */
    @Override
    public boolean isNew() {
        return createdAt == null;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getBranchId() {
        return branchId;
    }

    public ActionType getActionType() {
        return actionType;
    }

    public JsonNode getPayload() {
        return payload;
    }

    public ActionStatus getStatus() {
        return status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public Long getResultResourceId() {
        return resultResourceId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
