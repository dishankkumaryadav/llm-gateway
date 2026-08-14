package com.llmgateway.controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

@RestController
public class HomeController {

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public Mono<String> home() {
        return serveIndexHtml();
    }

    @GetMapping(value = "/index.html", produces = MediaType.TEXT_HTML_VALUE)
    public Mono<String> index() {
        return serveIndexHtml();
    }

    private Mono<String> serveIndexHtml() {
        try {
            Resource resource = new ClassPathResource("static/index.html");

            if (!resource.exists()) {
                return Mono.just("<h1>Error: index.html not found</h1>" +
                        "<p>Please make sure the file is at: src/main/resources/static/index.html</p>");
            }

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)
            );
            String content = reader.lines().collect(Collectors.joining("\n"));
            reader.close();

            return Mono.just(content);
        } catch (Exception e) {
            return Mono.just("<h1>Error loading page</h1><p>" + e.getMessage() + "</p>");
        }
    }
}