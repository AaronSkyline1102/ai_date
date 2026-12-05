package com.example.assistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

    public void save(String sessionId, String role, String content, String toolName) {
        ChatMessageEntity e = new ChatMessageEntity();
        e.setSessionId(sessionId);
        e.setRole(role);
        e.setContent(content);
        e.setToolName(toolName);
        e.setCreatedAt(LocalDateTime.now());
        mapper.insert(e);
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
                .orderByDesc(ChatMessageEntity::getId)
                .last("limit 200")).stream()
                .sorted(java.util.Comparator.comparing(ChatMessageEntity::getId))
                .toList();
    }

    public void clear(String sessionId) {
        mapper.delete(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId));
    }
}
