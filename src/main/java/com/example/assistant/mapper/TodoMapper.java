package com.example.assistant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.assistant.entity.Todo;

/**
 * 继承 BaseMapper 后，自动拥有 insert/selectById/selectList/updateById/deleteById 等方法，
 * 不用写一行 SQL。这就是 MyBatis-Plus 的价值。
 */
public interface TodoMapper extends BaseMapper<Todo> {
}
