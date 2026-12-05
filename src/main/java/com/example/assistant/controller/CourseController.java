package com.example.assistant.controller;

import com.example.assistant.common.Result;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Course;
import com.example.assistant.service.CourseService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 课程表的普通 CRUD 接口（不经过大模型，用来管理数据） */
@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService courseService;
    private final AppProperties appProperties;

    public CourseController(CourseService courseService, AppProperties appProperties) {
        this.courseService = courseService;
        this.appProperties = appProperties;
    }

    @GetMapping
    public Result<List<Course>> list(@RequestParam(required = false) Integer dayOfWeek,
                                     @RequestParam(required = false) String keyword) {
        return Result.ok(courseService.query(appProperties.getDefaultUserId(), dayOfWeek, keyword));
    }

    @PostMapping
    public Result<Long> add(@RequestBody Course course) {
        course.setUserId(appProperties.getDefaultUserId());
        return Result.ok(courseService.add(course));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Course course) {
        courseService.update(appProperties.getDefaultUserId(), id, course);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        courseService.delete(appProperties.getDefaultUserId(), id);
        return Result.ok();
    }
}
