package com.example.assistant.common;
/** 业务异常：参数不合法、数据不存在等可预期的错误
 * RuntimeException不同于Exception，不要求强制写try-catch或throws，发现问题直接抛出*/
public class BizException extends RuntimeException{
    public BizException(String message){
        super(message);
    }
}
