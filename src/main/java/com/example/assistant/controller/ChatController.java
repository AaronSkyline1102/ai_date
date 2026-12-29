package com.example.assistant.controller;

import com.example.assistant.common.Result;
import com.example.assistant.dto.ChatRequest;
import com.example.assistant.dto.ChatResponse;
import com.example.assistant.dto.ChatSessionSummary;
import com.example.assistant.entity.ChatMessageEntity;
import com.example.assistant.service.ChatService;
import com.example.assistant.service.MemoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 对话接口 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final MemoryService memoryService;

    public ChatController(ChatService chatService, MemoryService memoryService) {
        this.chatService = chatService;
        this.memoryService = memoryService;
    }

    /** 发一句话给助手 */
    @PostMapping
    public Result<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String sessionId = (request.getSessionId() == null || request.getSessionId().isBlank())
                ? "default" : request.getSessionId().trim();
        if (sessionId.length() > 64) throw new IllegalArgumentException("sessionId 长度不能超过 64");
        int limit = request.getMessage().startsWith("【附件：") ? 15000 : 8000;
        if (request.getMessage().length() > limit) throw new IllegalArgumentException("消息超过 " + limit + " 字符");
        return Result.ok(chatService.chat(sessionId, request.getMessage().trim()));
    }

    /** 页面恢复某个会话的最近 200 条记录（不含工具日志）。 */
    @GetMapping("/history")
    public Result<List<ChatMessageEntity>> history(@RequestParam(defaultValue = "default") String sessionId) {
        validateSessionId(sessionId);
        return Result.ok(memoryService.history(sessionId));
    }

    /** 导出当前会话的全部用户/助手消息，正文保留原始 Markdown。 */
    @GetMapping("/export")
    public Result<List<ChatMessageEntity>> export(@RequestParam(defaultValue = "default") String sessionId) {
        validateSessionId(sessionId);
        return Result.ok(memoryService.exportHistory(sessionId));
    }

    /** 获取会话侧栏摘要，按最近更新时间倒序。 */
    @GetMapping("/sessions")
    public Result<List<ChatSessionSummary>> sessions() {
        return Result.ok(memoryService.sessions());
    }

    /** 清空会话记忆 */
    @DeleteMapping("/history")
    public Result<Void> clear(@RequestParam(required = false) String sessionId) {
        validateSessionId(sessionId);
        memoryService.clear(sessionId);
        return Result.ok();
    }

    private void validateSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank() || sessionId.length() > 64) {
            throw new IllegalArgumentException("sessionId 不合法");
        }
    }
}
