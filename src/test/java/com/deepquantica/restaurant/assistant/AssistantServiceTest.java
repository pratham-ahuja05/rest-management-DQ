package com.deepquantica.restaurant.assistant;

import com.deepquantica.restaurant.assistant.action.PendingActionService;
import com.deepquantica.restaurant.assistant.dto.AssistantResponse;
import com.deepquantica.restaurant.assistant.dto.AssistantResponse.ResponseType;
import com.deepquantica.restaurant.assistant.dto.ChatRequest;
import com.deepquantica.restaurant.assistant.provider.AiChatResponse;
import com.deepquantica.restaurant.assistant.provider.AiMessage;
import com.deepquantica.restaurant.assistant.provider.AiProvider;
import com.deepquantica.restaurant.assistant.provider.AiProviderException;
import com.deepquantica.restaurant.assistant.provider.AiToolCall;
import com.deepquantica.restaurant.assistant.tool.ToolRegistry;
import com.deepquantica.restaurant.assistant.tool.ToolResult;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssistantServiceTest {

    @Mock
    private AiProvider provider;
    @Mock
    private ToolRegistry toolRegistry;
    @Mock
    private PendingActionService pendingActionService;
    @Mock
    private SystemPromptFactory systemPromptFactory;

    private AssistantService service;
    private final AuthenticatedUser waiter = new AuthenticatedUser(2L, "waiter.blr", 1L, Role.WAITER);

    @BeforeEach
    void setUp() {
        AiProperties properties = new AiProperties("key", "http://localhost", "model", Duration.ofSeconds(1),
                Duration.ofSeconds(1), 3, 0, Duration.ofMinutes(10));
        service = new AssistantService(provider, toolRegistry, pendingActionService, systemPromptFactory,
                properties, new ObjectMapper());
    }

    @Test
    void providerFailureGivesControlledErrorAndWritesNothing() {
        when(provider.isConfigured()).thenReturn(true);
        when(provider.chat(any())).thenThrow(new AiProviderException("timeout", true));

        AssistantResponse response = service.chat(waiter, new ChatRequest("2 paneer butter masala", null));

        assertThat(response.type()).isEqualTo(ResponseType.CONTROLLED_ERROR);
        assertThat(response.errorCode()).isEqualTo("AI_PROVIDER_UNAVAILABLE");
        verifyNoInteractions(pendingActionService);
    }

    @Test
    void missingConfigurationNeverCallsTheProvider() {
        when(provider.isConfigured()).thenReturn(false);

        AssistantResponse response = service.chat(waiter, new ChatRequest("hello", null));

        assertThat(response.errorCode()).isEqualTo("AI_NOT_CONFIGURED");
        verify(provider, never()).chat(any());
    }

    @Test
    void toolLoopIsBoundedByMaxIterations() {
        when(provider.isConfigured()).thenReturn(true);
        AiMessage endlessToolCalls = AiMessage.assistantToolCalls(null,
                List.of(new AiToolCall("c1", "list_menu", "{}")));
        when(provider.chat(any())).thenReturn(new AiChatResponse(endlessToolCalls));
        when(toolRegistry.execute(eq(waiter), any())).thenReturn(ToolResult.data("menu"));

        AssistantResponse response = service.chat(waiter, new ChatRequest("loop forever", null));

        verify(provider, times(3)).chat(any());
        assertThat(response.type()).isEqualTo(ResponseType.CONTROLLED_ERROR);
        assertThat(response.errorCode()).isEqualTo("AI_ITERATION_LIMIT");
    }
}
