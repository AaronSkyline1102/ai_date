package com.example.assistant.tools;

import com.example.assistant.common.DateUtils;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Todo;
import com.example.assistant.service.TodoService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 工具：新建待办 */
@Component
public class CreateTodoTool implements AgentTool {

    private final TodoService todoService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public CreateTodoTool(TodoService todoService, AppProperties appProperties) {
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "create_todo";
    }

    @Override
    public String description() {
        return "新建一条待办事项。当用户说『帮我记一下…』『提醒我…』『周五要交作业』这类话时使用。"
                + "如果用户说了相对时间（明天、下周三），请先换算成绝对时间再传入。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> title = new LinkedHashMap<>();
        title.put("type", "string");
        title.put("description", "待办标题，简短一句话，例如『交数据库作业』");

        Map<String, Object> dueTime = new LinkedHashMap<>();
        dueTime.put("type", "string");
        dueTime.put("description", "截止时间，格式 yyyy-MM-dd HH:mm，例如 2026-09-11 23:59。没提到就不要传");

        Map<String, Object> priority = new LinkedHashMap<>();
        priority.put("type", "integer");
        priority.put("description", "优先级：1=高 2=中 3=低，默认 2");

        Map<String, Object> tags = new LinkedHashMap<>();
        tags.put("type", "string");
        tags.put("description", "标签，多个用逗号分隔，例如『学习,作业』");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("title", title);
        properties.put("due_time", dueTime);
        properties.put("priority", priority);
        properties.put("tags", tags);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("title"));
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        Todo todo = new Todo();
        todo.setUserId(appProperties.getDefaultUserId());
        todo.setTitle(args.path("title").asText());
        todo.setContent(args.path("content").asText(null));
        todo.setDueTime(DateUtils.parseDateTime(args.path("due_time").asText(null)));
        todo.setPriority(args.hasNonNull("priority") ? args.get("priority").asInt() : 2);
        todo.setTags(args.path("tags").asText(null));

        Todo saved = todoService.create(todo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("id", saved.getId());
        result.put("title", saved.getTitle());
        result.put("due_time", saved.getDueTime() == null ? "未设置"
                : saved.getDueTime().format(DateUtils.DATETIME_MIN));
        return om.writeValueAsString(result);
    }
}
