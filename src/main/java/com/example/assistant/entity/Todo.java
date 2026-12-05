package com.example.assistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

/*待办事项实体*/
@Data
@TableName("t_todo")
public class Todo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String userId;
    private String title;
    private String content;
    private LocalDateTime dueTime;
    /** 1高 2中 3低 */
    private Integer priority;
    /** 0未完成 1已完成 */
    private Integer status;
    private String tags;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
