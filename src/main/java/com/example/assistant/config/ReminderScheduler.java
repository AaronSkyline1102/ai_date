package com.example.assistant.config;

import com.example.assistant.service.DailyBriefService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.reminder-enabled", havingValue = "true")
public class ReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
    private final DailyBriefService dailyBriefService;

    public ReminderScheduler(DailyBriefService dailyBriefService) {
        this.dailyBriefService = dailyBriefService;
    }
    @Scheduled(cron = "${app.reminder-cron}")
    public void pushDailyBrief() {
        try {
            String brief = dailyBriefService.todayBrief();
            log.info("\n==========今日简报==========\n{}=========================\n",brief);
        } catch (Exception e) {
            log.error("生成今日简报失败",e);
        }
    }
}
