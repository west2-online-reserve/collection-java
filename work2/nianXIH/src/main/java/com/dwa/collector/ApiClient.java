// 采集器 HTTP 客户端 —— 仅采集器使用，查询核心不依赖此类。
// 合规要求：10 秒超时、请求间隔至少 1 秒、失败最多重试 3 次、正常 User-Agent，不绕过访问控制。
package com.dwa.collector;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class ApiClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final long REQUEST_INTERVAL_MS = 1000;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private long lastRequestAt;

    public String get(String url) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            throttle();
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(10))
                        .header("User-Agent", "DWASearch-Collector/1.0 (student learning project)")
                        .header("Accept", "application/json")
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    return response.body();
                }
                last = new IOException("HTTP " + response.statusCode() + " for " + url);
            } catch (IOException e) {
                last = e;
            }
            if (attempt < MAX_ATTEMPTS) {
                Thread.sleep(2000L * attempt);
            }
        }
        throw new IOException("重试 " + MAX_ATTEMPTS + " 次后仍失败: " + url, last);
    }

    private void throttle() throws InterruptedException {
        long wait = lastRequestAt + REQUEST_INTERVAL_MS - System.currentTimeMillis();
        if (wait > 0) {
            Thread.sleep(wait);
        }
        lastRequestAt = System.currentTimeMillis();
    }
}