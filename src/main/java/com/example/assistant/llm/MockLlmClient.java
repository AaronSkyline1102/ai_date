package com.example.assistant.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 本地模拟大模型：用最朴素的关键词规则，模仿真实模型"决定调用哪个工具"的行为。
 * 只有 llm.mock=true（默认）时这个 Bean 才会被创建。
 */
@Component
@ConditionalOnProperty(name = "llm.mock", havingValue = "true", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    private final ObjectMapper om = new ObjectMapper();

    @Override
    public JsonNode chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        // 没有给工具清单，说明调用方（比如今日简报）只要一段文字，不需要工具决策
        if (tools == null || tools.isEmpty()) {
            Map<String, Object> tail = messages.get(messages.size() - 1);
            if (String.valueOf(tail.get("content")).startsWith("【附件：")) {
                return textMessage("【本地模拟模式】已收到文本附件。请配置真实模型后进行文档分析。");
            }
            return textMessage("【本地模拟模式】以下是原始数据，配置真实模型后会被整理成通顺的一段话：\n\n"
                    + tail.getOrDefault("content", ""));
        }

        Map<String, Object> last = messages.get(messages.size() - 1);
        String role = String.valueOf(last.get("role"));

        // 情况一：上一条是工具返回结果 -> 该"总结成人话"了
        if ("tool".equals(role)) {
            StringBuilder sb = new StringBuilder("【本地模拟模式】我调用工具查到了以下原始数据：\n\n");
            for (Map<String, Object> m : messages) {
                if ("tool".equals(String.valueOf(m.get("role")))) {
                    sb.append("• ").append(m.get("name")).append(" -> ")
                            .append(m.get("content")).append('\n');
                }
            }
            sb.append("\n把 application.yml 里的 llm.mock 改成 false 并配置 API Key 后，")
                    .append("这段原始 JSON 会被真实大模型整理成流畅的中文回答。");
            return textMessage(sb.toString());
        }

        // 情况二：用户刚说完话 -> 用关键词猜意图，决定调哪个工具
        String text = String.valueOf(last.getOrDefault("content", ""));

        if (contains(text, "总结", "计划", "安排", "规划", "这周", "本周", "下周")) {
            int offset = text.contains("下周") ? 1 : 0;
            return toolCall("get_week_overview", "{\"week_offset\":" + offset + "}");
        }
        if (contains(text, "记一下", "帮我记", "提醒我", "要交", "记录", "添加待办", "新建待办")) {
            String title = text.replaceAll("^(帮我)?记(一下)?[:：, ]?", "").trim();
            if (title.isEmpty()) {
                title = text;
            }
            ObjectNode args = om.createObjectNode();
            args.put("title", title);
            args.put("due_time", LocalDate.now().plusDays(1) + " 23:59");
            args.put("priority", 2);
            return toolCall("create_todo", args.toString());
        }
        if (contains(text, "待办", "作业", "任务", "没做完", "要做")) {
            return toolCall("query_todos", "{\"status\":0}");
        }
        if (contains(text, "课", "上课", "课表", "课程")) {
            Integer day = parseWeekDay(text);
            String args = day == null ? "{}" : "{\"day_of_week\":" + day + "}";
            return toolCall("query_courses", args);
        }

        return textMessage("【本地模拟模式】我暂时听不懂这句话。可以试试：\n"
                + "  · 周三有什么课？\n"
                + "  · 帮我记一下周五要交数据库作业\n"
                + "  · 我还有哪些待办没做完？\n"
                + "  · 帮我做一份本周总结");
    }

    private Integer parseWeekDay(String text) {
        String[] keys = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < keys.length; i++) {
            if (text.contains("周" + keys[i]) || text.contains("星期" + keys[i])) {
                return i + 1;
            }
        }
        if (text.contains("天")) {
            return LocalDate.now().getDayOfWeek().getValue();
        }
        return null;
    }

    private boolean contains(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    /** 构造一条普通文本回复，格式和真实模型完全一致 */
    private JsonNode textMessage(String content) {
        ObjectNode msg = om.createObjectNode();
        msg.put("role", "assistant");
        msg.put("content", content);
        return msg;
    }

    /** 构造一条工具调用回复，格式和真实模型完全一致 */
    private JsonNode toolCall(String name, String argumentsJson) {
        ObjectNode msg = om.createObjectNode();
        msg.put("role", "assistant");
        msg.putNull("content");
        ArrayNode calls = msg.putArray("tool_calls");
        ObjectNode call = calls.addObject();
        call.put("id", "call_" + System.nanoTime());
        call.put("type", "function");
        ObjectNode fn = call.putObject("function");
        fn.put("name", name);
        fn.put("arguments", argumentsJson);
        return msg;
    }
}
