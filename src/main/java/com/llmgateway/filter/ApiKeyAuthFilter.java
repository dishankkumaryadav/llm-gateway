package com.llmgateway.filter;

import com.llmgateway.service.ApiKeyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
@Slf4j
public class ApiKeyAuthFilter implements WebFilter {

    private final ApiKeyService apiKeyService;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        log.debug("🔍 Filtering request to: {}", path);

        // Allow public paths without authentication
        if (isPublicPath(path)) {
            log.debug("🔓 Public path, skipping auth: {}", path);
            return chain.filter(exchange);
        }

        // Get Authorization header
        String authHeader = exchange.getRequest()
                .getHeaders()
                .getFirst("Authorization");

        // Check if API key is valid
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("❌ Missing or invalid Authorization header for path: {}", path);
            return unauthorized(exchange, "Missing or invalid API key");
        }

        String apiKey = authHeader.substring(7);

        if (!apiKeyService.isValidApiKey(apiKey)) {
            log.warn("❌ Invalid API key for path: {}", path);
            return unauthorized(exchange, "Invalid API key");
        }

        // Store API key for later use
        exchange.getAttributes().put("apiKey", apiKey);
        log.debug("✅ Authentication successful");

        return chain.filter(exchange);
    }

    /**
     * Check if the path is public (no authentication required)
     */
    private boolean isPublicPath(String path) {
        return path.equals("/") ||
                path.equals("/index.html") ||
                path.equals("/test.html") ||
                path.equals("/health") ||
                path.equals("/v1/health") ||
                path.startsWith("/static/") ||
                path.startsWith("/css/") ||
                path.startsWith("/js/") ||
                path.startsWith("/images/") ||
                path.startsWith("/favicon.ico") ||
                path.startsWith("/actuator") ||
                path.startsWith("/swagger-ui") ||
                path.startsWith("/v3/api-docs") ||
                path.startsWith("/webjars") ||
                path.startsWith("/swagger-resources");
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String body = String.format("{\"error\":\"Unauthorized\",\"message\":\"%s\"}", message);
        DataBuffer buffer = exchange.getResponse()
                .bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));

        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}

//Request → ApiKeyAuthFilter
//    ↓
//Check path: /health or /actuator?
//        ↓
//        ├─ Yes → Skip authentication → Continue
//    └─ No → Check Authorization header
//            ↓
//                    ├─ Missing or invalid format → 401 Unauthorized
//            └─ Valid format → Extract Bearer token
//                            ↓
//Validate API key with ApiKeyService
//                                ↓
//                                        ├─ Invalid → 401 Unauthorized
//                                └─ Valid → Store key in attributes
//                                          ↓
//Continue to controller

//Intercepts all HTTP requests before they reach controllers
//Checks for valid API key in Authorization header
//Returns 401 Unauthorized for invalid/missing keys
//Stores API key in exchange attributes for downstream use