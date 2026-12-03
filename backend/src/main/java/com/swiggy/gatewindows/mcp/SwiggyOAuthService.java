package com.swiggy.gatewindows.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SwiggyOAuthService {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String authBase;
    private final String redirectUri;

    private volatile String clientId;
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile Instant expiresAt;
    private volatile String authMode = "UNAUTHENTICATED"; // UNAUTHENTICATED, OAUTH_PKCE, MANUAL_TOKEN
    private final Map<String, String> pendingPkceVerifiers = new ConcurrentHashMap<>();

    public SwiggyOAuthService(
            RestClient.Builder builder,
            ObjectMapper objectMapper,
            @Value("${gatewindows.swiggy-mcp.auth-base:https://mcp.swiggy.com}") String authBase,
            @Value("${gatewindows.swiggy-mcp.redirect-uri:http://localhost:8080/api/mcp/oauth/callback}") String redirectUri,
            @Value("${gatewindows.swiggy-mcp.default-token:}") String defaultToken
    ) {
        this.restClient = builder.build();
        this.objectMapper = objectMapper;
        this.authBase = authBase;
        this.redirectUri = redirectUri;
        if (defaultToken != null && !defaultToken.isBlank()) {
            this.accessToken = defaultToken.trim();
            this.authMode = "ENV_BEARER_TOKEN";
            this.expiresAt = Instant.now().plusSeconds(432000);
        }
    }

    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        boolean connected = isAuthenticated();
        status.put("connected", connected);
        status.put("authMode", authMode);
        status.put("authBase", authBase);
        status.put("redirectUri", redirectUri);
        status.put("hasClientId", clientId != null && !clientId.isBlank());
        status.put("expiresAt", expiresAt != null ? expiresAt.toString() : null);
        status.put("modeLabel", connected ? "LIVE SWIGGY MCP AUTHENTICATED" : "DEMO FALLBACK MODE (No Swiggy OAuth Token)");
        return status;
    }

    public boolean isAuthenticated() {
        if (accessToken == null || accessToken.isBlank()) {
            return false;
        }
        return expiresAt == null || Instant.now().isBefore(expiresAt);
    }

    public String getAccessToken() {
        if (!isAuthenticated() && refreshToken != null && !refreshToken.isBlank()) {
            tryRefreshToken();
        }
        return accessToken;
    }

    public void setManualToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Bearer token must not be empty");
        }
        this.accessToken = token.trim().replaceFirst("(?i)^Bearer\\s+", "");
        this.refreshToken = null;
        this.expiresAt = Instant.now().plusSeconds(432000);
        this.authMode = "MANUAL_TOKEN";
    }

    public void disconnect() {
        this.accessToken = null;
        this.refreshToken = null;
        this.expiresAt = null;
        this.authMode = "UNAUTHENTICATED";
    }

    /**
     * Initiates OAuth 2.1 + PKCE using Swiggy's Dynamic Client Registration (RFC 7591).
     */
    public Map<String, Object> startOAuthFlow(String customRedirectUri) {
        String effectiveRedirect = (customRedirectUri != null && !customRedirectUri.isBlank())
                ? customRedirectUri.trim() : this.redirectUri;

        if (this.clientId == null || this.clientId.isBlank()) {
            try {
                Map<String, Object> dcrBody = Map.of(
                        "client_name", "Gate Windows Campus Prototype",
                        "redirect_uris", List.of(effectiveRedirect),
                        "grant_types", List.of("authorization_code", "refresh_token"),
                        "response_types", List.of("code"),
                        "token_endpoint_auth_method", "none"
                );
                String raw = restClient.post()
                        .uri(authBase + "/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(dcrBody)
                        .retrieve()
                        .body(String.class);
                JsonNode node = objectMapper.readTree(raw);
                if (node.hasNonNull("client_id")) {
                    this.clientId = node.get("client_id").asText();
                }
            } catch (Exception ex) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("started", false);
                err.put("error", "Dynamic Client Registration against " + authBase + "/auth/register failed: " + ex.getMessage());
                err.put("note", "Swiggy MCP requires an allowlisted HTTPS redirect URI or http://localhost callback. You can also paste an existing Swiggy MCP Bearer token.");
                return err;
            }
        }

        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String codeVerifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String codeChallenge = sha256Base64Url(codeVerifier);
        String state = UUID.randomUUID().toString();
        pendingPkceVerifiers.put(state, codeVerifier + "|" + effectiveRedirect);

        String authorizeUrl = authBase + "/auth/authorize"
                + "?response_type=code"
                + "&client_id=" + urlEncode(clientId)
                + "&redirect_uri=" + urlEncode(effectiveRedirect)
                + "&code_challenge=" + urlEncode(codeChallenge)
                + "&code_challenge_method=S256"
                + "&state=" + urlEncode(state)
                + "&scope=" + urlEncode("mcp:tools");

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("started", true);
        res.put("clientId", clientId);
        res.put("state", state);
        res.put("authorizeUrl", authorizeUrl);
        res.put("redirectUri", effectiveRedirect);
        return res;
    }

    public Map<String, Object> exchangeCode(String code, String state) {
        String stored = pendingPkceVerifiers.remove(state);
        if (stored == null) {
            throw new IllegalArgumentException("Unknown or expired OAuth state parameter");
        }
        String[] parts = stored.split("\\|", 2);
        String verifier = parts[0];
        String effectiveRedirect = parts[1];

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("grant_type", "authorization_code");
            payload.put("code", code);
            payload.put("code_verifier", verifier);
            payload.put("redirect_uri", effectiveRedirect);
            if (clientId != null) {
                payload.put("client_id", clientId);
            }
            String raw = restClient.post()
                    .uri(authBase + "/auth/token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            JsonNode tokenJson = objectMapper.readTree(raw);
            this.accessToken = tokenJson.path("access_token").asText();
            this.refreshToken = tokenJson.path("refresh_token").asText(null);
            long expiresIn = tokenJson.path("expires_in").asLong(432000);
            this.expiresAt = Instant.now().plusSeconds(Math.max(60, expiresIn - 60));
            this.authMode = "OAUTH_PKCE";
            return getStatus();
        } catch (Exception ex) {
            throw new RuntimeException("OAuth token exchange failed: " + ex.getMessage(), ex);
        }
    }

    public synchronized boolean tryRefreshToken() {
        if (refreshToken == null || refreshToken.isBlank()) {
            return false;
        }
        try {
            Map<String, Object> payload = Map.of(
                    "grant_type", "refresh_token",
                    "refresh_token", refreshToken
            );
            String raw = restClient.post()
                    .uri(authBase + "/auth/token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            JsonNode tokenJson = objectMapper.readTree(raw);
            this.accessToken = tokenJson.path("access_token").asText();
            if (tokenJson.hasNonNull("refresh_token")) {
                this.refreshToken = tokenJson.get("refresh_token").asText();
            }
            long expiresIn = tokenJson.path("expires_in").asLong(2592000);
            this.expiresAt = Instant.now().plusSeconds(Math.max(60, expiresIn - 60));
            return true;
        } catch (Exception ex) {
            this.accessToken = null;
            this.authMode = "UNAUTHENTICATED";
            return false;
        }
    }

    private String sha256Base64Url(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String urlEncode(String val) {
        return java.net.URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
