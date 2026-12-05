package com.example.assistant.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {
    private boolean mock = false;
    private String baseUrl;
    private String apiKey;
    private String model = "deepseek-flash";
    private double temperature;
    private int maxToolLoops;
    private int timeoutSeconds;
}
