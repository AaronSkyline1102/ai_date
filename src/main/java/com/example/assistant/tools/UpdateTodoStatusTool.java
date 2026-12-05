package com.example.assistant.tools;

import com.example.assistant.service.TodoService;
import com.example.assistant.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 工具：把待办标记为完成 / 恢复未完成 */
@Component
public class UpdateTodoStatusTool implements AgentTool {

    private final TodoService todoService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public UpdateTodoStatusTool(TodoService todoService, AppProperties appProperties) {
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "update_todo_status";
    }

    @Override
    public String description() {
        return "把某条待办标记为已完成或未完成。需要待办的 id，"
                + "如果不知道 id，请先调用 query_todos 查出来。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> id = new LinkedHashMap<>();
        id.put("type", "integer");
        id.put("description", "待办的 id");

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("type", "integer");
        status.put("description", "0=未完成，1=已完成");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("id", id);
        properties.put("status", status);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("id", "status"));
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        long id = args.path("id").asLong();
        int status = args.path("status").asInt();
        todoService.updateStatus(appProperties.getDefaultUserId(), id, status);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("id", id);
        result.put("status", status == 1 ? "已完成" : "未完成");
        return om.writeValueAsString(result);
    }
}
