package com.example.assistant.service;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import java.awt.Color;
import java.io.*;
import java.util.*;
import static com.example.assistant.service.StudyDocument.*;

final class StudyPdf {
    private static final float LEFT=48, WIDTH=PDRectangle.A4.getWidth()-2*LEFT, TOP=777, BOTTOM=59;
    private static final Color INK=new Color(0x142F45), TEAL=new Color(0x007875), BLUE=new Color(0x09658D),
            LIGHT=new Color(0xECF5F9), RULE=new Color(0xC2D7E1);
    private final List<PDType0Font> fonts=new ArrayList<>();
    private final Map<Integer,PDType0Font> choices=new HashMap<>();
    private final Map<Part,PDImageXObject> pictures=new IdentityHashMap<>();
    private final PDDocument pdf;
    private final StudyDocument doc;
    private PDPageContentStream g;
    private float y;
    private String section="";

    private StudyPdf(PDDocument pdf, StudyDocument doc) throws IOException {
        this.pdf=pdf;
        this.doc=doc;
        String home=System.getenv().getOrDefault("WINDIR","C:/Windows")+"/Fonts/";
        for (String path : new LinkedHashSet<>(List.of(System.getenv().getOrDefault("APP_PDF_FONT",home+"simfang.ttf"),
                home+"simhei.ttf",home+"times.ttf",home+"seguisym.ttf",home+"arial.ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"))) {
            if (new File(path).isFile()) fonts.add(PDType0Font.load(pdf,new File(path)));
        }
        if (fonts.isEmpty()) throw new IllegalArgumentException("请设置 APP_PDF_FONT 指向中文 TTF 字体。");
    }

    static void write(StudyDocument doc, OutputStream out) throws IOException {
        try (var pdf=new PDDocument()) {
            pdf.getDocumentInformation().setTitle(doc.title);
            var layout=new StudyPdf(pdf,doc);
            try { layout.render(); }
            finally { if(layout.g!=null) layout.g.close(); }
            layout.footers();
            pdf.save(out);
        }
    }

    private PDType0Font font(int cp) throws IOException {
        if(choices.containsKey(cp)) return choices.get(cp);
        for(var f:fonts) {
            try { f.encode(Character.toString(cp)); choices.put(cp,f); return f; }
            catch(IllegalArgumentException ignored) { /* try next embedded font */ }
        }
        choices.put(cp,null);
        return null;
    }

    private void rect(float x,float bottom,float w,float h,Color c) throws IOException {
        g.setNonStrokingColor(c); g.addRect(x,bottom,w,h); g.fill();
    }
    private void print(String text,PDType0Font font,float x,float at,float size,Color color,boolean bold) throws IOException {
        g.setNonStrokingColor(color);
        if (bold) { g.setStrokingColor(color); g.setLineWidth(size*.032f); }
        g.beginText();
        g.setRenderingMode(bold ? RenderingMode.FILL_STROKE : RenderingMode.FILL);
        g.setFont(font,size); g.newLineAtOffset(x,at); g.showText(text); g.endText();
    }

    private record Run(String text,PDType0Font font,Part image,float width,float height) {}
    private static final class Line {
        final List<Run> runs=new ArrayList<>();
        float width,height;
        Line(float size) { height=size*1.60f; }
        void add(Run run) { runs.add(run); width+=run.width; height=Math.max(height,run.height+4); }
    }

    private List<Line> wrap(String text,float size,float width,boolean display) throws IOException {
        List<Line> rows=new ArrayList<>();
        Line line=new Line(size);
        for (Part part:doc.parts(text,display)) {
            if (part.png()!=null) {
                float scale=Math.min(1,Math.min(width/part.width(),600/part.height()));
                float w=part.width()*scale;
                if(line.width+w>width && !line.runs.isEmpty()){rows.add(line);line=new Line(size);}
                line.add(new Run(null,null,part,w,scale*part.height()));
                continue;
            }
            String value=part.text().replace("\t","    ");
            for(int i=0;i<value.length();) {
                int cp=value.codePointAt(i);
                i+=Character.charCount(cp);
                if (cp==0xfe0f || cp==0x200b) continue;
                PDType0Font f=font(cp);
                String glyph=Character.toString(cp);
                if(f==null) {
                    glyph=switch(cp) {
                        case 'ᵀ' -> "^T"; case '⁻' -> "^-"; case '✓','✔' -> "对"; case '✗','✘' -> "错";
                        case '−' -> "-"; default -> String.format("[U+%04X]",cp);
                    };
                    f=font(glyph.codePointAt(0));
                    if(f==null || (cp>=0x3400 && cp<=0x9fff)) throw new IllegalArgumentException("请为 APP_PDF_FONT 配置完整的中文 TTF 字体。");
                }
                float w=f.getStringWidth(glyph)*size/1000;
                if(line.width+w>width && !line.runs.isEmpty()) { rows.add(line); line=new Line(size); }
                line.add(new Run(glyph,f,null,w,size));
            }
        }
        rows.add(line);
        return rows;
    }

