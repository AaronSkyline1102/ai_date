package com.example.assistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class StudyDocumentTest {
    private static final String SAMPLE = """
            # 参考答案与评分细则
            ## 一、速查
            |题号|1|2|
            |---|---|---|
            |答案|✓|×|
            |题号|3|4|
            |---|---|---|
            |答案|C|A|
            [分页]
            ### 22. 逆矩阵（8分）
            结果 A⁻¹，−13，α₁，Aᵀ，λ₂，√，∑，✓，‖Ax‖²。行内 \\(A^{-1}\\)。
            \\[
            \\frac{1}{\\sqrt{2}}\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}
            \\]
            建议评分：计算 6 分，复核 2 分。
            """;

    @Test void pdfHasReadableSignsTablesFormulasAndBreaks() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(new File(System.getenv().getOrDefault("APP_PDF_FONT","C:/Windows/Fonts/simhei.ttf")).isFile());
        try(var pdf=Loader.loadPDF(FileWriterService.write(FileFormat.PDF,SAMPLE))) {
            assertEquals(2,pdf.getNumberOfPages());
            String text=new PDFTextStripper().getText(pdf);
            assertFalse(text.contains("□") || text.contains("[U+") || text.contains("---") || text.contains("\\frac"),text);
            assertTrue(text.contains("−13") && text.contains("✓") && text.contains("建议评分"));
            assertTrue(pdf.getPage(1).getResources().getXObjectNames().iterator().hasNext());
        }
    }

    @Test void docxContainsNativeStructuresAndReadableFallback() throws Exception {
        try(var doc=new XWPFDocument(new ByteArrayInputStream(FileWriterService.write(FileFormat.DOCX,SAMPLE)))) {
            assertEquals(2,doc.getTables().size());
            assertEquals(2,doc.getAllPictures().size());
            assertFalse(doc.getHeaderList().isEmpty());
            assertFalse(doc.getFooterList().isEmpty());
        }
        var model=new StudyDocument("test");
        assertNull(model.parts("\\includegraphics{file}",true).get(0).png());
        assertNotNull(model.parts("\\begin{cases}x=1\\\\y=2\\end{cases}",true).get(0).png());
    }

    @Test void exactChecksDoNotPretendToGradeProofs() {
        assertEquals("证明题", StudyChecks.review("证明题"));
        String review=StudyChecks.review("""
                ### 22. 计算（8分）
                ### 第一步
                建议评分：步骤 3 分，结果 2 分。
                \\[3-2*2+3*(-4)=-13\\]
                \\[0.1+0.2=0.3\\]
                \\[\\begin{vmatrix}1&2\\\\3&4\\end{vmatrix}=2\\]
                \\[\\begin{pmatrix}1&2\\end{pmatrix}\\begin{pmatrix}3\\\\4\\end{pmatrix}=\\begin{pmatrix}10\\end{pmatrix}\\]
                """);
        assertTrue(review.contains("已通过 2 项"),review);
        assertTrue(review.contains("得到 -2") && review.contains("合计 5.0") && review.contains("应为 11"),review);
    }
}
