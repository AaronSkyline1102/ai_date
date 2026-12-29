package com.example.assistant.controller;

import com.example.assistant.service.FileFormat;
import com.example.assistant.service.FileWriterService;
import com.example.assistant.service.MemoryService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Locale;

@RestController
@RequestMapping("/api/chat")
public class DownloadController {
    private final MemoryService memory;

    public DownloadController(MemoryService memory) {
        this.memory = memory;
    }

    @GetMapping("/download")
    public ResponseEntity<byte[]> download(@RequestParam String sessionId, @RequestParam String format,
                                            @RequestParam(required = false) Long messageId) throws IOException {
        if (sessionId.isBlank() || sessionId.length() > 64) throw new IllegalArgumentException("请选择会话。");
        FileFormat type;
        try {
            type = FileFormat.valueOf(format.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("不支持该文件格式。");
        }
        String text;
        if (messageId == null) {
            var rows = memory.exportHistory(sessionId);
            if (rows.isEmpty()) throw new IllegalArgumentException("没有可导出的消息。");
            StringBuilder log = new StringBuilder("# 对话记录\n");
            for (var row : rows) {
                log.append("\n## ").append("user".equals(row.getRole()) ? "我" : "助手")
                        .append(" · ").append(row.getCreatedAt()).append("\n").append(row.getContent()).append("\n");
            }
            text = log.toString();
        } else {
            text = memory.reply(sessionId, messageId).getContent();
        }
        String name = (messageId == null ? "conversation" : "reply-" + messageId) + "." + type.name().toLowerCase(Locale.ROOT);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(type.mediaType))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(FileWriterService.write(type, text));
    }
}
