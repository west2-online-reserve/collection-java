package com.dwa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

//定义一个爬虫公共类
public class Crawler {
    public static void main(String[] args) {
        // 1. 8个项目的URL存进数组
        String[] eventUrls = {
            "https://api.worldaquatics.com/fina/events/2b08da89-8232-4ffc-8df3-95865ba41b82", // women 3m springboard
            "https://api.worldaquatics.com/fina/events/581a26af-8e97-427c-9adb-5fdd8f4fc9c1", // women 10m platform
            "https://api.worldaquatics.com/fina/events/61b483ec-4022-4555-9960-fba9cd1d702d", // women 3m synchronised
            "https://api.worldaquatics.com/fina/events/c3cca7c9-5ef7-4a69-a173-82fe75ffcc4b", // women 10m synchronised
            "https://api.worldaquatics.com/fina/events/4c18d241-ad14-436a-bd38-25dfb47f1cb7", // men 3m springboard
            "https://api.worldaquatics.com/fina/events/450a9e84-5db0-40c4-a45c-4c3bb2392f48", // men 10m platform
            "https://api.worldaquatics.com/fina/events/08d17e1c-94c2-4c56-bf2b-603eeba24f8c", // men 3m synchronised
            "https://api.worldaquatics.com/fina/events/f86bd80d-a342-40f7-a521-90a50ad9d5c5"  // men 10m synchronised
        };

        ObjectMapper mapper = new ObjectMapper();
        ArrayNode allPlayers = mapper.createArrayNode();
        ArrayNode allResults = mapper.createArrayNode();
        Set<String> playerKeys = new HashSet<>();
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        int successfulEvents = 0;

        // 2. 循环抓取每一个URL；请求之间留间隔，避免对官方接口形成高频轮询。
        for (int i = 0; i < eventUrls.length; i++) {
            String url = eventUrls[i];
            try {
                if (i > 0) {
                    Thread.sleep(300);
                }
                System.out.println("正在抓取: " + url);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0")
                        .GET()
                        .build();

                HttpResponse<String> response = sendWithRetry(client, request);
                if (response.statusCode() != 200) {
                    System.err.println("抓取失败，状态码: " + response.statusCode());
                    continue;
                }

                JsonNode root = mapper.readTree(response.body());
                String rawName = root.path("DisciplineName").asText();
                String eventName = rawName.toLowerCase(Locale.ROOT)
                        .replace("'s", "")
                        .replace("'", "")
                        .trim();

                JsonNode finalsResults = null;
                for (JsonNode heat : root.path("Heats")) {
                    if ("Finals".equals(heat.path("Name").asText())) {
                        finalsResults = heat.path("Results");
                        break;
                    }
                }
                if (finalsResults == null || !finalsResults.isArray() || finalsResults.isEmpty()) {
                    System.err.println("未找到可用的 Finals 数据: " + url);
                    continue;
                }

                int resultsBefore = allResults.size();
                for (JsonNode result : finalsResults) {
                    String fullName = result.path("FullName").asText();
                    String lastName = result.path("LastName").asText();
                    int rank = result.path("Rank").asInt();
                    String nationality = result.path("NAT").asText();
                    int gender = result.path("Gender").asInt(); // 1 为女子，2 为男子

                    // 先解析成绩；任何一条无法解析时跳过该条，避免一条坏数据毁掉整届数据。
                    List<Double> diveScores = new ArrayList<>();
                    boolean scoreParseFailed = false;
                    for (JsonNode dive : result.path("Dives")) {
                        Double score = parseDouble(dive.path("DivePoints").asText());
                        if (score == null) {
                            scoreParseFailed = true;
                            break;
                        }
                        diveScores.add(score);
                    }
                    Double totalScore = parseDouble(result.path("TotalPoints").asText());
                    if (scoreParseFailed || totalScore == null || diveScores.isEmpty()) {
                        System.err.println("跳过无法解析成绩的选手: " + fullName);
                        continue;
                    }

                    // 判断是单人还是双人项目
                    JsonNode competitors = result.path("Competitors");
                    boolean isSynchronised = competitors.isArray() && competitors.size() > 0;

                    if (isSynchronised) {
                        for (JsonNode competitor : competitors) {
                            addPlayer(allPlayers, playerKeys,
                                    competitor.path("FullName").asText(),
                                    gender,
                                    competitor.path("NAT").asText(),
                                    competitor.path("LastName").asText());
                        }
                    } else {
                        addPlayer(allPlayers, playerKeys, fullName, gender, nationality, lastName);
                    }

                    ObjectNode resultNode = mapper.createObjectNode();
                    resultNode.put("event", eventName);
                    resultNode.put("rank", rank);
                    resultNode.put("diverName", fullName);

                    ArrayNode scoresArray = mapper.createArrayNode();
                    for (Double score : diveScores) {
                        scoresArray.add(score);
                    }
                    resultNode.set("scores", scoresArray);
                    resultNode.put("totalScore", totalScore);
                    allResults.add(resultNode);
                }

                if (allResults.size() == resultsBefore) {
                    System.err.println("Finals 中没有可用成绩: " + url);
                    continue;
                }

                successfulEvents++;
                System.out.println("成功抓取: " + eventName + "，记录数: " + finalsResults.size());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.err.println("抓取被中断: " + url);
                return;
            } catch (Exception e) {
                System.err.println("抓取 " + url + " 发生异常: " + e.getMessage());
            }
        }

        // 3. 只有全部项目都成功时才替换 data.json，避免一次网络失败清空已有数据。
        if (successfulEvents != eventUrls.length) {
            System.err.println("抓取未全部成功 (" + successfulEvents + "/" + eventUrls.length + ")，保留原 data.json");
            return;
        }

        Path target = Paths.get("data.json");
        Path temp = Paths.get("data.json.tmp");
        try {
            ObjectNode finalData = mapper.createObjectNode();
            finalData.set("players", allPlayers);
            finalData.set("results", allResults);
            String finalJson = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(finalData);
            Files.writeString(temp, finalJson, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            System.out.println("========= 全部抓取完成，data.json已更新=========");
        } catch (Exception e) {
            System.err.println("写入 data.json 失败: " + e.getMessage());
            try {
                Files.deleteIfExists(temp);
            } catch (Exception ignored) {
                // 保留原始异常信息
            }
        }
    }

    // 只对 429/5xx 等瞬时失败重试，避免把明确的 4xx 请求错误重复发送
    private static HttpResponse<String> sendWithRetry(HttpClient client, HttpRequest request)
            throws IOException, InterruptedException {
        HttpResponse<String> response = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int code = response.statusCode();
            if (code != 429 && code < 500) {
                return response;
            }
            if (attempt < 3) {
                Thread.sleep(500L * attempt);
            }
        }
        return response;
    }

    private static void addPlayer(ArrayNode players, Set<String> keys,
                                  String fullName, int gender, String country, String lastName) {
        if (fullName == null || fullName.isBlank()
                || country == null || country.isBlank()
                || lastName == null || lastName.isBlank()) {
            return;
        }
        String key = fullName + "\u0000" + country + "\u0000" + gender;
        if (!keys.add(key)) {
            return;
        }
        ObjectNode playerNode = players.addObject();
        playerNode.put("fullName", fullName);
        playerNode.put("gender", gender == 1 ? "Female" : "Male");
        playerNode.put("country", country);
        playerNode.put("lastName", lastName);
    }

    private static Double parseDouble(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            double value = Double.parseDouble(text);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}