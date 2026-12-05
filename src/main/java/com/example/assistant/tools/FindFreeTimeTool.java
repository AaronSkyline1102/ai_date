package com.example.assistant.tools;

import com.example.assistant.common.DateUtils;
import com.example.assistant.config.AppProperties;
import com.example.assistant.entity.Course;
import com.example.assistant.service.CourseService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class FindFreeTimeTool implements AgentTool {

    /** 一天的可安排范围，默认早 8 点到晚 10 点 */
    private static final int DAY_START = 8 * 60;
    private static final int DAY_END = 22 * 60;
    /** 小于这个长度的碎片时间不算空档 */
    private static final int MIN_SLOT_MINUTES = 30;

    private final CourseService courseService;
    private final AppProperties appProperties;
    private final ObjectMapper om = new ObjectMapper();

    public FindFreeTimeTool(CourseService courseService, AppProperties appProperties) {
        this.courseService = courseService;
        this.appProperties = appProperties;
    }

    @Override
    public String name() {
        return "find_free_time";
    }

    @Override
    public String description() {
        return "计算某一天课程之间的空闲时间段（每天按 08:00-22:00 计算，只返回半小时以上的空档）。"
                + "当用户问『我什么时候有空』『周三下午能安排复习吗』，"
                + "或者你要为用户安排学习计划、需要知道哪些时段可用时使用。";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> dayOfWeek = new LinkedHashMap<>();
        dayOfWeek.put("type", "integer");
        dayOfWeek.put("description", "星期几，1=周一 ... 7=周日。不传则返回一整周每天的空档");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("day_of_week", dayOfWeek);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public String execute(JsonNode args) throws Exception {
        String userId = appProperties.getDefaultUserId();
        Integer day = args.hasNonNull("day_of_week") ? args.get("day_of_week").asInt() : null;

        List<Integer> days = new ArrayList<>();
        if (day != null && day >= 1 && day <= 7) {
            days.add(day);
        } else {
            for (int i = 1; i <= 7; i++) {
                days.add(i);
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Integer d : days) {
            List<Course> courses = courseService.query(userId, d, null);
            java.time.LocalDate semesterStart = DateUtils.parseDate(appProperties.getSemesterStartDate());
            int teachingWeek = semesterStart == null ? -1 : DateUtils.teachingWeek(java.time.LocalDate.now(), semesterStart);
            if (teachingWeek > 0) {
                courses = courses.stream().filter(c -> DateUtils.isCourseActiveInWeek(c.getWeeks(), teachingWeek)).toList();
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("星期", DateUtils.weekDayCn(d));
            row.put("空闲时段", freeSlots(courses));
            row.put("总空闲分钟", totalFreeMinutes(courses));
            rows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("说明", "按每天 08:00-22:00 计算，忽略 30 分钟以下的碎片时间；已按当前教学周过滤课程周次");
        result.put("结果", rows);
        return om.writeValueAsString(result);
    }

    /** 核心算法：把课程按开始时间排序，逐个"挖掉"，剩下的就是空档 */
    private List<String> freeSlots(List<Course> courses) {
        List<Course> sorted = new ArrayList<>(courses);
        sorted.sort(Comparator.comparing(c -> toMinutes(c.getStartTime())));

        List<String> slots = new ArrayList<>();
        int cursor = DAY_START;

        for (Course c : sorted) {
            int start = Math.max(DAY_START, Math.min(DAY_END, toMinutes(c.getStartTime())));
            int end = Math.max(start, Math.max(DAY_START, Math.min(DAY_END, toMinutes(c.getEndTime()))));
            if (start - cursor >= MIN_SLOT_MINUTES) {
                slots.add(format(cursor) + "-" + format(start));
            }
            cursor = Math.max(cursor, end);
            if (cursor >= DAY_END) break;
        }
        if (DAY_END - cursor >= MIN_SLOT_MINUTES) {
            slots.add(format(cursor) + "-" + format(DAY_END));
        }
        return slots;
    }

    private int totalFreeMinutes(List<Course> courses) {
        int total = 0;
        for (String slot : freeSlots(courses)) {
            String[] parts = slot.split("-");
            total += toMinutes(parts[1]) - toMinutes(parts[0]);
        }
        return total;
    }

    /** "08:30" -> 510。格式异常时返回 0，不让整个请求崩掉 */
    private int toMinutes(String hhmm) {
        if (hhmm == null || !hhmm.matches("\\d{1,2}:\\d{2}")) {
            throw new IllegalArgumentException("课程时间格式必须为 HH:mm: " + hhmm);
        }
        String[] parts = hhmm.split(":");
        int hour = Integer.parseInt(parts[0]);
        int minute = Integer.parseInt(parts[1]);
        if (hour > 23 || minute > 59) throw new IllegalArgumentException("课程时间超出范围: " + hhmm);
        return hour * 60 + minute;
    }

    private String format(int minutes) {
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }
}
