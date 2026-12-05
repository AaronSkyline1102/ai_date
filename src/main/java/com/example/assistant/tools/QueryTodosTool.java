package com.example.assistant.tools;

import com.example.assistant.common.DateUtils;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Todo;
import com.example.assistant.service.TodoService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 工具：查待办 */
@Component
public class QueryTodosTool implements AgentTool {

    private final TodoService todoService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public QueryTodosTool(TodoService todoService, AppProperties appProperties) {
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "query_todos";
    }

    @Override
    public String description() {
        return "查询待办事项列表，可按完成状态、截止日期范围、关键词筛选。"
                + "当用户问『我还有什么没做』『这周要交什么作业』时使用。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("type", "integer");
        status.put("description", "0=未完成，1=已完成。不传则两者都查");

        Map<String, Object> startDate = new LinkedHashMap<>();
        startDate.put("type", "string");
        startDate.put("description", "截止日期起点，格式 yyyy-MM-dd");

        Map<String, Object> endDate = new LinkedHashMap<>();
        endDate.put("type", "string");
        endDate.put("description", "截止日期终点，格式 yyyy-MM-dd");

        Map<String, Object> keyword = new LinkedHashMap<>();
        keyword.put("type", "string");
        keyword.put("description", "标题关键词");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("status", status);
        properties.put("start_date", startDate);
        properties.put("end_date", endDate);
        properties.put("keyword", keyword);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        Integer status = args.hasNonNull("status") ? args.get("status").asInt() : null;
        LocalDate start = DateUtils.parseDate(args.path("start_date").asText(null));
        LocalDate end = DateUtils.parseDate(args.path("end_date").asText(null));
        String keyword = args.hasNonNull("keyword") ? args.get("keyword").asText() : null;

        LocalDateTime from = start == null ? null : start.atStartOfDay();
        LocalDateTime to = end == null ? null : end.atTime(23, 59, 59);

        List<Todo> todos = todoService.query(appProperties.getDefaultUserId(), status, from, to, keyword);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Todo t : todos) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.getId());
            row.put("标题", t.getTitle());
            row.put("截止", t.getDueTime() == null ? "未设置" : t.getDueTime().format(DateUtils.DATETIME_MIN));
            row.put("优先级", t.getPriority());
            row.put("状态", t.getStatus() == 1 ? "已完成" : "未完成");
            row.put("标签", t.getTags());
            rows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", rows.size());
        result.put("todos", rows);
        return om.writeValueAsString(result);
    }
}
