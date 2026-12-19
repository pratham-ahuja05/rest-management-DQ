package com.deepquantica.restaurant.assistant.tool;

import com.deepquantica.restaurant.assistant.provider.AiToolCall;
import com.deepquantica.restaurant.assistant.provider.AiToolDefinition;
import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.user.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Allowlist of tools. Role filtering happens twice: when tools are offered to the model,
 * and again when a call is executed (a model may request a tool it was never offered).
 */
@Component
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final Map<String, AssistantTool> tools;
    private final ToolArgumentParser argumentParser;

    public ToolRegistry(List<AssistantTool> tools, ToolArgumentParser argumentParser) {
        this.tools = tools.stream().collect(Collectors.toMap(AssistantTool::name, Function.identity()));
        this.argumentParser = argumentParser;
    }

    public List<AiToolDefinition> definitionsFor(Role role) {
        return tools.values().stream()
                .filter(t -> t.allowedRoles().contains(role))
                .sorted(Comparator.comparing(AssistantTool::name))
                .map(t -> new AiToolDefinition(t.name(), t.description(), t.parametersSchema()))
                .toList();
    }

    public ToolResult execute(AuthenticatedUser user, AiToolCall call) {
        AssistantTool tool = tools.get(call.name());
        if (tool == null) {
            log.info("Model requested unknown tool '{}'", call.name());
            return ToolResult.error("UNKNOWN_TOOL", "Tool '" + call.name() + "' does not exist");
        }
        if (!tool.allowedRoles().contains(user.role())) {
            log.info("Model requested tool '{}' not allowed for role {}", call.name(), user.role());
            return ToolResult.error("TOOL_NOT_ALLOWED", "Tool '" + call.name() + "' is not available for role " + user.role());
        }
        try {
            return tool.execute(argumentParser.readTree(call.argumentsJson()), user);
        } catch (ToolArgumentException e) {
            return ToolResult.error("INVALID_ARGUMENTS", e.getMessage());
        } catch (ApiException e) {
            // Business/authorization errors from the services (e.g. ACCESS_DENIED for another branch's order)
            return ToolResult.error(e.getCode(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Tool '{}' failed", call.name(), e);
            return ToolResult.error("TOOL_FAILED", "The tool failed to execute");
        }
    }
}
