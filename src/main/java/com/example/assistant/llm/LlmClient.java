package com.example.assistant.llm;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * 大模型客户端接口。
 * 定义成接口的好处：真实模型（OpenAiCompatibleLlmClient）和模拟模型（MockLlmClient）
 * 可以随时替换
 */
public interface LlmClient {
    JsonNode chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools);
}
