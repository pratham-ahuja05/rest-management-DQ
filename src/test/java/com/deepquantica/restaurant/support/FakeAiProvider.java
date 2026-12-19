package com.deepquantica.restaurant.support;

import com.deepquantica.restaurant.assistant.provider.AiChatRequest;
import com.deepquantica.restaurant.assistant.provider.AiChatResponse;
import com.deepquantica.restaurant.assistant.provider.AiMessage;
import com.deepquantica.restaurant.assistant.provider.AiProvider;
import com.deepquantica.restaurant.assistant.provider.AiProviderException;
import com.deepquantica.restaurant.assistant.provider.AiToolCall;

import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * TEST ONLY. A scripted stand-in for the LLM, so tests can make the "model" emit exactly the
 * tool calls (including malicious ones) needed to exercise the backend guardrails deterministically.
 */
public class FakeAiProvider implements AiProvider {

    private final Deque<Function<AiChatRequest, AiChatResponse>> script = new ConcurrentLinkedDeque<>();
    private final List<AiChatRequest> requests = new CopyOnWriteArrayList<>();

    public void reset() {
        script.clear();
        requests.clear();
    }

    public FakeAiProvider thenCallTool(String toolName, String argumentsJson) {
        script.add(request -> new AiChatResponse(AiMessage.assistantToolCalls(null,
                List.of(new AiToolCall("call_" + UUID.randomUUID(), toolName, argumentsJson)))));
        return this;
    }

    public FakeAiProvider thenReply(String text) {
        script.add(request -> new AiChatResponse(AiMessage.assistant(text)));
        return this;
    }

    public FakeAiProvider thenFail() {
        script.add(request -> {
            throw new AiProviderException("Simulated provider outage", true);
        });
        return this;
    }

    public List<AiChatRequest> requests() {
        return requests;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public AiChatResponse chat(AiChatRequest request) {
        requests.add(request);
        Function<AiChatRequest, AiChatResponse> step = script.poll();
        return step == null ? new AiChatResponse(AiMessage.assistant("OK")) : step.apply(request);
    }
}
