package com.example.assistant.tools;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

public interface AgentTool {

    String name();

    String description();

    Map<String, Object> parameters();

    String execute(JsonNode args) throws Exception;
}
