package com.example.assistant.tools;

import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Course;
import com.example.assistant.service.CourseService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;

/** 工具：查课表 */
@Component
public class QueryCoursesTool implements AgentTool {

    private final CourseService courseService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public QueryCoursesTool(CourseService courseService, AppProperties appProperties) {
        this.courseService = courseService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "query_courses";
    }

    @Override
    public String description() {
        return "查询用户的课程表。可以按星期几筛选，也可以按课程名/老师/教室关键词搜索。"
                + "当用户问『周三有课吗』『高数在哪上』『这学期有哪些课』时使用。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> dayOfWeek = new LinkedHashMap<>();
        dayOfWeek.put("type", "integer");
        dayOfWeek.put("description", "星期几，1=周一，2=周二，……，7=周日。不确定就不要传。");

        Map<String, Object> keyword = new LinkedHashMap<>();
        keyword.put("type", "string");
        keyword.put("description", "课程名、老师名或教室的关键词，例如『高数』『张老师』");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("day_of_week", dayOfWeek);
        properties.put("keyword", keyword);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        Integer day = args.hasNonNull("day_of_week") ? args.get("day_of_week").asInt() : null;
        String keyword = args.hasNonNull("keyword") ? args.get("keyword").asText() : null;

        List<Course> courses = courseService.query(appProperties.getDefaultUserId(), day, keyword);
        LocalDate semesterStart = com.example.assistant.common.DateUtils.parseDate(appProperties.getSemesterStartDate());
        int teachingWeek = semesterStart == null ? -1
                : com.example.assistant.common.DateUtils.teachingWeek(LocalDate.now(), semesterStart);
        if (teachingWeek > 0) {
            courses = courses.stream().filter(c -> com.example.assistant.common.DateUtils
                    .isCourseActiveInWeek(c.getWeeks(), teachingWeek)).toList();
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Course c : courses) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("课程", c.getCourseName());
            row.put("星期", c.getDayOfWeek());
            row.put("时间", c.getStartTime() + "-" + c.getEndTime());
            row.put("地点", c.getLocation());
            row.put("老师", c.getTeacher());
            row.put("周次", c.getWeeks());
            rows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", rows.size());
        result.put("courses", rows);
        if (teachingWeek > 0) result.put("teaching_week", teachingWeek);
        if (rows.isEmpty()) {
            result.put("hint", "没有查到符合条件的课程");
        }
        return om.writeValueAsString(result);
    }
}
