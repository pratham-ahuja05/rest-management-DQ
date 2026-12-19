package com.deepquantica.restaurant.assistant.provider;

/**
 * Provider-neutral LLM port. The assistant depends only on this interface, so replacing Groq
 * with another vendor means adding one implementation; tools, guardrails and pending actions are unchanged.
 */
public interface AiProvider {

    /** false when no API key is configured; the assistant then returns a controlled error. */
    boolean isConfigured();

    /**
     * One chat-completion round trip (may return tool calls).
     *
     * @throws AiProviderException on timeouts, network errors, rate limits or provider errors
     */
    AiChatResponse chat(AiChatRequest request);
}
