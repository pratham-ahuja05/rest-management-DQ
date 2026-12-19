package com.deepquantica.restaurant.assistant.tool;

/** The model produced arguments that are not valid JSON, have unknown fields, or fail validation. */
public class ToolArgumentException extends RuntimeException {

    public ToolArgumentException(String message) {
        super(message);
    }
}
