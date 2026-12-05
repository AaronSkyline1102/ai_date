package com.example.assistant.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String defaultUserId = "u001";
    private boolean reminderEnabled = false;
    private String reminderCron = "0 0 8 * * *";
    private String semesterStartDate = "";
}
