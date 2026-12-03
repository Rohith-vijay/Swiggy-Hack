package com.swiggy.gatewindows.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Raw Streamable HTTP JSON-RPC 2.0 client for Swiggy Food MCP (POST https://mcp.swiggy.com/food).
 * Follows Swiggy's read-tool-results contract: reads structuredContent first, falling back to content text JSON envelope.
 */
@Service
public class SwiggyMcpClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final SwiggyOAuthService oauthService;
    private final String foodEndpoint;
    private final AtomicLong rpcId = new AtomicLong(1);

    public SwiggyMcpClient(
            RestClient.Builder builder,
            ObjectMapper objectMapper,
            SwiggyOAuthService oauthService,
            @Value("${gatewindows.swiggy-mcp.food-endpoint:https://mcp.swiggy.com/food}") String foodEndpoint
    ) {
        this.restClient = builder.build();
        this.objectMapper = objectMapper;
        this.oauthService = oauthService;
        this.foodEndpoint = foodEndpoint;
    }

    public JsonNode initializeSession() {
        Map<String, Object> params = Map.of(
                "protocolVersion", "2024-11-05",
                "capabilities", Map.of(),
                "clientInfo", Map.of("name", "gate-windows-backend", "version", "1.0.0")
        );
        return sendJsonRpc("initialize", params);
    }

    public JsonNode listTools() {
        return sendJsonRpc("tools/list", Map.of());
    }

    public JsonNode callTool(String toolName, Map<String, Object> arguments) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("name", toolName);
        params.put("arguments", arguments != null ? arguments : Map.of());
        JsonNode result = sendJsonRpc("tools/call", params);
        return extractStructuredData(result);
    }

    private JsonNode sendJsonRpc(String method, Map<String, Object> params) {
        String token = oauthService.getAccessToken();
        if (token == null || token.isBlank()) {
            throw new SwiggyMcpException("SWIGGY_MCP_UNAUTHENTICATED",
                    "Swiggy MCP session is not authenticated. Connect via OAuth 2.1 PKCE or use Demo Mode.", 401);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("method", method);
        body.put("params", params);
        body.put("id", rpcId.getAndIncrement());

        try {
            return executePost(token, body);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 401 && oauthService.tryRefreshToken()) {
                return executePost(oauthService.getAccessToken(), body);
            }
            throw new SwiggyMcpException("SWIGGY_MCP_HTTP_ERROR",
                    "Swiggy MCP HTTP " + ex.getStatusCode().value() + ": " + ex.getResponseBodyAsString(),
                    ex.getStatusCode().value());
        }
    }

    private JsonNode executePost(String token, Map<String, Object> body) {
        try {
            String raw = restClient.post()
                    .uri(foodEndpoint)
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json, text/event-stream")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode err = root.get("error");
                int code = err.path("code").asInt(-32603);
                String msg = err.path("message").asText("Swiggy MCP JSON-RPC error");
                throw new SwiggyMcpException("SWIGGY_MCP_RPC_" + code, msg, code == -32001 ? 401 : 502);
            }
            return root.path("result");
        } catch (SwiggyMcpException e) {
            throw e;
        } catch (RestClientResponseException e) {
            throw e;
        } catch (Exception e) {
            throw new SwiggyMcpException("SWIGGY_MCP_TRANSPORT_ERROR",
                    "Failed calling Swiggy MCP (" + foodEndpoint + "): " + e.getMessage(), 502);
        }
    }

    /**
     * Implements Swiggy's documented readToolData extraction:
     * 1. Check isError or success=false
     * 2. Prefer structuredContent
     * 3. Fallback to JSON envelope inside first content[].text
     */
    private JsonNode extractStructuredData(JsonNode result) {
        JsonNode structured = result.path("structuredContent");
        String text = null;
        if (result.has("content") && result.get("content").isArray()) {
            for (JsonNode block : result.get("content")) {
                if ("text".equals(block.path("type").asText())) {
                    text = block.path("text").asText(null);
                    break;
                }
            }
        }

        JsonNode envelope = null;
        if (text != null && !text.isBlank()) {
            try {
                envelope = objectMapper.readTree(text);
            } catch (Exception ignored) {
                // Prose summary in content, not JSON
            }
        }

        boolean isError = result.path("isError").asBoolean(false)
                || isFailedEnvelope(structured)
                || isFailedEnvelope(envelope);

        if (isError) {
            JsonNode err = structured.hasNonNull("error") ? structured.get("error")
                    : (envelope != null ? envelope.path("error") : null);
            String msg = (err != null && err.hasNonNull("message")) ? err.get("message").asText()
                    : (text != null ? text : "Swiggy MCP tool call failed");
            throw new SwiggyMcpException("SWIGGY_MCP_TOOL_ERROR", msg, 400);
        }

        if (structured != null && structured.isObject() && structured.size() > 0) {
            return structured;
        }
        if (envelope != null && envelope.isObject()) {
            if (envelope.has("data")) {
                return envelope.get("data");
            }
            return envelope;
        }
        throw new SwiggyMcpException("SWIGGY_MCP_EMPTY_PAYLOAD", "Tool result had no machine-readable payload", 502);
    }

    private boolean isFailedEnvelope(JsonNode node) {
        return node != null && node.isObject()
                && node.has("success") && !node.get("success").asBoolean(true)
                && node.hasNonNull("error");
    }

    public static class SwiggyMcpException extends RuntimeException {
        private final String code;
        private final int httpStatus;

        public SwiggyMcpException(String code, String message, int httpStatus) {
            super(message);
            this.code = code;
            this.httpStatus = httpStatus;
        }

        public String getCode() { return code; }
        public int getHttpStatus() { return httpStatus; }
    }
}
