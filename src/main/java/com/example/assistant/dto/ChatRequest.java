package com.example.assistant.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChatRequest {
    /** 会话 ID，前端生成；同一个会话共享上下文记忆 */
    private String sessionId = "default";

    @NotBlank(message = "不能为空")
    private String message;
}
