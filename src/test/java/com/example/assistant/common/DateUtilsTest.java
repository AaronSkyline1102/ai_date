package com.example.assistant.common;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class DateUtilsTest {
    @Test void parsesWeekRangesAndSingles() {
        assertTrue(DateUtils.isCourseActiveInWeek("1-2周,9-10周", 1));
        assertTrue(DateUtils.isCourseActiveInWeek("1-2周,9-10周", 10));
        assertFalse(DateUtils.isCourseActiveInWeek("1-2周,9-10周", 3));
        assertTrue(DateUtils.isCourseActiveInWeek("第3周、5周", 5));
    }

    @Test void calculatesTeachingWeekFromSemesterMonday() {
        LocalDate start = LocalDate.of(2026, 9, 7);
        assertEquals(1, DateUtils.teachingWeek(start, start));
        assertEquals(2, DateUtils.teachingWeek(start.plusDays(7), start));
        assertEquals(-1, DateUtils.teachingWeek(start.minusDays(1), start));
    }
}
