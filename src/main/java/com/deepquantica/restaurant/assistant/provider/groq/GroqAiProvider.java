package com.deepquantica.restaurant.assistant.provider.groq;

import com.deepquantica.restaurant.assistant.AiProperties;
import com.deepquantica.restaurant.assistant.provider.AiChatRequest;
import com.deepquantica.restaurant.assistant.provider.AiChatResponse;
import com.deepquantica.restaurant.assistant.provider.AiMessage;
import com.deepquantica.restaurant.assistant.provider.AiProvider;
import com.deepquantica.restaurant.assistant.provider.AiProviderException;
import com.deepquantica.restaurant.assistant.provider.AiToolCall;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.ChatRequest;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.ChatResponse;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.FunctionCall;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.FunctionDefinition;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.Message;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.Tool;
import com.deepquantica.restaurant.assistant.provider.groq.GroqApiModels.ToolCall;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Locale;

/**
 * Groq implementation via its OpenAI-compatible Chat Completions endpoint (works with any
 * OpenAI-compatible base URL). Direct HTTP instead of a framework: the request/response mapping,
 * timeouts and retry policy are explicit and easy to reason about.
 */
@Component
public class GroqAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(GroqAiProvider.class);

    private final AiProperties properties;
    private final RestClient restClient;

    public GroqAiProvider(AiProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        RestClient.Builder configured = builder.baseUrl(properties.baseUrl()).requestFactory(factory);
        if (properties.hasApiKey()) {
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey());
        }
        this.restClient = configured.build();
    }

    @Override
    public boolean isConfigured() {
        return properties.hasApiKey();
    }

    @Override
    public AiChatResponse chat(AiChatRequest request) {
        if (!isConfigured()) {
            throw new AiProviderException("AI provider is not configured", false);
        }
        ChatRequest body = toWire(request);
        int attempts = 1 + properties.maxRetries();
        AiProviderException last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                ChatResponse response = restClient.post()
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(ChatResponse.class);
                return fromWire(response);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                // Never log the request (it may contain user data) or headers (API key).
                log.warn("AI provider returned HTTP {} (attempt {}/{})", status, attempt, attempts);
                last = new AiProviderException("AI provider returned HTTP " + status, retryable, e);
            } catch (ResourceAccessException e) {
                log.warn("AI provider unreachable or timed out (attempt {}/{})", attempt, attempts);
                last = new AiProviderException("AI provider unreachable or timed out", true, e);
            } catch (RestClientException e) {
                log.warn("AI provider response could not be processed: {}", e.getClass().getSimpleName());
                last = new AiProviderException("AI provider response could not be processed", false, e);
            }
            if (!last.isRetryable() || attempt == attempts) {
                break;
            }
            sleepBackoff(attempt);
        }
        throw last;
    }

    private ChatRequest toWire(AiChatRequest request) {
        List<Message> messages = request.messages().stream().map(GroqAiProvider::toWire).toList();
        List<Tool> tools = request.tools() == null || request.tools().isEmpty() ? null : request.tools().stream()
                .map(t -> new Tool("function", new FunctionDefinition(t.name(), t.description(), t.parameters())))
                .toList();
        return new ChatRequest(properties.model(), messages, tools, tools == null ? null : "auto", 0.1, 2048);
    }

    private static Message toWire(AiMessage m) {
        List<ToolCall> calls = m.hasToolCalls() ? m.toolCalls().stream()
                .map(c -> new ToolCall(c.id(), "function", new FunctionCall(c.name(), c.argumentsJson())))
                .toList() : null;
        return new Message(m.role().name().toLowerCase(Locale.ROOT), m.content(), calls, m.toolCallId());
    }

    private static AiChatResponse fromWire(ChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null) {
            throw new AiProviderException("AI provider returned an empty response", false);
        }
        Message message = response.choices().get(0).message();
        List<AiToolCall> calls = message.toolCalls() == null ? List.of() : message.toolCalls().stream()
                .filter(c -> c.function() != null)
                .map(c -> new AiToolCall(c.id(), c.function().name(), c.function().arguments()))
                .toList();
        return new AiChatResponse(calls.isEmpty()
                ? AiMessage.assistant(message.content())
                : AiMessage.assistantToolCalls(message.content(), calls));
    }

    private static void sleepBackoff(int attempt) {
        try {
            Thread.sleep(500L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiProviderException("Interrupted while waiting to retry", false, e);
        }
    }
}
