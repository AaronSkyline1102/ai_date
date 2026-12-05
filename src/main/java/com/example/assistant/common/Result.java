package com.example.assistant.common;

import lombok.AllArgsConstructor;
import lombok.Data;

/*统一返回结构*/

@Data
@AllArgsConstructor
public class Result<T> {
    private int code;
    private String message;
    private T data;

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "ok", data);
    }
    public static <T> Result<T> ok() {
        return new Result<>(0, "ok", null);
    }
    public static <T> Result<T> fail(String message) {
        return new Result<>(500, message, null);
    }
}
