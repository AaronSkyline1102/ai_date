package com.example.assistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.assistant.common.BizException;
import com.example.assistant.entity.Todo;
import com.example.assistant.mapper.TodoMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/** 待办业务层 */
@Service
public class TodoService {

    private final TodoMapper todoMapper;

    public TodoService(TodoMapper todoMapper) {
        this.todoMapper = todoMapper;
    }

    public Todo create(Todo todo) {
        if (todo.getTitle() == null || todo.getTitle().isBlank()) {
            throw new BizException("待办标题不能为空");
        }

        // 防重复：大模型偶尔会对同一句话连调两次 create_todo。
        // 5 分钟内同一用户、同一标题的待办直接复用，不重复插入。
        Todo duplicate = todoMapper.selectOne(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, todo.getUserId())
                .eq(Todo::getTitle, todo.getTitle())
                .ge(Todo::getCreatedAt, LocalDateTime.now().minusMinutes(5))
                .last("limit 1"));
        if (duplicate != null) {
            return duplicate;
        }

        if (todo.getPriority() == null) {
            todo.setPriority(2);
        }
        todo.setStatus(0);
        todo.setCreatedAt(LocalDateTime.now());
        todo.setUpdatedAt(LocalDateTime.now());
        todoMapper.insert(todo);
        return todo;
    }

    public List<Todo> query(String userId, Integer status,
                            LocalDateTime from, LocalDateTime to, String keyword) {
        LambdaQueryWrapper<Todo> wrapper = new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, userId)
                .eq(status != null, Todo::getStatus, status)
                .ge(from != null, Todo::getDueTime, from)
                .le(to != null, Todo::getDueTime, to)
                .like(keyword != null && !keyword.isBlank(), Todo::getTitle, keyword)
                .orderByAsc(Todo::getStatus)
                .orderByAsc(Todo::getDueTime);
        return todoMapper.selectList(wrapper);
    }


    public void update(String userId, Long id, Todo input) {
        Todo current = todoMapper.selectOne(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getId, id).eq(Todo::getUserId, userId).last("limit 1"));
        if (current == null) throw new BizException("待办不存在");
        if (input.getTitle() == null || input.getTitle().isBlank()) throw new BizException("待办标题不能为空");
        current.setTitle(input.getTitle().trim());
        current.setContent(input.getContent());
        current.setDueTime(input.getDueTime());
        if (input.getPriority() != null) {
            if (input.getPriority() < 1 || input.getPriority() > 3) throw new BizException("优先级只能为 1、2、3");
            current.setPriority(input.getPriority());
        }
        current.setTags(input.getTags());
        current.setUpdatedAt(LocalDateTime.now());
        todoMapper.updateById(current);
    }

    public void updateStatus(String userId, Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) throw new BizException("待办状态只能为 0 或 1");
        Todo todo = todoMapper.selectOne(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getId, id).eq(Todo::getUserId, userId).last("limit 1"));
        if (todo == null) {
            throw new BizException("待办不存在，id=" + id);
        }
        todo.setStatus(status);
        todo.setUpdatedAt(LocalDateTime.now());
        todoMapper.updateById(todo);
    }

    public void delete(String userId, Long id) {
        todoMapper.delete(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getId, id).eq(Todo::getUserId, userId));
    }
}
