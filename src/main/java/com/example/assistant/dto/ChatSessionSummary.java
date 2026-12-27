package com.example.assistant.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话列表中的轻量摘要。消息正文仍通过 /history 按需加载，避免侧栏首屏加载整段对话。
 */
@Data
public class ChatSessionSummary {

    private String sessionId;
    private String title;
    private Long messageCount;
    private LocalDateTime updatedAt;
}
