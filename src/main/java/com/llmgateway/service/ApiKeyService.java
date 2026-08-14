package com.llmgateway.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class ApiKeyService {

    // In-memory API key store
    private final Map<String, ApiKeyInfo> apiKeys = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        // Create default API keys for testing
        apiKeys.put("test-key-123", createApiKeyInfo("test-key-123", "Test User", "free", 10));
        apiKeys.put("premium-key-456", createApiKeyInfo("premium-key-456", "Premium User", "premium", 100));

        log.info("🔑 API Key Service initialized with {} keys", apiKeys.size());
        log.info("Available API keys:");
        apiKeys.forEach((key, info) ->
                log.info("  - {} (tier: {})", key, info.getTier())
        );
    }

    /**
     * Validate if an API key is valid
     */
    public boolean isValidApiKey(String apiKey) {
        if (apiKey == null) {
            return false;
        }

        ApiKeyInfo info = apiKeys.get(apiKey);
        boolean isValid = info != null && info.isActive();

        if (!isValid) {
            log.warn("❌ Invalid API key attempt: {}", maskKey(apiKey));
        } else {
            log.debug("✅ Valid API key: {}", maskKey(apiKey));
        }

        return isValid;
    }

    /**
     * Get API key information
     */
    public ApiKeyInfo getApiKeyInfo(String apiKey) {
        return apiKeys.get(apiKey);
    }

    /**
     * Create a new API key
     */
    public String createApiKey(String name, String tier, int requestsPerMinute) {
        String key = "sk-" + UUID.randomUUID().toString().replace("-", "");
        apiKeys.put(key, createApiKeyInfo(key, name, tier, requestsPerMinute));
        log.info("✅ Created new API key for {} (tier: {})", name, tier);
        return key;
    }

    /**
     * Revoke an API key
     */
    public boolean revokeApiKey(String apiKey) {
        ApiKeyInfo removed = apiKeys.remove(apiKey);
        if (removed != null) {
            log.info("🔒 Revoked API key: {}", maskKey(apiKey));
            return true;
        }
        return false;
    }

    /**
     * Helper method to create ApiKeyInfo
     */
    private ApiKeyInfo createApiKeyInfo(String key, String name, String tier, int requestsPerMinute) {
        ApiKeyInfo info = new ApiKeyInfo();
        info.setKey(key);
        info.setName(name);
        info.setTier(tier);
        info.setRequestsPerMinute(requestsPerMinute);
        info.setActive(true);
        return info;
    }

    /**
     * Mask API key for security in logs
     */
    private String maskKey(String apiKey) {
        if (apiKey == null || apiKey.length() < 8) {
            return "****";
        }
        return "****" + apiKey.substring(apiKey.length() - 4);
    }

    /**
     * API Key information class
     */
    public static class ApiKeyInfo {
        private String key;
        private String name;
        private String tier;
        private int requestsPerMinute;
        private boolean active;

        // Getters and setters
        public String getKey() { return key; }
        public void setKey(String key) { this.key = key; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getTier() { return tier; }
        public void setTier(String tier) { this.tier = tier; }

        public int getRequestsPerMinute() { return requestsPerMinute; }
        public void setRequestsPerMinute(int requestsPerMinute) {
            this.requestsPerMinute = requestsPerMinute;
        }

        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }
    }
}