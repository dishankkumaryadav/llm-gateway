package com.llmgateway.controller;

import com.llmgateway.model.ChatRequest;
import com.llmgateway.service.ApiKeyService;
import com.llmgateway.service.CacheService;
import com.llmgateway.service.OllamaService;
import com.llmgateway.service.RateLimiterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
@Slf4j
public class ChatController {

    private final OllamaService ollamaService;
    private final RateLimiterService rateLimiterService;
    private final ApiKeyService apiKeyService;
    private final CacheService cacheService;

    /**
     * Non-streaming chat completion endpoint
     */
    @PostMapping(value = "/chat/completions",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<Object>> chatCompletions(
            @RequestBody ChatRequest request,
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");
        log.info("📥 Received non-streaming chat completion request");

        // Check rate limit
        if (!rateLimiterService.tryConsume(apiKey)) {
            log.warn("🚫 Rate limit exceeded");
            Map<String, String> errorResponse = Map.of(
                    "error", "Rate limit exceeded",
                    "message", "You have exceeded your request limit."
            );
            return Mono.just(
                    ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body((Object) errorResponse)
            );
        }

        return ollamaService.generateCompletion(request, apiKey)
                .map(response -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body((Object) response))
                .onErrorResume(error -> {
                    log.error("❌ Error in chat completion", error);
                    Map<String, String> errorResponse = Map.of(
                            "error", "Internal server error",
                            "message", error.getMessage() != null ? error.getMessage() : "Unknown error"
                    );
                    return Mono.just(
                            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .body((Object) errorResponse)
                    );
                });
    }

    /**
     * Streaming chat completion endpoint (separate endpoint for clarity)
     */
    @PostMapping(value = "/chat/stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Mono<ResponseEntity<Flux<String>>> chatCompletionsStream(
            @RequestBody ChatRequest request,
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");
        log.info("📥 Received streaming chat completion request");

        // Check rate limit
        if (!rateLimiterService.tryConsume(apiKey)) {
            log.warn("🚫 Rate limit exceeded for streaming");
            return Mono.just(
                    ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Flux.just("{\"error\":\"Rate limit exceeded\"}"))
            );
        }

        // Set stream to true
        request.setStream(true);

        Flux<String> streamFlux = ollamaService.generateCompletionStream(request);

        return Mono.just(
                ResponseEntity.ok()
                        .contentType(MediaType.TEXT_EVENT_STREAM)
                        .body(streamFlux)
        );
    }

    /**
     * Get rate limit status for the current API key
     */
    @GetMapping("/rate-limit")
    public Mono<ResponseEntity<Object>> getRateLimit(
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");
        long remaining = rateLimiterService.getRemainingTokens(apiKey);

        ApiKeyService.ApiKeyInfo keyInfo = apiKeyService.getApiKeyInfo(apiKey);

        Map<String, Object> response = Map.of(
                "api_key_tier", keyInfo != null ? keyInfo.getTier() : "unknown",
                "remaining_requests", remaining,
                "requests_per_minute", keyInfo != null ? keyInfo.getRequestsPerMinute() : 0,
                "reset_in_seconds", 60,
                "total_requests_today", 0  // We'll add this in Phase 3 with PostgreSQL
        );

        return Mono.just(
                ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body((Object) response)
        );
    }

    @DeleteMapping("/admin/cache")
    public Mono<ResponseEntity<Object>> clearCache(
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");
        ApiKeyService.ApiKeyInfo keyInfo = apiKeyService.getApiKeyInfo(apiKey);

        // Only premium users can clear cache
        if (keyInfo == null || !"premium".equals(keyInfo.getTier())) {
            log.warn(" Unauthorized cache clear attempt from key: {}", maskApiKey(apiKey));
            Map<String, String> errorResponse = Map.of(
                    "error", "Forbidden",
                    "message", "Premium tier required for this operation"
            );
            return Mono.just(
                    ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body((Object) errorResponse)
            );
        }

        log.info("🗑 Cache clear requested by premium key: {}", maskApiKey(apiKey));
        return cacheService.clearCache()
                .map(count -> {
                    Map<String, Object> response = Map.of(
                            "message", "Cache cleared successfully",
                            "entries_removed", count
                    );
                    return ResponseEntity.ok()
                            .contentType(MediaType.APPLICATION_JSON)
                            .body((Object) response);
                });
    }

    @GetMapping("/models")
    public Mono<ResponseEntity<Object>> listModels(
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");
        log.info("📋 Models list requested by key: {}", maskApiKey(apiKey));

        Map<String, Object> response = Map.of(
                "object", "list",
                "data", new Object[]{
                        Map.of(
                                "id", "llama3.2:3b",  // ← Changed from llama3.1:8b
                                "object", "model",
                                "created", System.currentTimeMillis() / 1000,
                                "owned_by", "ollama"
                        )
                }
        );

        return Mono.just(
                ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body((Object) response)
        );
    }

    @GetMapping("/health")
    public Mono<ResponseEntity<Object>> health() {
        Map<String, String> response = Map.of(
                "status", "healthy",
                "service", "llm-gateway",
                "version", "1.0.0",
                "timestamp", String.valueOf(System.currentTimeMillis())
        );

        return Mono.just(
                ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body((Object) response)
        );
    }

    private String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.length() < 8) {
            return "****";
        }
        return "****" + apiKey.substring(apiKey.length() - 4);
    }

    @PostMapping("/test")
    public Mono<ResponseEntity<Object>> testEndpoint(@RequestBody Map<String, Object> body) {
        log.info("📥 Received test request: {}", body);
        return Mono.just(ResponseEntity.ok().body((Object) body));
    }
}