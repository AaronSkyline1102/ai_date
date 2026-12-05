package com.example.assistant.tools;

import com.example.assistant.common.DateUtils;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Course;
import com.example.assistant.entity.Todo;
import com.example.assistant.service.CourseService;
import com.example.assistant.service.TodoService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：一次性拿到某一周的课表 + 待办。
 */
@Component
public class WeekOverviewTool implements AgentTool {

    private final CourseService courseService;
    private final TodoService todoService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public WeekOverviewTool(CourseService courseService, TodoService todoService, AppProperties appProperties) {
        this.courseService = courseService;
        this.todoService = todoService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "get_week_overview";
    }

    @Override
    public String description() {
        return "获取某一周的完整课表和该周内到期的待办事项。"
                + "当用户要求『排本周复习计划』『写一份本周总结』『下周安排怎么样』时使用。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> offset = new LinkedHashMap<>();
        offset.put("type", "integer");
        offset.put("description", "周偏移量：0=本周，1=下周，-1=上周。默认 0");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("week_offset", offset);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        int offset = args.hasNonNull("week_offset") ? args.get("week_offset").asInt() : 0;
        String userId = appProperties.getDefaultUserId();

        LocalDate monday = DateUtils.mondayOf(offset);
        LocalDate sunday = monday.plusDays(6);
        LocalDate semesterStart = DateUtils.parseDate(appProperties.getSemesterStartDate());
        int teachingWeek = semesterStart == null ? -1 : DateUtils.teachingWeek(monday, semesterStart);

        List<Map<String, Object>> courseRows = new ArrayList<>();
        for (Course c : courseService.query(userId, null, null)) {
            if (teachingWeek > 0 && !DateUtils.isCourseActiveInWeek(c.getWeeks(), teachingWeek)) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("课程", c.getCourseName());
            row.put("星期", DateUtils.weekDayCn(c.getDayOfWeek()));
            row.put("日期", monday.plusDays(c.getDayOfWeek() - 1L).toString());
            row.put("时间", c.getStartTime() + "-" + c.getEndTime());
            row.put("地点", c.getLocation());
            courseRows.add(row);
        }

        List<Map<String, Object>> todoRows = new ArrayList<>();
        for (Todo t : todoService.query(userId, null,
                monday.atStartOfDay(), sunday.atTime(23, 59, 59), null)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.getId());
            row.put("标题", t.getTitle());
            row.put("截止", t.getDueTime() == null ? "未设置" : t.getDueTime().format(DateUtils.DATETIME_MIN));
            row.put("优先级", t.getPriority());
            row.put("状态", t.getStatus() == 1 ? "已完成" : "未完成");
            todoRows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("周范围", monday + " 至 " + sunday);
        if (teachingWeek > 0) result.put("教学周", teachingWeek);
        else result.put("教学周说明", "尚未配置 SEMESTER_START_DATE，暂不按单双周/周次过滤课程");
        result.put("今天", LocalDate.now().toString());
        result.put("课程", courseRows);
        result.put("本周待办", todoRows);
        return om.writeValueAsString(result);
    }
}
