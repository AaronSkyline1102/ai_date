package com.example.assistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_course")
/*
    指定表名
    默认找表course，但该表时t_course,所以这个注解不能省,相反可以省略
*/
public class Course {

    @TableId(type = IdType.AUTO)
    private Long id;
    /*指定主键*/

    private String userId;
    private String courseName;
    private String teacher;
    private String location;
    private Integer dayOfWeek;
    private String startTime;
    private String endTime;
    private String weeks;
    private LocalDateTime createdAt;
}
