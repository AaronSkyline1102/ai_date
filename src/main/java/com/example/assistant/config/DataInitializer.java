package com.example.assistant.config;

import com.example.assistant.entity.Course;
import com.example.assistant.entity.Todo;
import com.example.assistant.service.CourseService;
import com.example.assistant.service.TodoService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/*
* 首次启动时放入示例数据，方便即刻体验
* 只有课表为空的时候才插入，所以不会重复
* */

@Component
public class DataInitializer implements CommandLineRunner{

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final CourseService courseService;
    private final TodoService todoService;
    private final AppProperties appProperties;

    public DataInitializer (CourseService courseService , TodoService todoService , AppProperties appProperties) {
        this.courseService = courseService;
        this.todoService = todoService;
        this.appProperties = appProperties;
    }
    @Override
    public void run(String ... args) {
        String userId = appProperties.getDefaultUserId();
        if(courseService.count(userId) > 0) {
            return;
        }
        log.info("初始化示例课表和待办");
        addCourse(userId, "线性代数及应用（4分）", "熊小勇", "6319(青)", 1, "08:00", "09:30", "1-2周,9-10周");
        addCourse(userId, "大学物理（4分）", "薛琴", "8310(青)", 1, "09:40", "11:10", "1-2周,9-10周");
        addCourse(userId, "线性代数及应用（4分）", "熊小勇", "6319(青)", 1, "14:00", "15:30", "1-2周,9-10周");

        addCourse(userId, "数据库原理与设计（软件）", "石海鹏", "8604(青)", 2, "08:00", "09:30", "1-2周,9-10周");
        addCourse(userId, "数据库原理与设计（软件）", "石海鹏", "8604(青)", 2, "09:40", "11:10", "1-2周,9-10周");
        addCourse(userId, "数据库原理与设计（软件）", "石海鹏", "8401A(青)", 2, "14:00", "15:30", "1-2周,9-10周");
        addCourse(userId, "药物常识（慕课）", "涂小云", "W7301", 2, "19:00", "20:30", "1-2周,9-10周");

        addCourse(userId, "面向对象程序设计理论（软件）", "王文乐", "8603(青)", 3, "08:00", "09:30", "1-2周,9-10周");
        addCourse(userId, "面向对象程序设计理论（软件）", "王文乐", "8603(青)", 3, "09:40", "11:10", "1-2周,9-10周");
        addCourse(userId, "面向对象程序设计实践（软件）", "王文乐", "8505五(青)", 3, "11:20", "12:00", "1-2周,9-10周");
        addCourse(userId, "数字逻辑基础（2分）", "罗勇", "8608(青)", 3, "14:50", "16:20", "1-2周,9-10周");
        addCourse(userId, "大学英语Ⅲ", "李彩林", "6210(青)", 3, "16:30", "18:00", "1-2周,9-10周");

        addCourse(userId, "数据结构课程设计", "徐虹", "8505五(青)", 4, "08:00", "09:30", "1-2周,9-10周");
        addCourse(userId, "数据结构课程设计", "徐虹", "8505五(青)", 4, "09:40", "11:10", "1-2周,9-10周");
        addCourse(userId, "大学物理（4分）", "薛琴", "6212(青)", 4, "14:00", "15:30", "1-2周,9-10周");
        addCourse(userId, "生态学（慕课）", "简敏菲", "W7201", 4, "19:00", "20:30", "1-2周,9-10周");

        addCourse(userId, "毛泽东思想和中国特色社会主义理论体系概论", "赖华林", "2201(青)", 5, "08:00", "09:30", "1-2周,9-10周");
        addCourse(userId, "毛泽东思想和中国特色社会主义理论体系概论", "赖华林", "2201(青)", 5, "09:40", "11:10", "1-2周,9-10周");
        addCourse(userId, "毛泽东思想和中国特色社会主义理论体系概论", "赖华林", "2201(青)", 5, "14:00", "15:30", "1-2周,9-10周");
        addCourse(userId, "大学体育Ⅲ", "赵雪敏", "C操场22(青)", 5, "14:50", "16:20", "1-2周,9-10周");

// Todo 待办任务代码
        addTodo(userId, "线性代数学习", LocalDateTime.now().plusDays(1).withHour(23).withMinute(59), 1, "学习");
        addTodo(userId, "算法学一部分", LocalDateTime.now().plusDays(2).withHour(23).withMinute(59), 1, "学习");
        addTodo(userId, "项目写一部分", LocalDateTime.now().plusDays(3).withHour(23).withMinute(59), 1, "项目");
        addTodo(userId, "学完Java课本知识", LocalDateTime.now().plusDays(4).withHour(23).withMinute(59), 1, "学习,Java");
    }

    public void addCourse(String userId, String name, String teacher, String location, int day, String startTime, String endTime, String weeks) {
        Course course = new Course();
        course.setUserId(userId);
        course.setCourseName(name);
        course.setTeacher(teacher);
        course.setLocation(location);
        course.setDayOfWeek(day);
        course.setStartTime(startTime);
        course.setEndTime(endTime);
        course.setWeeks(weeks);
        courseService.add(course);
    }

    public void addTodo(String userId, String title, LocalDateTime deadline, int priority, String category) {
        Todo todo = new Todo();
        todo.setUserId(userId);
        todo.setTitle(title);
        todo.setDueTime(deadline);
        todo.setPriority(priority);
        todo.setTags(category);
        todoService.create(todo);
    }
}
