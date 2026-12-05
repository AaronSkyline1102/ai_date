package com.example.assistant.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


/*时间工具类*/

public class DateUtils {
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DATETIME_MIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final List<DateTimeFormatter> DATETIME_PATTERNS = List.of(
            DATETIME,
            DATETIME_MIN,
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm")
    );

    public static LocalDateTime parseDateTime(String text) {
        if(text == null || text.isBlank()) {
            return null;
        }
        String s = text.trim().replace("T", " ");
        for (DateTimeFormatter f : DATETIME_PATTERNS) {
            try {
                return LocalDateTime.parse(s,f);
            } catch (Exception ignored) {
            }
        }
        LocalDate d = parseDate(s);
        return d == null ? null : d.atTime(23, 59);
    }

    public static LocalDate parseDate(String text) {
        if(text == null || text.isBlank()) {
            return null;
        }
        String s = text.trim();
        if(s.length() > 10) {
            s = s.substring(0,10);
        }
        s = s.replace('/','-');
        try {
            return LocalDate.parse(s, DATE);
        } catch (Exception e) {
                return null;
        }
    }

    public static String weekDayCn(int dayOfWeek) {
        String[] names = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        return dayOfWeek < 1 || dayOfWeek > 7 ? "未知" : names[dayOfWeek];
    }

    /** 解析教学周次，如“1-16周、18周”，判断课程是否在指定教学周开课。空值按每周开课处理。 */
    public static boolean isCourseActiveInWeek(String weeks, int teachingWeek) {
        if (weeks == null || weeks.isBlank()) return true;
        if (teachingWeek < 1) return false;
        String normalized = weeks.replace("第", "").replace("周", "")
                .replace("，", ",").replace("、", ",").replace("；", ",");
        Matcher matcher = Pattern.compile("(\\d+)\\s*(?:-|~|至|到)\\s*(\\d+)|(\\d+)").matcher(normalized);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            int start = matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) : Integer.parseInt(matcher.group(3));
            int end = matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : start;
            if (teachingWeek >= Math.min(start, end) && teachingWeek <= Math.max(start, end)) return true;
        }
        return !found;
    }

    public static int teachingWeek(LocalDate date, LocalDate semesterStartDate) {
        if (date == null || semesterStartDate == null) return -1;
        LocalDate firstMonday = semesterStartDate.minusDays(semesterStartDate.getDayOfWeek().getValue() - 1L);
        long days = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, date);
        if (days < 0) return -1;
        return (int) (days / 7) + 1;
    }

    public static LocalDate mondayOf(int weekOffset) {
        LocalDate today = LocalDate.now();
        return today.minusDays(today.getDayOfWeek().getValue() - 1L).plusWeeks(weekOffset);
    }
}
