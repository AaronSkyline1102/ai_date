package com.example.assistant.service;

import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** Common block model for PDF and Word. No remote assets or external TeX processes. */
final class StudyDocument {
    enum Kind { TITLE, SECTION, QUESTION, TEXT, NOTE, DISPLAY, TABLE, BREAK }
    record Block(Kind kind, String text, List<List<String>> rows) {
        Block(Kind kind, String text) { this(kind, text, List.of()); }
        boolean heading() { return kind == Kind.TITLE || kind == Kind.SECTION || kind == Kind.QUESTION; }
    }
    record Part(String text, byte[] png, float width, float height) {
        Part(String text) { this(text,null,0,0); }
    }
    final List<Block> blocks = new ArrayList<>();
    String title = "星序学习资料";
    private final Map<String,Part> images = new HashMap<>();
    private long pixels;
    private static final Pattern INLINE = Pattern.compile("\\\\\\((.+?)\\\\\\)|\\$(?!\\$)([^$\\n]+)\\$|\\\\\\[(.+?)\\\\\\]");
    private static final Pattern COMMAND = Pattern.compile("\\\\([a-zA-Z]+|.)");
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(("""
            frac dfrac tfrac sqrt binom left right begin end displaystyle textstyle limits nolimits
            sum prod int iint oint lim min max inf sup sin cos tan cot log ln exp det dim rank ker gcd
            pm mp times div cdot cdots dots ldots vdots ddots infty partial nabla pi vec hat bar overline
            underline tilde widehat widetilde perp parallel angle top bot circ ast star degree prime
            neq ne eq equiv sim simeq approx le ge leq geq lt gt in notin subset subseteq supset supseteq
            cup cap emptyset forall exists neg land lor implies iff to mapsto rightarrow leftarrow
            Rightarrow Leftarrow Leftrightarrow longrightarrow Longrightarrow xrightarrow
            lvert rvert vert Vert lVert rVert mid lbrace rbrace langle rangle floor lfloor rfloor
            mathbb mathrm mathbf mathcal mathit mathsf operatorname boldsymbol text underbrace overbrace
            quad qquad big Big bigg Bigg boxed pmatrix matrix bmatrix cases aligned
            alpha beta gamma delta epsilon varepsilon zeta eta theta vartheta iota kappa lambda mu nu xi
            omicron rho sigma tau upsilon phi varphi chi psi omega Gamma Delta Theta Lambda Xi Pi Sigma Upsilon Phi Psi Omega
            """).strip().split("\\s+")));
    private static final Pattern ENV = Pattern.compile("\\\\(?:begin|end)\\{([^}]+)}");
    private static final Set<String> ENVS = Set.of("matrix","pmatrix","bmatrix","vmatrix","Vmatrix","cases","aligned","array","gathered","split");

    StudyDocument(String source) {
        String[] lines = source.replaceAll("[\\p{Cc}&&[^\\r\\n\\t]]","").split("\\R");
        boolean code = false;
        for (int i=0; i<lines.length; i++) {
            String line = lines[i].strip();
            if (line.startsWith("\u0060\u0060\u0060")) { code = !code; continue; }
            if (code) { blocks.add(new Block(Kind.TEXT, lines[i])); continue; }
            if (line.isBlank() || line.equals("---")) continue;
            if (line.equals("[分页]") || line.equals("\\pagebreak")) {
                blocks.add(new Block(Kind.BREAK,"")); continue;
            }
            if (line.startsWith("|") && i+1 < lines.length && lines[i+1].strip().matches("\\|[| :\\-]+\\|")) {
                var rows = new ArrayList<List<String>>();
                rows.add(cells(line));
                i++;
                while (i+1 < lines.length && lines[i+1].strip().startsWith("|")) {
                    if (i+2<lines.length && lines[i+2].strip().matches("\\|[| :\\-]+\\|")) break;
                    rows.add(cells(lines[++i].strip()));
                }
                int n = rows.get(0).size();
                if (n > 0 && n <= 12 && rows.stream().allMatch(r -> r.size()==n))
                    blocks.add(new Block(Kind.TABLE,"",rows));
                else for (var row:rows) blocks.add(new Block(Kind.TEXT,String.join(" | ",row)));
                continue;
            }
            if (line.startsWith("\\[") || line.startsWith("$$")) {
                String close = line.startsWith("$$") ? "$$" : "\\]";
                StringBuilder formula = new StringBuilder(line.substring(2));
                while (formula.indexOf(close)<0 && i+1<lines.length && formula.length()<4096)
                    formula.append(' ').append(lines[++i].strip());
                int end = formula.indexOf(close);
                if (end >= 0) {
                    blocks.add(new Block(Kind.DISPLAY,formula.substring(0,end).strip()));
                    String tail = formula.substring(end+2).strip();
                    if (!tail.isBlank()) blocks.add(new Block(Kind.TEXT,tail));
                } else blocks.add(new Block(Kind.TEXT,line.substring(0,2)+formula));
                continue;
            }
            line = line.replace("**","");
            Kind kind = Kind.TEXT;
            if (line.startsWith("# ") || (blocks.isEmpty() && line.length()<55 && line.matches(".*(试卷|参考答案|评分细则|模拟卷|练习题)$"))) kind=Kind.TITLE;
            else if (line.startsWith("## ") || line.matches("^[一二三四五六七八九十]+、.{1,45}")) kind=Kind.SECTION;
            else if (line.matches("^#{3,6} .*") || line.matches("^第?\\d{1,3}[.、．题]\\s*.{1,32}\\d+\\s*分.*")) kind=Kind.QUESTION;
            else if (line.matches("^(>|评分细则|建议评分|评分标准|验算|复核|注意|易错点|提示|核分).*")) kind=Kind.NOTE;
            line=line.replaceFirst("^#{1,6}\\s+|^>\\s*","");
            if (kind==Kind.TITLE && blocks.isEmpty()) title=line;
            blocks.add(new Block(kind,line));
        }
        if (blocks.isEmpty()) throw new IllegalArgumentException("文档没有可排版的内容。");
    }

    private static List<String> cells(String row) {
        return Arrays.stream(row.replaceFirst("^\\|","").replaceFirst("\\|$","").split("\\|",-1))
                .map(s -> s.strip().replace("**","")).toList();
    }

    List<Part> parts(String text, boolean display) throws IOException {
        if (display) return List.of(math(text,true));
        var parts = new ArrayList<Part>();
        var matcher = INLINE.matcher(text);
        int pos=0;
        while(matcher.find()) {
            if (pos<matcher.start()) parts.add(new Part(text.substring(pos,matcher.start())));
            String source=matcher.group();
            int trim=source.startsWith("$") ? 1 : 2;
            parts.add(math(source.substring(trim,source.length()-trim),false));
            pos=matcher.end();
        }
        if (pos<text.length()) parts.add(new Part(text.substring(pos)));
        return parts;
    }

    private static boolean permitted(String source) {
        if(source.length()>2500 || source.contains("^^") || source.contains("%") || source.contains("#")) return false;
        var command=COMMAND.matcher(source);
        while(command.find()) {
            String name=command.group(1);
            if (!ALLOWED.contains(name) && !(name.length()==1 && "\\,;:! |{}[]_".contains(name))) return false;
        }
        var env=ENV.matcher(source);
        while(env.find()) if(!ENVS.contains(env.group(1))) return false;
        int depth=0;
        for(char c:source.toCharArray()) {
            if(c=='{' && ++depth>30) return false;
            if(c=='}' && --depth<0) return false;
        }
        return depth==0;
    }

    private Part math(String source, boolean display) throws IOException {
        String key=(display?"D":"I")+source;
        if(images.containsKey(key)) return images.get(key);
        // Preserve unsupported source verbatim; never guess a missing mathematical symbol.
        if(!permitted(source) || source.isBlank()) return new Part(source);
        try {
            var icon=new TeXFormula(source).createTeXIcon(display?TeXConstants.STYLE_DISPLAY:TeXConstants.STYLE_TEXT,display?54:47);
            int w=icon.getIconWidth(), h=icon.getIconHeight();
            if(w<=0 || h<=0 || w>9000 || h>4200 || (long)w*h>6000000) return new Part(source);
            if((pixels+=(long)w*h)>90000000) throw new IOException("公式过多，请分段导出。");
            var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            var graphics=image.createGraphics();
            try {
                icon.setForeground(new Color(0x19374C));
                icon.paintIcon(null,graphics,0,0);
            } finally { graphics.dispose(); }
            var out=new ByteArrayOutputStream();
            ImageIO.write(image,"png",out);
            var part=new Part(source,out.toByteArray(),w/4f,h/4f);
            images.put(key,part);
            return part;
        } catch (RuntimeException ex) {
            return new Part(source);
        }
    }
}
