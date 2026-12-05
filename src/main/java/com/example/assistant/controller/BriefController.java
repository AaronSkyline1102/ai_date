package com.example.assistant.controller;

import com.example.assistant.common.Result;
import com.example.assistant.service.DailyBriefService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/* 今日简报接口 */
@RestController
@RequestMapping("/api/brief")
public class BriefController {

    private final DailyBriefService dailyBriefService;

    public BriefController(DailyBriefService dailyBriefService) {
        this.dailyBriefService = dailyBriefService;
    }

    @GetMapping("/today")
    public Result<String> today() {
        return Result.ok(dailyBriefService.todayBrief());
    }
}
