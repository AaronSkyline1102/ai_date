package com.example.assistant.llm;

import com.example.assistant.config.LlmProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class OpenAiCompatibleLlmClientTest {
    @Test
    void chatCompletionsUsesBearerAndConfiguredTemperature() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var request = new AtomicReference<String>();
        var header = new AtomicReference<String>();
        server.createContext("/v1/chat/completions", exchange -> {
            header.set(exchange.getRequestHeaders().getFirst("Authorization"));
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] data = "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        try {
            var props = new LlmProperties();
            props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            props.setApiKey("test-key");
            props.setModel("test-model");
            props.setTemperature(0.3);
            props.setTimeoutSeconds(5);
            var reply = new OpenAiCompatibleLlmClient(props).chat(
                    List.of(Map.of("role","user","content","hello")), List.of(Map.of("type","function")));
            assertEquals("ok", reply.path("content").asText());
            assertEquals("Bearer test-key", header.get());
            var json = new ObjectMapper().readTree(request.get());
            assertEquals("test-model", json.path("model").asText());
            assertEquals("auto", json.path("tool_choice").asText());
            assertEquals(0.3, json.path("temperature").asDouble());
        } finally {
            server.stop(0);
        }
    }
}
