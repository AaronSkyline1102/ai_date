package com.example.assistant;

import com.example.assistant.config.AppProperties;
import com.example.assistant.config.LlmProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 项目启动类。
 * main 方法运行后，Spring Boot 会：
 * 1) 启动内嵌 Tomcat（默认 8080 端口）
 * 2) 扫描本包及子包下的 @Component/@Service/@RestController，创建对象放进容器
 * 3) 初始化数据库连接池，执行 schema.sql 建表
 */
@SpringBootApplication
@MapperScan("com.example.assistant.mapper")
@EnableConfigurationProperties({LlmProperties.class, AppProperties.class})
@EnableScheduling
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
        System.out.println("\n=====================================================");
        System.out.println("  日程智能管家已启动：http://localhost:8080");
        System.out.println("=====================================================\n");
    }
}
