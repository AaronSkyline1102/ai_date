package com.example.assistant.service;

import com.example.assistant.common.DateUtils;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Course;
import com.example.assistant.entity.Todo;
import com.example.assistant.llm.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 今日简报。
 */
@Service
public class DailyBriefService {

    private final CourseService courseService;
    private final TodoService todoService;
    private final LlmClient llmClient;
    private final AppProperties appProperties;

    public DailyBriefService(CourseService courseService, TodoService todoService,
                             LlmClient llmClient, AppProperties appProperties) {
        this.courseService = courseService;
        this.todoService = todoService;
        this.llmClient = llmClient;
        this.appProperties = appProperties;
    }

    public String todayBrief() {
        String userId = appProperties.getDefaultUserId();
        LocalDate today = LocalDate.now();
        int dayOfWeek = today.getDayOfWeek().getValue();

        List<Course> courses = courseService.query(userId, dayOfWeek, null);
        List<Todo> todos = todoService.query(userId, 0,
                today.atStartOfDay(), today.plusDays(2).atTime(23, 59, 59), null);

        // 数据完全由代码查好，模型不参与检索
        StringBuilder facts = new StringBuilder();
        facts.append("日期：").append(today).append("（").append(DateUtils.weekDayCn(dayOfWeek)).append("）\n");

        facts.append("今日课程：");
        if (courses.isEmpty()) {
            facts.append("无\n");
        } else {
            facts.append('\n');
            for (Course c : courses) {
                facts.append("  - ").append(c.getStartTime()).append('-').append(c.getEndTime())
                        .append(' ').append(c.getCourseName())
                        .append("（").append(c.getLocation()).append("）\n");
            }
        }

        facts.append("未来三天内到期的待办：");
        if (todos.isEmpty()) {
            facts.append("无\n");
        } else {
            facts.append('\n');
            for (Todo t : todos) {
                facts.append("  - ").append(t.getTitle())
                        .append("，截止 ")
                        .append(t.getDueTime() == null ? "未设置" : t.getDueTime().format(DateUtils.DATETIME_MIN))
                        .append("，优先级 ").append(t.getPriority()).append('\n');
            }
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(message("system",
                "你是一位日程助手。根据给定的事实数据写一段今日简报，要求：\n"
                        + "1. 不超过 120 字，语气自然，像朋友提醒；\n"
                        + "2. 只能使用给定数据，绝对不许添加任何未提供的信息；\n"
                        + "3. 如果有当天到期或高优先级的待办，要重点提醒；\n"
                        + "4. 不要用标题和markdown格式，直接写成一段话。"));
        messages.add(message("user", facts.toString()));

        JsonNode reply = llmClient.chat(messages, null);
        JsonNode content = reply.get("content");
        String text = (content == null || content.isNull()) ? "" : content.asText("");

        // 模型不可用时降级为纯文本罗列，保证功能永远可用
        return text.isBlank() ? facts.toString() : text;
    }

    private Map<String, Object> message(String role, String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }
}
