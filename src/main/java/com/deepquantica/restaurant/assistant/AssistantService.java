package com.deepquantica.restaurant.assistant;

import com.deepquantica.restaurant.assistant.action.PendingActionDraft;
import com.deepquantica.restaurant.assistant.action.PendingActionService;
import com.deepquantica.restaurant.assistant.action.PendingActionView;
import com.deepquantica.restaurant.assistant.dto.AssistantResponse;
import com.deepquantica.restaurant.assistant.dto.AssistantResponse.ResponseType;
import com.deepquantica.restaurant.assistant.dto.ChatRequest;
import com.deepquantica.restaurant.assistant.provider.AiChatRequest;
import com.deepquantica.restaurant.assistant.provider.AiMessage;
import com.deepquantica.restaurant.assistant.provider.AiProvider;
import com.deepquantica.restaurant.assistant.provider.AiProviderException;
import com.deepquantica.restaurant.assistant.provider.AiToolCall;
import com.deepquantica.restaurant.assistant.provider.AiToolDefinition;
import com.deepquantica.restaurant.assistant.tool.AskClarificationTool;
import com.deepquantica.restaurant.assistant.tool.ToolRegistry;
import com.deepquantica.restaurant.assistant.tool.ToolResult;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool-calling loop: send the conversation + allowed tools to the model, run the tool calls it asks for,
 * send the results back, repeat until it answers in text (max N rounds).
 * Not @Transactional on purpose: no DB lock is held while waiting for the LLM.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final int MAX_TOOL_CALLS_PER_ROUND = 5;

    private final AiProvider provider;
    private final ToolRegistry toolRegistry;
    private final PendingActionService pendingActionService;
    private final SystemPromptFactory systemPromptFactory;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    public AssistantService(AiProvider provider, ToolRegistry toolRegistry, PendingActionService pendingActionService,
                            SystemPromptFactory systemPromptFactory, AiProperties properties,
                            ObjectMapper objectMapper) {
        this.provider = provider;
        this.toolRegistry = toolRegistry;
        this.pendingActionService = pendingActionService;
        this.systemPromptFactory = systemPromptFactory;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public AssistantResponse chat(AuthenticatedUser user, ChatRequest request) {
        if (!provider.isConfigured()) {
            return AssistantResponse.controlledError("AI_NOT_CONFIGURED", "The AI assistant is not configured.");
        }

        List<AiMessage> messages = new ArrayList<>();
        messages.add(AiMessage.system(systemPromptFactory.build(user)));
        if (request.history() != null) {
            for (ChatRequest.Turn turn : request.history()) {
                messages.add(turn.role() == ChatRequest.Speaker.USER
                        ? AiMessage.user(turn.content()) : AiMessage.assistant(turn.content()));
            }
        }
        messages.add(AiMessage.user(request.message()));
        List<AiToolDefinition> tools = toolRegistry.definitionsFor(user.role());

        Outcome outcome = new Outcome();
        try {
            runLoop(user, messages, tools, outcome);
        } catch (AiProviderException e) {
            log.warn("AI provider failed: {}", e.getMessage());
            if (outcome.draft == null) {
                // nothing was written: tools only read, and no pending action exists yet
                return AssistantResponse.controlledError("AI_PROVIDER_UNAVAILABLE",
                        "The AI assistant is temporarily unavailable. Please try again or use the normal APIs.");
            }
            // a preview was already built by the backend, we can still return it
        }
        return buildResponse(user, outcome);
    }

    private void runLoop(AuthenticatedUser user, List<AiMessage> messages, List<AiToolDefinition> tools,
                         Outcome outcome) {
        for (int round = 0; round < properties.maxToolIterations(); round++) {
            AiMessage reply = provider.chat(new AiChatRequest(messages, tools)).message();
            if (!reply.hasToolCalls()) {
                outcome.text = reply.content();
                return;
            }
            messages.add(reply);
            int calls = 0;
            for (AiToolCall call : reply.toolCalls()) {
                ToolResult result = calls++ < MAX_TOOL_CALLS_PER_ROUND
                        ? toolRegistry.execute(user, call)
                        : ToolResult.error("TOO_MANY_TOOL_CALLS", "Too many tool calls");
                outcome.add(call.name(), result);
                messages.add(AiMessage.toolResult(call.id(), toJsonForModel(result)));
            }
            if (outcome.modelAskedQuestion) {
                return;
            }
        }
        log.info("Tool round limit reached");
    }

    // The backend decides the response type from the tool results, not from the model's text
    private AssistantResponse buildResponse(AuthenticatedUser user, Outcome outcome) {
        if (outcome.draft != null) {
            PendingActionView action = pendingActionService.create(user, outcome.draft);
            String message = outcome.text != null ? outcome.text : outcome.draft.summary();
            return new AssistantResponse(ResponseType.CONFIRMATION_REQUIRED, message, outcome.draft.preview(),
                    null, action, null);
        }
        if (outcome.clarification != null) {
            String message = outcome.modelAskedQuestion || outcome.text == null
                    ? outcome.clarification.question() : outcome.text;
            return new AssistantResponse(ResponseType.CLARIFICATION_REQUIRED, message, null,
                    outcome.clarification, null, null);
        }
        Object data = outcome.toolData.isEmpty() ? null : outcome.toolData;
        if (outcome.text == null) {
            return new AssistantResponse(ResponseType.CONTROLLED_ERROR,
                    "I could not complete this request, please rephrase it.", data, null, null, "AI_ITERATION_LIMIT");
        }
        return new AssistantResponse(ResponseType.INFORMATION, outcome.text, data, null, null, null);
    }

    // what the model gets back from a tool (never the internal action payload)
    private String toJsonForModel(ToolResult result) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("outcome", result.outcome());
        switch (result.outcome()) {
            case DATA -> view.put("data", result.data());
            case CLARIFICATION -> view.put("clarification", result.clarification());
            case CONFIRMATION -> {
                view.put("preview", result.draft().preview());
                view.put("note", "Nothing saved yet. The user has to confirm this in the app.");
            }
            case ERROR -> {
                view.put("errorCode", result.errorCode());
                view.put("message", result.errorMessage());
            }
        }
        try {
            return objectMapper.writeValueAsString(view);
        } catch (JsonProcessingException e) {
            return "{\"outcome\":\"ERROR\"}";
        }
    }

    private static class Outcome {
        final List<Object> toolData = new ArrayList<>();
        ToolResult.Clarification clarification;
        PendingActionDraft draft;
        boolean modelAskedQuestion;
        String text;

        void add(String toolName, ToolResult result) {
            switch (result.outcome()) {
                case DATA -> toolData.add(Map.of("tool", toolName, "result", result.data()));
                case CLARIFICATION -> {
                    boolean fromModel = AskClarificationTool.NAME.equals(toolName);
                    if (clarification == null || !fromModel) { // keep the one with real options from the DB
                        clarification = result.clarification();
                    }
                    modelAskedQuestion |= fromModel;
                }
                case CONFIRMATION -> draft = result.draft(); // latest preview wins
                case ERROR -> toolData.add(Map.of("tool", toolName, "error", result.errorCode()));
            }
        }
    }
}
