package com.example.assistant.service;

import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import java.io.*;
import java.math.BigInteger;
import static com.example.assistant.service.StudyDocument.*;

final class StudyWord {
    private static XWPFRun style(XWPFParagraph p, int size, String color, boolean strong) {
        XWPFRun r=p.createRun();
        r.setFontFamily("Cambria");
        r.setFontFamily(strong?"Microsoft YaHei":"SimSun",XWPFRun.FontCharRange.eastAsia);
        r.setFontSize(size);
        r.setBold(strong);
        r.setColor(color);
        return r;
    }

    private static void content(StudyDocument model,XWPFParagraph p,String text,Kind kind,int maxWidth) throws IOException {
        int size=switch(kind){case TITLE -> 20; case SECTION -> 15; case QUESTION -> 13; case NOTE -> 10;default -> 11;};
        boolean heading=kind==Kind.TITLE||kind==Kind.SECTION||kind==Kind.QUESTION;
        p.setSpacingBefore(heading?90:25);
        p.setSpacingAfter(55);
        p.setSpacingBetween(1.13);
        if(heading) {
            p.setKeepNext(true);
            p.getCTP().getPPr().addNewOutlineLvl().setVal(BigInteger.valueOf(kind.ordinal()));
        }
        if(kind==Kind.DISPLAY) p.setAlignment(ParagraphAlignment.CENTER);
        if(kind==Kind.NOTE) {
            p.setIndentationLeft(130);
            p.getCTP().getPPr().addNewShd().setFill("EAF4F8");
        }
        for(var part:model.parts(text,kind==Kind.DISPLAY)) {
            var r=style(p,size,kind==Kind.QUESTION?"09658D":"19374C",heading);
            if(part.png()==null) {
                r.setText(part.text());
                continue;
            }
            double scale=Math.min(1,Math.min(maxWidth/part.width(),590/part.height()));
            try {
                var picture=r.addPicture(new ByteArrayInputStream(part.png()),Document.PICTURE_TYPE_PNG,
                        "equation.png",Units.toEMU(part.width()*scale),Units.toEMU(part.height()*scale));
                picture.getCTPicture().getNvPicPr().getCNvPr().setDescr(part.text());
                if(kind!=Kind.DISPLAY) r.setTextPosition(-(int)Math.max(0,part.height()*scale-10));
            } catch(org.apache.poi.openxml4j.exceptions.InvalidFormatException ex) { throw new IOException(ex); }
        }
    }

    static void write(StudyDocument model,OutputStream out) throws IOException {
        try(var doc=new XWPFDocument()) {
            var sect=doc.getDocument().getBody().addNewSectPr();
            var page=sect.addNewPgSz();
            page.setW(BigInteger.valueOf(11906));page.setH(BigInteger.valueOf(16838));
            var m=sect.addNewPgMar();
            m.setLeft(BigInteger.valueOf(1120));m.setRight(BigInteger.valueOf(1120));
            m.setTop(BigInteger.valueOf(1300));m.setBottom(BigInteger.valueOf(1200));
            m.setHeader(BigInteger.valueOf(590));m.setFooter(BigInteger.valueOf(590));
            var header=doc.createHeader(HeaderFooterType.DEFAULT).createParagraph();
            header.setBorderBottom(Borders.SINGLE);
            style(header,9,"007875",true).setText("星序   /   "+model.title);
            var footer=doc.createFooter(HeaderFooterType.DEFAULT).createParagraph();
            footer.setAlignment(ParagraphAlignment.RIGHT);
            footer.setBorderTop(Borders.SINGLE);
            style(footer,9,"09658D",false).setText("星序    ·    ");
            footer.getCTP().addNewFldSimple().setInstr("PAGE");
            style(footer,9,"09658D",false).setText("  /  ");
            footer.getCTP().addNewFldSimple().setInstr("NUMPAGES");
            boolean newPage=false;
            for(Block block:model.blocks) {
                if(block.kind()==Kind.BREAK) {newPage=true;continue;}
                if(block.kind()==Kind.TABLE) {
                    var rows=block.rows();
                    int cols=rows.get(0).size();
                    var table=doc.createTable(rows.size(),cols);
                    table.setWidth("100%");
                    table.getRow(0).setRepeatHeader(true);
                    for(int i=0;i<rows.size();i++) for(int c=0;c<cols;c++) {
                        var cell=table.getRow(i).getCell(c);
                        cell.setWidth(Integer.toString(9600/cols));
                        cell.setColor(i==0?"C9E5EE":i%2==1?"ECF5F9":"FFFFFF");
                        var p=cell.getParagraphs().get(0);
                        p.setAlignment(ParagraphAlignment.CENTER);
                        content(model,p,rows.get(i).get(c),Kind.TABLE,450/cols);
                    }
                } else {
                    var p=doc.createParagraph();
                    if(newPage) p.setPageBreak(true);
                    content(model,p,block.text(),block.kind(),470);
                }
                newPage=false;
            }
            doc.write(out);
        }
    }
}
