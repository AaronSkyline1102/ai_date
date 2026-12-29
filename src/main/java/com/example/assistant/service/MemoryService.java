package com.example.assistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.assistant.dto.ChatSessionSummary;
import com.example.assistant.entity.ChatMessageEntity;
import com.example.assistant.mapper.ChatMessageMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对话记忆。大模型本身是"无状态"的，每次请求它都不记得上一句，
 * 把历史消息一起发过去。这里负责存与取。
 */
@Service
public class MemoryService {

    private final ChatMessageMapper mapper;

    public MemoryService(ChatMessageMapper mapper) {
        this.mapper = mapper;
    }

    public Long save(String sessionId, String role, String content, String toolName) {
        ChatMessageEntity e = new ChatMessageEntity();
        e.setSessionId(sessionId);
        e.setRole(role);
        e.setContent(content);
        e.setToolName(toolName);
        e.setCreatedAt(LocalDateTime.now());
        mapper.insert(e);
        return e.getId();
    }

    public ChatMessageEntity reply(String sessionId, long id) {
        ChatMessageEntity row = mapper.selectById(id);
        if (row == null || !sessionId.equals(row.getSessionId()) || !"assistant".equals(row.getRole())) {
            throw new IllegalArgumentException("回复不存在或已删除。");
        }
        return row;
    }

    /**
     * 取最近 limit 条 user/assistant 消息，转换成大模型需要的 messages 格式。
     * 不带 tool 消息：工具调用的中间过程没必要作为长期记忆，省 token。
     */
    public List<Map<String, Object>> loadHistory(String sessionId, int limit) {
        List<ChatMessageEntity> list = mapper.selectList(
                new LambdaQueryWrapper<ChatMessageEntity>()
                        .eq(ChatMessageEntity::getSessionId, sessionId)
                        .in(ChatMessageEntity::getRole, List.of("user", "assistant"))
                        .orderByDesc(ChatMessageEntity::getId)
                        .last("limit " + limit));
        // 保留最近一次显式设置的偏好，不重复注入短期窗口内的消息。
        List<ChatMessageEntity> notes = mapper.selectList(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId)
                .eq(ChatMessageEntity::getRole, "user")
                .likeRight(ChatMessageEntity::getContent, "记住：")
                .orderByDesc(ChatMessageEntity::getId).last("limit 1"));
        list.removeIf(e -> "user".equals(e.getRole()) && e.getContent() != null
                && e.getContent().startsWith("记住："));
        if (!notes.isEmpty() && !"记住：清除".equals(notes.get(0).getContent())) {
            list.add(notes.get(0));
        }
        Collections.reverse(list);

        List<Map<String, Object>> messages = new ArrayList<>();
        for (ChatMessageEntity e : list) {
            if (e.getContent() == null || e.getContent().isBlank()) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", e.getRole());
            m.put("content", e.getContent());
            messages.add(m);
        }
        return messages;
    }

    public List<ChatMessageEntity> history(String sessionId) {
        // 页面恢复只需要最近 200 条，避免会话无限增长拖慢首屏。
        return mapper.selectList(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId)
                .in(ChatMessageEntity::getRole, List.of("user", "assistant"))
                .orderByDesc(ChatMessageEntity::getId)
                .last("limit 200")).stream()
                .sorted(java.util.Comparator.comparing(ChatMessageEntity::getId))
                .toList();
    }

    /**
     * 导出整个会话，不能复用 history() 的最近 200 条限制。
     * 保留原始 Markdown/公式文本与时间；工具内部结果不作为用户对话导出。
     */
    public List<ChatMessageEntity> exportHistory(String sessionId) {
        return mapper.selectList(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId)
                .in(ChatMessageEntity::getRole, List.of("user", "assistant"))
                .orderByAsc(ChatMessageEntity::getId));
    }

    public void clear(String sessionId) {
        mapper.delete(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId));
    }

    /** 返回侧栏所需的会话摘要，正文在用户选中会话后再加载。 */
    public List<ChatSessionSummary> sessions() {
        List<ChatSessionSummary> sessions = mapper.selectSessionSummaries();
        for (ChatSessionSummary session : sessions) {
            String title = session.getTitle();
            title = title == null ? "" : title.replaceAll("\\s+", " ").trim();
            if (title.isEmpty()) {
                title = "新对话";
            } else if (title.codePointCount(0, title.length()) > 48) {
                title = title.substring(0, title.offsetByCodePoints(0, 48)) + "…";
            }
            session.setTitle(title);
        }
        return sessions;
    }
}
