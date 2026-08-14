package com.llmgateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

//@JsonProperty: Maps JSON field names to Java field names

@Data //Lombok annotation - generates getters, setters, toString, equals, hashCode
public class ChatRequest {
    private String model;           // Which LLM model to use
    private List<Message> messages; // Conversation history
    private boolean stream = false; // Stream response or get all at once
    private Double temperature;     // Creativity/randomness (0.0-2.0)

    @JsonProperty("max_tokens")
    private Integer maxTokens;      // Max length of response

    @JsonProperty("top_p")
    private Double topP;

    @Data
    public static class Message {
        private String role;   // "system", "user", or "assistant"
        private String content; // The actual message text
    }

    // Generate cache key from the request
//    Purpose: Creates a unique identifier for caching LLM responses
//    Why important: If the same prompt is sent multiple times,
//    you can return cached response instead of calling Ollama again
//    llama3.2:3b:system:You are a helpful AI assistant|user:What is Java?|
    public String generateCacheKey() {
        StringBuilder sb = new StringBuilder();
        sb.append(model != null ? model : "default").append(":");
        for (Message msg : messages) {
            sb.append(msg.getRole()).append(":").append(msg.getContent()).append("|");
        }
        return sb.toString();
    }
}
