package com.example.assistant.service;

import java.util.regex.Pattern;

public enum FileFormat {
    DOCX("word(?![a-z])|docx?|文档|文件", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("excel|xlsx?|表格", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PPTX("pptx?|powerpoint|幻灯片|演示文稿", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    PDF("pdf", "application/pdf"),
    TXT("txt|纯文本", "text/plain;charset=UTF-8"),
    MD("markdown|\\.md\\b|md格式", "text/markdown;charset=UTF-8");

    private final Pattern names;
    public final String mediaType;

    FileFormat(String names, String mediaType) {
        this.names = Pattern.compile(names, Pattern.CASE_INSENSITIVE);
        this.mediaType = mediaType;
    }

    public static FileFormat requested(String input) {
        String question = input.split("\n\n--- 文件正文 ---", 2)[0].replaceFirst("^【附件：[^\\n]*】\\n", "");
        var action = Pattern.compile("生成|制作|做一|做个|写一|导出|整理成|保存为|转成|转换为|下载|输出为").matcher(question);
        if (!action.find()) return null;
        String target = question.substring(action.end()).split("[：:\\n]", 2)[0];
        if (target.length() > 150) target = target.substring(0, 150);
        for (FileFormat format : new FileFormat[]{PDF, XLSX, PPTX, MD, TXT, DOCX}) {
            if (format.names.matcher(target).find()) return format;
        }
        return null;
    }

    public String instruction(String request) {
        String question = request.split("\n\n--- 文件正文 ---",2)[0];
        boolean answers = !question.contains("【模拟试卷】") && question.matches("(?s).*(参考答案|评分细则|解答试卷|试卷答案|解析试卷|试卷解析|答案模板).*");
        boolean exam = !answers && question.matches("(?s).*(模拟卷|试卷|出题|测验卷|考试卷).*");
        String layout = """
                使用 # 文档题名、## 章节、### 小标题。单独一行的 [分页] 在新主题前换页，不要连续分页。
                数学内容必须使用 LaTeX 定界符，行内 \\(...\\)，独立公式 \\[...\\]，矩阵和增广矩阵用 pmatrix 或 array。
                不用纯文本方括号模拟矩阵，不用 Unicode 上下标拼凑复杂公式。复核或警示段以“复核：”开头。
                """;
        if (answers) layout += """
                参考答案与评分细则模板。保留原题号、分值、条件和小问。第一页给出客观题速查表和各大题关键结果及分值表。
                用带首尾竖线的 Markdown 表格，表格之间空一行。详解从新页开始，按题型分节，合理分页。
                解答题标题如 ### 22. 逆矩阵与矩阵方程（8分）。列出思路、关键步骤、结论、代回验算和等价解法。
                每道解答题末单独一行“建议评分：第一步 2 分，第二步 3 分，结论 3 分。”按题设分配且加总须等于题分。
                适用时单独列出数值核验等式，如 \\[3-4-12=-13\\]，小型整数矩阵可列乘积等式或 vmatrix 行列式等式。
                题干有残缺符号时标为待核对，禁止杜撰缺失条件和答案。没有原卷分值时明确写“建议分值”。
                """;
        else if (exam) layout += """
                试卷模板。首页写题名、建议时长、满分和姓名学号栏，给出核分表。各题型标明题数与分值，连续编号。
                选择题列出不同选项，填空题留空，解答题标注小问分值。除非明确要求，不附答案或提示。
                """;
        return instruction() + ((this==PDF || this==DOCX || this==MD) ? layout : "");
    }

    private String instruction() {
        return "应用会自动生成 " + name() + " 文件并显示下载链接。只回答完整文件正文，不添加寒暄、下载链接或操作说明。"
                + switch (this) {
                    case XLSX -> "输出 Markdown 表格，首行为列名，每条记录占一行。";
                    case PPTX -> "每页以 ## 标题开头，后接简短要点，每页最多五条。";
                    case TXT -> "使用纯文本分段。";
                    default -> "第一行是简短标题，使用 Markdown 标题分节。";
                };
    }
}
