package com.deepquantica.restaurant.assistant.tool;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Converts untrusted LLM tool arguments into typed, validated records.
 * Unknown fields (e.g. "branchId", "price", "userId") are rejected outright.
 */
@Component
public class ToolArgumentParser {

    private final ObjectMapper strictMapper;
    private final Validator validator;

    public ToolArgumentParser(ObjectMapper objectMapper, Validator validator) {
        this.strictMapper = objectMapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
                .configure(DeserializationFeature.ACCEPT_FLOAT_AS_INT, false)
                .configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, true)
                .configure(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, true);
        this.validator = validator;
    }

    public JsonNode readTree(String json) {
        if (json == null || json.isBlank()) {
            return strictMapper.createObjectNode();
        }
        if (json.length() > 8_000) {
            throw new ToolArgumentException("Arguments are too large");
        }
        try {
            JsonNode node = strictMapper.readTree(json);
            if (node == null || !node.isObject()) {
                throw new ToolArgumentException("Arguments must be a JSON object");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new ToolArgumentException("Arguments are not valid JSON");
        }
    }

    public <T> T parse(JsonNode arguments, Class<T> type) {
        T value;
        try {
            value = strictMapper.treeToValue(arguments, type);
        } catch (UnrecognizedPropertyException e) {
            throw new ToolArgumentException("Unsupported argument '" + e.getPropertyName() + "'");
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new ToolArgumentException("Arguments have the wrong structure or types");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            throw new ToolArgumentException(violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; ")));
        }
        return value;
    }
}
