package com.example.assistant.controller;

import com.example.assistant.common.Result;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Todo;
import com.example.assistant.service.TodoService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 待办的普通 CRUD 接口 */
@RestController
@RequestMapping("/api/todos")
public class TodoController {

    private final TodoService todoService;
    private final AppProperties appProperties;

    public TodoController(TodoService todoService, AppProperties appProperties) {
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @GetMapping
    public Result<List<Todo>> list(@RequestParam(required = false) Integer status) {
        return Result.ok(todoService.query(appProperties.getDefaultUserId(), status, null, null, null));
    }

    @PostMapping
    public Result<Todo> create(@RequestBody Todo todo) {
        todo.setUserId(appProperties.getDefaultUserId());
        return Result.ok(todoService.create(todo));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Todo todo) {
        todoService.update(appProperties.getDefaultUserId(), id, todo);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        todoService.updateStatus(appProperties.getDefaultUserId(), id, status);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        todoService.delete(appProperties.getDefaultUserId(), id);
        return Result.ok();
    }
}
