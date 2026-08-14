package com.llmgateway.service;

import com.llmgateway.config.OllamaConfig;
import com.llmgateway.model.ChatRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class OllamaService {

    private final WebClient ollamaWebClient;
    private final OllamaConfig ollamaConfig;
    private final CacheService cacheService;
    private final MetricsService metricsService;  // Add this

    /**
     * Generate streaming completion
     */
    public Flux<String> generateCompletionStream(ChatRequest request) {
        String model = request.getModel() != null ?
                request.getModel() : ollamaConfig.getDefaultModel();

        log.info("🔄 Starting streaming request for model: {}", model);

        Map<String, Object> ollamaRequest = buildOllamaRequest(request, model, true);

        return ollamaWebClient.post()
                .uri("/api/generate")
                .bodyValue(ollamaRequest)
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(Duration.ofSeconds(120))
                .doOnNext(chunk -> log.debug("📦 Stream chunk received"))
                .doOnComplete(() -> {
                    log.info("✅ Streaming completed");
                    metricsService.recordLatency(model, 0);  // Record metric
                })
                .doOnError(error -> {
                    log.error("❌ Streaming error: {}", error.getMessage());
                    metricsService.incrementError(model, "streaming");
                });
    }

    /**
     * Generate non-streaming completion with caching
     */
    public Mono<String> generateCompletion(ChatRequest request, String apiKey) {
        String model = request.getModel() != null ?
                request.getModel() : ollamaConfig.getDefaultModel();

        String cacheKey = request.generateCacheKey();
        long startTime = System.currentTimeMillis();

        return cacheService.getCachedResponse(cacheKey)
                .flatMap(cachedResponse -> {
                    log.info("💾 Cache hit for request");
                    metricsService.incrementCacheHit();
                    metricsService.recordLatency(model, System.currentTimeMillis() - startTime);
                    metricsService.logRequest(apiKey, model, getPrompt(request), cachedResponse,
                            System.currentTimeMillis() - startTime, true, 200);
                    return Mono.just(cachedResponse);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    log.info("⚡ Cache miss - calling Ollama");
                    metricsService.incrementCacheMiss();
                    return callOllamaBlocking(request, model)
                            .flatMap(response -> {
                                long latency = System.currentTimeMillis() - startTime;
                                metricsService.recordLatency(model, latency);
                                metricsService.logRequest(apiKey, model, getPrompt(request), response,
                                        latency, false, 200);
                                return cacheService.cacheResponse(cacheKey, response)
                                        .thenReturn(response);
                            });
                }))
                .timeout(Duration.ofSeconds(60))
                .onErrorResume(error -> {
                    log.error("❌ Error in generation: {}", error.getMessage());
                    metricsService.incrementError(model, "generation");
                    metricsService.logRequest(apiKey, model, getPrompt(request),
                            "Error: " + error.getMessage(),
                            System.currentTimeMillis() - startTime, false, 500);
                    return Mono.just("{\"error\": \"" + error.getMessage() + "\"}");
                });
    }

    private Mono<String> callOllamaBlocking(ChatRequest request, String model) {
        return ollamaWebClient.post()
                .uri("/api/generate")
                .bodyValue(buildOllamaRequest(request, model, false))
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(30));
    }

    private Map<String, Object> buildOllamaRequest(
            ChatRequest request,
            String model,
            boolean stream) {

        Map<String, Object> ollamaRequest = new HashMap<>();
        ollamaRequest.put("model", model);
        ollamaRequest.put("stream", stream);

        StringBuilder prompt = new StringBuilder();
        if (request.getMessages() != null) {
            for (ChatRequest.Message msg : request.getMessages()) {
                if (msg != null && msg.getContent() != null) {
                    prompt.append(msg.getContent()).append("\n");
                }
            }
        }
        ollamaRequest.put("prompt", prompt.toString().trim());

        return ollamaRequest;
    }

    private String getPrompt(ChatRequest request) {
        StringBuilder prompt = new StringBuilder();
        if (request.getMessages() != null) {
            for (ChatRequest.Message msg : request.getMessages()) {
                if (msg != null && msg.getContent() != null) {
                    prompt.append(msg.getContent()).append("\n");
                }
            }
        }
        return prompt.toString().trim();
    }
}