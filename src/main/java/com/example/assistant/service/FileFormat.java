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

    public String instruction() {
        return "应用会自动生成 " + name() + " 文件并显示下载链接。只回答完整文件正文，不添加寒暄、下载链接或操作说明。"
                + switch (this) {
                    case XLSX -> "输出 Markdown 表格，首行为列名，每条记录占一行。";
                    case PPTX -> "每页以 ## 标题开头，后接简短要点，每页最多五条。";
                    case TXT -> "使用纯文本分段。";
                    default -> "第一行是简短标题，使用 Markdown 标题分节。";
                };
    }
}
