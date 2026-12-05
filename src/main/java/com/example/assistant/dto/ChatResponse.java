package com.example.assistant.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

/*
 * @param reply  给用户看的最终自然语言回答
 * 不看调用工具的详细信息
 */

@Data
@AllArgsConstructor
public class ChatResponse {

    private String reply;

    @JsonIgnore
    private List<String> trace;
}
