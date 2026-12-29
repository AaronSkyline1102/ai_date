package com.example.assistant.controller;

import com.example.assistant.common.Result;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.extractor.ExtractorFactory;
import org.apache.poi.extractor.POITextExtractor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipInputStream;

@RestController
@RequestMapping("/api/chat")
public class DocumentController {
    private static final Set<String> TYPES = Set.of("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx");
    private static final int LIMIT = 12000;

    public record Preview(String text, boolean truncated) {}

    @PostMapping("/document")
    public Result<Preview> extract(@RequestParam("file") MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || !name.contains(".") || file.isEmpty()) return Result.fail("请选择非空文档。");
        String type = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!TYPES.contains(type)) return Result.fail("仅支持 PDF、Word、Excel 和 PowerPoint 文档。");
        if (file.getSize() > 5 * 1024 * 1024) return Result.fail("文档不能超过 5 MB。");
        try {
            byte[] bytes = file.getBytes();
            String text = type.equals("pdf") ? pdf(bytes) : office(bytes, type);
            text = text.replace("\u0000", "").strip();
            if (text.isBlank()) return Result.fail("没有可提取的文字，请使用带文字层的文档。");
            int end = Math.min(text.length(), LIMIT);
            if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
            return Result.ok(new Preview(text.substring(0, end), end < text.length()));
        } catch (Exception e) {
            return Result.fail("无法解析。请检查格式、密码和文档完整性，PDF 最多 100 页。");
        }
    }

    private String pdf(byte[] bytes) throws IOException {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.isEncrypted() || doc.getNumberOfPages() > 100) throw new IOException();
            return new PDFTextStripper().getText(doc);
        }
    }

    private String office(byte[] bytes, String type) throws IOException {
        // 先检查 Office 容器的实际展开量和文档类型，不在磁盘解包。
        if (type.endsWith("x")) {
            String main = switch (type) {
                case "docx" -> "word/document.xml";
                case "xlsx" -> "xl/workbook.xml";
                default -> "ppt/presentation.xml";
            };
            boolean found = false;
            try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
                byte[] buffer = new byte[8192];
                int count = 0, total = 0;
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (++count > 1500) throw new IOException();
                    if (main.equals(entry.getName())) found = true;
                    int n;
                    while ((n = zip.read(buffer)) != -1) {
                        if ((total += n) > 32 * 1024 * 1024) throw new IOException();
                    }
                }
            }
            if (!found) throw new IOException();
        } else if (org.apache.poi.poifs.filesystem.FileMagic.valueOf(bytes)
                != org.apache.poi.poifs.filesystem.FileMagic.OLE2) {
            throw new IOException();
        }
        try (POITextExtractor extractor = ExtractorFactory.createExtractor(new ByteArrayInputStream(bytes))) {
            return extractor.getText();
        }
    }
}
