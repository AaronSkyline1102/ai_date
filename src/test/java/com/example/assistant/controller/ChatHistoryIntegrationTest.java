package com.example.assistant.controller;

import com.example.assistant.entity.ChatMessageEntity;
import com.example.assistant.mapper.ChatMessageMapper;
import com.example.assistant.service.MemoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;
import org.springframework.test.context.web.ServletTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against a disposable H2 database, without real model requests or user data. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:chat-history-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "llm.mock=true",
        "app.api-token=",
        "app.reminder-enabled=false"
})
@AutoConfigureMockMvc
// These integration tests use real beans and H2, so no Mockito/agent attachment is needed.
@TestExecutionListeners(listeners = {
        ServletTestExecutionListener.class,
        DependencyInjectionTestExecutionListener.class,
        DirtiesContextTestExecutionListener.class
}, mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class ChatHistoryIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private MemoryService memory;
    @Autowired private ChatMessageMapper mapper;

    @Test
    void preferenceSurvivesWindowAndStaysInOneSession() {
        memory.save("a", "user", "记住：周三复习", null);
        for (int i = 0; i < 12; i++) memory.save("a", "assistant", "reply", null);
        org.junit.jupiter.api.Assertions.assertEquals("记住：周三复习", memory.loadHistory("a", 10).get(0).get("content"));
        org.junit.jupiter.api.Assertions.assertTrue(memory.loadHistory("b", 10).isEmpty());
        memory.save("a", "user", "记住：清除", null);
        org.junit.jupiter.api.Assertions.assertEquals(9, memory.loadHistory("a", 10).size());
    }

    @Test
    void documentCannotInvokeScheduleTools() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/chat")
                .contentType("application/json")
                .content("{\"sessionId\":\"doc\",\"message\":\"【附件：a.txt】帮我安排本周计划\"}"))
                .andExpect(jsonPath("$.data.reply", org.hamcrest.Matchers.containsString("已收到文本附件")));
        org.junit.jupiter.api.Assertions.assertEquals(2, mapper.selectCount(null));
        org.junit.jupiter.api.Assertions.assertEquals(2, memory.exportHistory("doc").size());
    }

    @Test
    void missingSessionMustNotDeleteDefaultHistory() throws Exception {
        memory.save("default", "user", "keep", null);
        mvc.perform(delete("/api/chat/history")).andExpect(jsonPath("$.message", is("sessionId 不合法")));
        mvc.perform(delete("/api/chat/history").param("sessionId", ""))
                .andExpect(jsonPath("$.message", is("sessionId 不合法")));
        org.junit.jupiter.api.Assertions.assertEquals(1, memory.history("default").size());
    }

    @Test
    void officeAndPdfUploadsExtractActualText() throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        try (var doc = new org.apache.poi.xwpf.usermodel.XWPFDocument()) {
            doc.createParagraph().createRun().setText("课程计划");
            doc.write(out);
        }
        verifyDocument("计划.docx", out.toByteArray(), "课程计划");
        out.reset();
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            workbook.createSheet().createRow(0).createCell(0).setCellValue("英语课");
            workbook.write(out);
        }
        verifyDocument("课程.xlsx", out.toByteArray(), "英语课");
        out.reset();
        try (var slides = new org.apache.poi.xslf.usermodel.XMLSlideShow()) {
            slides.createSlide().createTextBox().setText("汇报");
            slides.write(out);
        }
        verifyDocument("展示.pptx", out.toByteArray(), "汇报");
        out.reset();
        try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
            workbook.createSheet().createRow(0).createCell(0).setCellValue("history");
            workbook.write(out);
        }
        verifyDocument("course.xls", out.toByteArray(), "history");
        out.reset();
        try (var slides = new org.apache.poi.hslf.usermodel.HSLFSlideShow()) {
            var box = new org.apache.poi.hslf.usermodel.HSLFTextBox();
            box.setText("slides");
            slides.createSlide().addShape(box);
            slides.write(out);
        }
        verifyDocument("slides.ppt", out.toByteArray(), "slides");
        out.reset();
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            var page = new org.apache.pdfbox.pdmodel.PDPage();
            pdf.addPage(page);
            try (var stream = new org.apache.pdfbox.pdmodel.PDPageContentStream(pdf, page)) {
                stream.beginText();
                stream.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(40, 700);
                stream.showText("study plan");
                stream.endText();
            }
            pdf.save(out);
        }
        verifyDocument("plan.pdf", out.toByteArray(), "study plan");
        org.junit.jupiter.api.Assertions.assertEquals(0, mapper.selectCount(null));
    }

    private void verifyDocument(String name, byte[] data, String expected) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/chat/document")
                .file(new org.springframework.mock.web.MockMultipartFile("file", name, "application/octet-stream", data)))
                .andExpect(jsonPath("$.data.text", org.hamcrest.Matchers.containsString(expected)));
    }

    @Test
    void rejectsArchivesAndBrokenDocuments() throws Exception {
        for (String name : java.util.List.of("test.zip", "test.pdf", "test.docx")) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/chat/document")
                    .file(new org.springframework.mock.web.MockMultipartFile("file", name, null, new byte[]{1,2,3})))
                    .andExpect(jsonPath("$.code", is(500)));
        }
    }

    @Test
    void fileRequestProducesDownloadableReplyAndRespectsSession() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/chat")
                .contentType("application/json")
                .content("{\"sessionId\":\"docs\",\"message\":\"帮我生成一份Word文档：周一复习\"}"))
                .andExpect(jsonPath("$.data.toolName", is("local-file:docx")))
                .andExpect(jsonPath("$.data.id").isNumber());
        var id = memory.exportHistory("docs").get(1).getId();
        var request = get("/api/chat/download").param("format","docx").param("sessionId","docs")
                .param("messageId",id.toString());
        byte[] bytes = mvc.perform(request).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition",org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
        verifyDocument("周计划.docx",bytes,"周一复习");
        mvc.perform(get("/api/chat/download").param("format","txt").param("sessionId","other")
                .param("messageId",id.toString())).andExpect(jsonPath("$.code",is(500)));
        memory.clear("docs");
        mvc.perform(request).andExpect(jsonPath("$.code",is(500)));
    }

    @Test
    void fullTranscriptExportsWithoutToolLogs() throws Exception {
        memory.save("logs","user","question",null);
        memory.save("logs","tool","private log","sample");
        memory.save("logs","assistant","answer",null);
        for (String format : java.util.List.of("txt","md","docx","pptx","xlsx")) {
            byte[] bytes = mvc.perform(get("/api/chat/download").param("sessionId","logs").param("format",format))
                    .andReturn().getResponse().getContentAsByteArray();
            String text;
            if (format.equals("txt") || format.equals("md")) {
                text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            } else {
                try (var reader = org.apache.poi.extractor.ExtractorFactory.createExtractor(new java.io.ByteArrayInputStream(bytes))) {
                    text = reader.getText();
                }
            }
            org.junit.jupiter.api.Assertions.assertTrue(text.contains("question") && text.contains("answer") && !text.contains("private log"));
        }
    }

    @Test
    void chinesePdfIsReadableAndPaginated() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(new java.io.File(
                System.getenv().getOrDefault("APP_PDF_FONT","C:/Windows/Fonts/simhei.ttf")).isFile());
        memory.save("pdf","assistant","复习计划\n".repeat(50),null);
        byte[] bytes = mvc.perform(get("/api/chat/download").param("sessionId","pdf").param("format","pdf"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var doc = org.apache.pdfbox.Loader.loadPDF(bytes)) {
            org.junit.jupiter.api.Assertions.assertTrue(doc.getNumberOfPages()>1);
            org.junit.jupiter.api.Assertions.assertTrue(new org.apache.pdfbox.text.PDFTextStripper().getText(doc).contains("复习计划"));
        }
    }

    @Test
    void generatedSpreadsheetUsesCellsNotFormulas() throws Exception {
        var id = memory.save("table","assistant","| 日期 | 任务 |\n|---|---|\n|周一|=1+1|","file:xlsx");
        var bytes = mvc.perform(get("/api/chat/download").param("sessionId","table").param("format","xlsx")
                .param("messageId",id.toString())).andReturn().getResponse().getContentAsByteArray();
        try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            var sheet = book.getSheetAt(0);
            org.junit.jupiter.api.Assertions.assertEquals(2,sheet.getPhysicalNumberOfRows());
            org.junit.jupiter.api.Assertions.assertEquals("=1+1",sheet.getRow(1).getCell(1).getStringCellValue());
        }
    }

    @BeforeEach
    void clearMessages() {
        mapper.delete(null);
    }

    @Test
    void fullExportIncludesMoreThanTwoHundredVisibleMessagesButNotToolLogs() throws Exception {
        for (int i = 0; i < 110; i++) {
            memory.save("long-session", "user", "Question " + i, null);
            memory.save("long-session", "tool", "internal result " + i, "query_todos");
            memory.save("long-session", "assistant", "**Answer " + i + "**", null);
        }

        // Display history stays capped. Export uses all 220 visible messages in their original order.
        mvc.perform(get("/api/chat/history").param("sessionId", "long-session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data", hasSize(200)))
                .andExpect(jsonPath("$.data[?(@.role == 'tool')]", hasSize(0)));

        mvc.perform(get("/api/chat/export").param("sessionId", "long-session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data", hasSize(220)))
                .andExpect(jsonPath("$.data[0].content", is("Question 0")))
                .andExpect(jsonPath("$.data[1].content", is("**Answer 0**")))
                .andExpect(jsonPath("$.data[219].content", is("**Answer 109**")))
                .andExpect(jsonPath("$.data[?(@.role == 'tool')]", hasSize(0)));
    }

    @Test
    void summariesUseFirstQuestionAndVisibleMessageCountWithDeterministicOrdering() throws Exception {
        LocalDateTime timestamp = LocalDateTime.of(2026, 1, 1, 12, 0);
        insert("older", "user", "  First\n   question  ", timestamp);
        insert("older", "tool", "internal", timestamp.plusDays(2));
        insert("older", "assistant", "answer", timestamp);
        insert("latest", "user", "Latest question", timestamp.plusDays(1));
        insert("logs-only", "tool", "orphaned tool log", timestamp.plusDays(3));

        mvc.perform(get("/api/chat/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].sessionId", is("latest")))
                .andExpect(jsonPath("$.data[1].sessionId", is("older")))
                .andExpect(jsonPath("$.data[1].title", is("First question")))
                .andExpect(jsonPath("$.data[1].messageCount", is(2)));
    }

    @Test
    void longTitleIsShortenedAndMissingFirstQuestionGetsFallback() throws Exception {
        LocalDateTime timestamp = LocalDateTime.of(2026, 1, 1, 12, 0);
        insert("long-title", "user", "日".repeat(100), timestamp);
        insert("assistant-only", "assistant", "answer", timestamp.minusDays(1));

        mvc.perform(get("/api/chat/sessions"))
                .andExpect(jsonPath("$.data[0].title", is("日".repeat(48) + "…")))
                .andExpect(jsonPath("$.data[1].title", is("新对话")));
    }

    @Test
    void emptyHistoryAndExportAreEmptyListsAndDeletingClearsSidebarEntry() throws Exception {
        mvc.perform(get("/api/chat/sessions"))
                .andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(get("/api/chat/history").param("sessionId", "missing"))
                .andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(get("/api/chat/export").param("sessionId", "missing"))
                .andExpect(jsonPath("$.data", hasSize(0)));

        memory.save("delete-me", "user", "hello", null);
        mvc.perform(delete("/api/chat/history").param("sessionId", "delete-me"))
                .andExpect(jsonPath("$.code", is(0)));
        mvc.perform(get("/api/chat/sessions"))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void exportRejectsInvalidSessionIdAndUsesBoundParameters() throws Exception {
        memory.save("safe", "user", "private content", null);
        mvc.perform(get("/api/chat/export").param("sessionId", "x".repeat(65)))
                .andExpect(jsonPath("$.code", is(500)))
                .andExpect(jsonPath("$.message", is("sessionId 不合法")));
        mvc.perform(get("/api/chat/export").param("sessionId", "' OR 1=1 --"))
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    private void insert(String sessionId, String role, String content, LocalDateTime createdAt) {
        ChatMessageEntity message = new ChatMessageEntity();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        message.setCreatedAt(createdAt);
        mapper.insert(message);
    }
}
