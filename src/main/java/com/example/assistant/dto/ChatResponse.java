package com.example.assistant.dto;


import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

/*
 * @param reply  给用户看的最终自然语言回答
 * 不看调用工具的详细信息
 */

@Data

public class ChatResponse {

    private String reply;
    private Long id;
    private String toolName;

    public ChatResponse(String reply, List<String> trace) {
        this.reply = reply;
        this.trace = trace;
    }

    @JsonIgnore
    private List<String> trace;
}
