package com.deepquantica.restaurant.assistant.provider;

/** The AI provider could not produce a response (timeout, network, rate limit, bad credentials, ...). */
public class AiProviderException extends RuntimeException {

    private final boolean retryable;

    public AiProviderException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public AiProviderException(String message, boolean retryable) {
        this(message, retryable, null);
    }

    public boolean isRetryable() {
        return retryable;
    }
}
