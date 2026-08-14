package com.llmgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
//@EnableCaching we're using Redis directly, not Spring's cache abstraction
public class LlmGatewayApplication {

//    Async: LLM calls can take 1-5+ seconds, async prevents blocking
//    Caching: Repeated prompts (common in many applications) are served instantly
//    from Redis instead of hitting Ollama again

	public static void main(String[] args) {
		SpringApplication.run(LlmGatewayApplication.class, args);
	}

}
