package com.deepquantica.restaurant.assistant;

import com.deepquantica.restaurant.assistant.action.ActionOutcome;
import com.deepquantica.restaurant.assistant.action.PendingActionService;
import com.deepquantica.restaurant.assistant.dto.AssistantResponse;
import com.deepquantica.restaurant.assistant.dto.ChatRequest;
import com.deepquantica.restaurant.common.ApiError;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/assistant")
@Tag(name = "AI assistant")
public class AssistantController {

    private final AssistantService assistantService;
    private final PendingActionService pendingActionService;

    public AssistantController(AssistantService assistantService, PendingActionService pendingActionService) {
        this.assistantService = assistantService;
        this.pendingActionService = pendingActionService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Ask the assistant. Returns INFORMATION, CLARIFICATION_REQUIRED, CONFIRMATION_REQUIRED "
            + "or CONTROLLED_ERROR (503 when the AI provider is unavailable)")
    public ResponseEntity<AssistantResponse> chat(@CurrentUser AuthenticatedUser user,
                                                  @Valid @RequestBody ChatRequest request) {
        AssistantResponse response = assistantService.chat(user, request);
        boolean providerDown = response.type() == AssistantResponse.ResponseType.CONTROLLED_ERROR
                && ("AI_PROVIDER_UNAVAILABLE".equals(response.errorCode())
                || "AI_NOT_CONFIGURED".equals(response.errorCode()));
        return ResponseEntity.status(providerDown ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.OK).body(response);
    }

    @PostMapping("/actions/{actionId}/confirm")
    @Operation(summary = "Execute a previewed action (only by the user who requested it). "
            + "409 if already executed, cancelled, expired, or if prices changed (a new action is returned)")
    public ResponseEntity<?> confirm(@CurrentUser AuthenticatedUser user, @PathVariable UUID actionId) {
        ActionOutcome outcome = pendingActionService.confirm(user, actionId);
        return switch (outcome.kind()) {
            case EXECUTED -> ResponseEntity.ok(Map.of(
                    "actionId", outcome.actionId(),
                    "status", "EXECUTED",
                    "result", outcome.result()));
            case EXPIRED -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of(outcome.code(), outcome.message()));
            case PRICE_CHANGED -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of(outcome.code(), outcome.message(),
                            Map.of("replacementAction", outcome.replacementAction())));
        };
    }
}
