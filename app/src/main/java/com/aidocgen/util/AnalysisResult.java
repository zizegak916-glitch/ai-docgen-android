package com.aidocgen.util;

/**
 * 分析结果数据类
 */
public class AnalysisResult {
    private String platform;
    private String markdown;
    private String htmlDoc;
    private String analysis;

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getMarkdown() { return markdown; }
    public void setMarkdown(String markdown) { this.markdown = markdown; }

    public String getHtmlDoc() { return htmlDoc; }
    public void setHtmlDoc(String htmlDoc) { this.htmlDoc = htmlDoc; }

    public String getAnalysis() { return analysis; }
    public void setAnalysis(String analysis) { this.analysis = analysis; }
}
