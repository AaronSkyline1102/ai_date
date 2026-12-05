package com.example.assistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_chat_message")
public class ChatMessageEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String sessionId;
    /** user / assistant / tool */
    private String role;
    private String content;
    private String toolName;
    private LocalDateTime createdAt;
}
