package com.aidocgen.api;

import com.aidocgen.util.AnalysisResult;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * API客户端 — 与AI DocGen后端通信
 */
public class DocGenClient {

    private final OkHttpClient httpClient;
    private final Gson gson;

    public DocGenClient() {
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
        gson = new Gson();
    }

    public interface Callback {
        void onSuccess(AnalysisResult result);
        void onError(String error);
    }

    /**
     * 分析项目
     * @param apiUrl 后端地址 (如 http://192.168.1.100:5000)
     * @param filePath 文件路径（ZIP）
     * @param platform 平台 auto/chrome/android/ios
     * @param format 输出格式 md/html/both
     * @param callback 回调
     */
    public void analyze(String apiUrl, String filePath, String platform,
                        String format, Callback callback) {
        // 读取文件并上传
        java.io.File file = new java.io.File(filePath);
        if (!file.exists()) {
            // 如果是content:// URI，需要特殊处理
            callback.onError("文件不存在: " + filePath + "\n请通过文件选择器选择ZIP文件");
            return;
        }

        RequestBody fileBody = RequestBody.create(file, MediaType.parse("application/zip"));
        MultipartBody.Builder multipartBuilder = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.getName(), fileBody)
                .addFormDataPart("platform", platform);

        Request request = new Request.Builder()
                .url(apiUrl + "/api/analyze")
                .post(multipartBuilder.build())
                .build();

        httpClient.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError("连接失败: " + e.getMessage()
                        + "\n\n请确认:\n1. 后端服务已启动\n2. API地址正确\n3. 手机和服务器在同一网络");
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String body = response.body() != null ? response.body().string() : "";

                if (!response.isSuccessful()) {
                    try {
                        JsonObject json = gson.fromJson(body, JsonObject.class);
                        callback.onError(json.has("error") ? json.get("error").getAsString() : "请求失败");
                    } catch (Exception e) {
                        callback.onError("HTTP " + response.code() + ": " + body.substring(0, Math.min(200, body.length())));
                    }
                    return;
                }

                try {
                    JsonObject json = gson.fromJson(body, JsonObject.class);
                    AnalysisResult result = new AnalysisResult();
                    result.setPlatform(json.has("platform") ? json.get("platform").getAsString() : "unknown");
                    result.setMarkdown(json.has("markdown") ? json.get("markdown").getAsString() : "");
                    result.setHtmlDoc(json.has("html_doc") ? json.get("html_doc").getAsString() : "");
                    result.setAnalysis(json.has("analysis") ? json.get("analysis").toString() : "");
                    callback.onSuccess(result);
                } catch (Exception e) {
                    callback.onError("解析响应失败: " + e.getMessage());
                }
            }
        });
    }

    /**
     * 加载Demo
     */
    public void loadDemo(String apiUrl, Callback callback) {
        Request request = new Request.Builder()
                .url(apiUrl + "/api/demo")
                .get()
                .build();

        httpClient.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError("连接失败: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String body = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful()) {
                    callback.onError("请求失败");
                    return;
                }
                try {
                    JsonObject json = gson.fromJson(body, JsonObject.class);
                    AnalysisResult result = new AnalysisResult();
                    result.setPlatform(json.has("platform") ? json.get("platform").getAsString() : "unknown");
                    result.setMarkdown(json.has("markdown") ? json.get("markdown").getAsString() : "");
                    result.setHtmlDoc(json.has("html_doc") ? json.get("html_doc").getAsString() : "");
                    result.setAnalysis(json.has("analysis") ? json.get("analysis").toString() : "");
                    callback.onSuccess(result);
                } catch (Exception e) {
                    callback.onError("解析失败: " + e.getMessage());
                }
            }
        });
    }
}