    private void paint(Line line,float x,float top,float size,Color color,boolean bold) throws IOException {
        float mid=top-line.height/2;
        for(int i=0;i<line.runs.size();) {
            Run run=line.runs.get(i++);
            if(run.image!=null) {
                if(!pictures.containsKey(run.image))
                    pictures.put(run.image,PDImageXObject.createFromByteArray(pdf,run.image.png(),"formula"));
                g.drawImage(pictures.get(run.image),x,mid-run.height/2,run.width,run.height);
                x+=run.width;
            } else {
                StringBuilder text=new StringBuilder(run.text);
                float w=run.width;
                while(i<line.runs.size() && line.runs.get(i).font==run.font) {
                    Run next=line.runs.get(i++);
                    text.append(next.text); w+=next.width;
                }
                print(text.toString(),run.font,x,mid-size*.34f,size,color,bold);
                x+=w;
            }
        }
    }

    private void page() throws IOException {
        if(g!=null) g.close();
        var page=new PDPage(PDRectangle.A4);
        pdf.addPage(page);
        g=new PDPageContentStream(pdf,page);
        paint(wrap("星序   /   "+doc.title,9,320,false).get(0),LEFT,814,9,INK,true);
        Line label=wrap(section,9,155,false).get(0);
        paint(label,LEFT+WIDTH-label.width,814,9,TEAL,true);
        rect(LEFT,790,WIDTH,1,TEAL);
        y=TOP;
    }
    private void footers() throws IOException {
        int count=pdf.getNumberOfPages();
        for(int i=0;i<count;i++) {
            try(var stream=new PDPageContentStream(pdf,pdf.getPage(i),PDPageContentStream.AppendMode.APPEND,true,true)) {
                g=stream;
                rect(LEFT,47,WIDTH,.65f,RULE);
                paint(wrap("星序   ·   学习资料",9,240,false).get(0),LEFT,40,9,BLUE,false);
                Line label=wrap(String.format("%02d  /  %02d",i+1,count),10,160,false).get(0);
                paint(label,LEFT+WIDTH-label.width,40,10,BLUE,true);
            }
        }
    }

    private void render() throws IOException {
        boolean next=true;
        for(var block:doc.blocks) {
            Kind k=block.kind();
            if(k==Kind.BREAK) {next=true;continue;}
            if(k==Kind.SECTION) section=block.text();
            if(next) {page();next=false;}
            if(k==Kind.TABLE) {
                if(y<BOTTOM+56) page();
                table(block.rows());continue;
            }
            boolean note=k==Kind.NOTE, display=k==Kind.DISPLAY;
            float size=switch(k) {
                case TITLE -> 20; case SECTION -> 15; case QUESTION -> 13; case NOTE -> 10.5f; default -> 11.7f;
            };
            float inset=note?10:k==Kind.SECTION?12:0;
            var lines=wrap(block.text(),size,WIDTH-inset*2,display);
            float gap=block.heading()?7:note?7:2;
            float need=lines.get(0).height+gap+(block.heading()?42:0);
            if(note) need=Math.min(700,lines.stream().map(l->l.height).reduce(0f,Float::sum)+16);
            if(y-need<BOTTOM) page();
            if(y<TOP) y-=gap;
            for(Line line:lines) {
                if(y-line.height-4<BOTTOM) page();
                if(note) {rect(LEFT,y-line.height-3,WIDTH,line.height+6,LIGHT); rect(LEFT,y-line.height-3,2,line.height+6,TEAL);}
                if(k==Kind.SECTION) rect(LEFT,y-line.height+6,3,line.height-12,TEAL);
                paint(line,LEFT+(display?(WIDTH-line.width)/2:inset),y,size,k==Kind.QUESTION?BLUE:INK,block.heading());
                y-=line.height;
            }
            if(note||display) y-=4;
            else if(block.heading()) y-=2;
        }
        if(g==null) page();
    }

    private void table(List<List<String>> rows) throws IOException {
        float w=WIDTH/rows.get(0).size();
        int index=0;
        for(var row:rows) {
            var cells=new ArrayList<List<Line>>();
            int max=1;
            for(String value:row) {
                var lines=wrap(value,10,w-9,false);
                cells.add(lines); max=Math.max(max,lines.size());
            }
            for(int i=0;i<max;i++) {
                float height=19;
                for(var cell:cells) if(cell.size()>i) height=Math.max(height,cell.get(i).height);
                if(y-height-7<BOTTOM) page();
                rect(LEFT,y-height-6,WIDTH,height+6,index==0?INK:index%2==1?LIGHT:Color.WHITE);
                int col=0;
                for(var cell:cells) {
                    if(cell.size()>i) {
                        Line line=cell.get(i);
                        paint(line,LEFT+col*w+(w-line.width)/2,y-3,10,index==0?Color.WHITE:INK,index==0);
                    }
                    col++;
                }
                y-=height+6;
            }
            index++;
        }
        y-=7;
    }
}
