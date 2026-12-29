package com.example.assistant.service;

import org.apache.poi.xslf.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class FileWriterService {
    private FileWriterService() {}

    public static byte[] write(FileFormat type, String text) throws IOException {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("没有可用正文。");
        if (text.length() > 500000 && type != FileFormat.TXT && type != FileFormat.MD)
            throw new IllegalArgumentException("内容过长，请用 TXT 或 Markdown 导出完整对话。");
        var out = new ByteArrayOutputStream();
        String[] lines = text.replaceAll("[\\p{Cc}&&[^\\r\\n\\t]]", "").split("\\R");
        switch (type) {
            case TXT, MD -> out.write(("\uFEFF" + text).getBytes(StandardCharsets.UTF_8));
            case DOCX -> StudyWord.write(new StudyDocument(text), out);
            case XLSX -> sheet(lines, out);
            case PPTX -> slides(lines, out);
            case PDF -> StudyPdf.write(new StudyDocument(text), out);
        }
        return out.toByteArray();
    }

    private static String clean(String line) {
        return line.replaceFirst("^#{1,6}\\s+", "").replace("**", "");
    }

    private static void sheet(String[] lines, OutputStream out) throws IOException {
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet("内容");
            sheet.createFreezePane(0, 1);
            var header = book.createCellStyle();
            var bold = book.createFont();
            bold.setBold(true);
            bold.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());
            header.setFont(bold);
            header.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.INDIGO.getIndex());
            header.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
            int index = 0, total = 0;
            for (String raw : lines) {
                String line = raw.strip();
                if (line.isEmpty() || (line.contains("|") && line.matches("[| :\\-]+"))) continue;
                String[] values = line.contains("|") ? line.replaceFirst("^\\|","").replaceFirst("\\|$","").split("\\|",-1)
                        : line.split("\\t",-1);
                if (values.length > 256 || (total += values.length) > 50000)
                    throw new IllegalArgumentException("表格过大，请改用文本导出。");
                var row = sheet.createRow(index++);
                row.setHeightInPoints(24);
                for (int i = 0; i < values.length; i++) {
                    String value = values[i].strip();
                    if (value.length() > 32767) throw new IllegalArgumentException("单元格内容过长，请使用 Word。");
                    var cell = row.createCell(i);
                    cell.setCellValue(value); // 始终作为文本写入，不执行公式
                    if (index == 1 || line.startsWith("#")) cell.setCellStyle(header);
                    int width = 256 * Math.min(84, Math.max(16, value.length()*2+4));
                    if (sheet.getColumnWidth(i) < width) sheet.setColumnWidth(i, width);
                }
            }
            book.write(out);
        }
    }

    private static void label(XSLFSlide slide, String text, int x, int y, int width, int size, Color color) {
        var box = slide.createTextBox();
        box.setAnchor(new Rectangle2D.Double(x, y, width, size * 1.8));
        var run = box.setText(text);
        run.setFontFamily("Microsoft YaHei");
        run.setFontSize((double)size);
        run.setFontColor(color);
        run.setBold(size > 24);
    }

    private static void slides(String[] lines, OutputStream out) throws IOException {
        try (var deck = new XMLSlideShow()) {
            deck.setPageSize(new Dimension(960,540));
            XSLFSlide page = null;
            int row = 0;
            for (String line : lines) {
                if (line.isBlank()) continue;
                boolean title = line.startsWith("#");
                String rest = clean(line).strip();
                if (title) page = null;
                for (int i = 0; i < rest.length();) {
                    if (page == null || row == 8) {
                        if (deck.getSlides().size() >= 150) throw new IllegalArgumentException("超过 150 页，请使用 Word 导出。");
                        page = deck.createSlide();
                        page.getBackground().setFillColor(new Color(0xF5F4FF));
                        label(page, "星序    /    " + deck.getSlides().size(), 48,22,800,14,new Color(0x6352C7));
                        row = 0;
                    }
                    int size = title ? 29 : 20;
                    int end = Math.min(rest.length(), i + (title ? 26 : 38));
                    if (Character.isHighSurrogate(rest.charAt(end-1))) end--;
                    if (end <= i) break;
                    label(page, rest.substring(i,end),48,70+row*56,870,size,new Color(0x29274A));
                    i = end;
                    title = false;
                    row++;
                }
            }
            deck.write(out);
        }
    }

}
