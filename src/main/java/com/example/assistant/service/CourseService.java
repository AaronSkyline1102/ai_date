package com.example.assistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.assistant.common.BizException;
import com.example.assistant.entity.Course;
import com.example.assistant.mapper.CourseMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 课程业务层：只负责"怎么操作课程数据"，不关心是谁调用它
 * （HTTP 接口在调，还是大模型的工具在调，都一样）。
 */
@Service
public class CourseService {

    private final CourseMapper courseMapper;

    public CourseService(CourseMapper courseMapper) {
        this.courseMapper = courseMapper;
    }

    public Long add(Course course) {
        if (course.getCourseName() == null || course.getCourseName().isBlank()) {
            throw new BizException("课程名称不能为空");
        }
        validateCourse(course);
        course.setCreatedAt(LocalDateTime.now());
        courseMapper.insert(course);
        return course.getId();
    }

    public List<Course> query(String userId, Integer dayOfWeek, String keyword) {
        LambdaQueryWrapper<Course> wrapper = new LambdaQueryWrapper<Course>()
                .eq(Course::getUserId, userId)
                .eq(dayOfWeek != null, Course::getDayOfWeek, dayOfWeek)
                .and(keyword != null && !keyword.isBlank(),
                        w -> w.like(Course::getCourseName, keyword)
                                .or().like(Course::getTeacher, keyword)
                                .or().like(Course::getLocation, keyword))
                .orderByAsc(Course::getDayOfWeek)
                .orderByAsc(Course::getStartTime);
        return courseMapper.selectList(wrapper);
    }


    public void update(String userId, Long id, Course input) {
        Course current = courseMapper.selectOne(new LambdaQueryWrapper<Course>()
                .eq(Course::getId, id).eq(Course::getUserId, userId).last("limit 1"));
        if (current == null) throw new BizException("课程不存在");
        validateCourse(input);
        current.setCourseName(input.getCourseName().trim());
        current.setTeacher(input.getTeacher());
        current.setLocation(input.getLocation());
        current.setDayOfWeek(input.getDayOfWeek());
        current.setStartTime(input.getStartTime());
        current.setEndTime(input.getEndTime());
        current.setWeeks(input.getWeeks());
        courseMapper.updateById(current);
    }

    private void validateCourse(Course course) {
        if (course.getCourseName() == null || course.getCourseName().isBlank()) throw new BizException("课程名称不能为空");
        if (course.getDayOfWeek() == null || course.getDayOfWeek() < 1 || course.getDayOfWeek() > 7) throw new BizException("星期必须是 1~7");
        try {
            java.time.LocalTime start = java.time.LocalTime.parse(course.getStartTime());
            java.time.LocalTime end = java.time.LocalTime.parse(course.getEndTime());
            if (!end.isAfter(start)) throw new BizException("课程结束时间必须晚于开始时间");
        } catch (java.time.format.DateTimeParseException | NullPointerException e) {
            throw new BizException("课程时间格式必须为 HH:mm");
        }
    }

    public void delete(String userId, Long id) {
        courseMapper.delete(new LambdaQueryWrapper<Course>()
                .eq(Course::getId, id).eq(Course::getUserId, userId));
    }

    public long count(String userId) {
        return courseMapper.selectCount(new LambdaQueryWrapper<Course>().eq(Course::getUserId, userId));
    }
}
