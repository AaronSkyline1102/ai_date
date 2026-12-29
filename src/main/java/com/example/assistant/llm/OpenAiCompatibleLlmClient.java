package com.example.assistant.llm;

import com.example.assistant.common.BizException;
import com.example.assistant.config.LlmProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调用真实大模型。只要服务商兼容 OpenAI 的 /chat/completions 协议
 * （DeepSeek、通义千问、智谱、Kimi 等都兼容），改配置就能换模型。
 *
 * 只有 llm.mock=false 时这个 Bean 才会被创建。
 */
@Component
@ConditionalOnProperty(name = "llm.mock", havingValue = "false")
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    private final LlmProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient restClient;

    public OpenAiCompatibleLlmClient(LlmProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(15));
        factory.setReadTimeout(Duration.ofSeconds(props.getTimeoutSeconds()));
        this.restClient = RestClient.builder()
                .baseUrl(props.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    @Override
    public JsonNode chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        if (props.getApiKey() == null || props.getApiKey().isBlank()) {
            throw new BizException("未配置模型密钥，请检查当前配置的 API Key 环境变量");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.getModel());
        body.put("messages", messages);
        if (!props.getModel().startsWith("gpt-5")) {
            body.put("temperature", props.getTemperature());
        }
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools);
            body.put("tool_choice", "auto");
        }

        try {
            String raw = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + props.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new BizException("大模型返回格式异常: " + raw);
            }
            return choices.get(0).path("message");
        } catch (RestClientResponseException e) {
            log.error("调用大模型失败，HTTP 状态码：{}", e.getStatusCode());
            throw new BizException("调用大模型失败，HTTP 状态码：" + e.getStatusCode());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("调用大模型异常：" + e.getMessage());
        }
    }
}
