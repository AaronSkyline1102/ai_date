package com.example.assistant.tools;

import com.example.assistant.service.TodoService;
import com.example.assistant.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 删除待办 */
@Component
public class DeleteTodoTool implements AgentTool {

    private final TodoService todoService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public DeleteTodoTool(TodoService todoService, AppProperties appProperties) {
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "delete_todo";
    }

    @Override
    public String description() {
        return "永久删除一条待办。当用户明确说『删掉』『取消这条』时使用。"
                + "注意：如果只是完成了，应该用 update_todo_status 而不是删除。"
                + "不知道 id 时先调用 query_todos 查。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> id = new LinkedHashMap<>();
        id.put("type", "integer");
        id.put("description", "要删除的待办 id");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("id", id);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("id"));
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        long id = args.path("id").asLong();
        todoService.delete(appProperties.getDefaultUserId(), id);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("deleted_id", id);
        return om.writeValueAsString(result);
    }
}
