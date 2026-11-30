// 采集器入口 —— 从 World Aquatics 官方 API 抓取选手与八项决赛成绩，
// 生成 snapshot/data.json、snapshot/manifest.json 及 raw/ 原始响应留证。
// 只写输出目录，绝不修改 src/data/ 固定数据；查询程序不依赖本模块。
package com.dwa.collector;

import com.dwa.model.DataFile;
import com.dwa.model.Event;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;

public class CollectorMain {

    private static final String COMPETITION_ID = "5019";
    private static final String EVENTS_URL =
            "https://api.worldaquatics.com/fina/competitions/" + COMPETITION_ID + "/events";
    private static final String ATHLETES_URL =
            "https://api.worldaquatics.com/fina/competitions/" + COMPETITION_ID + "/athletes";
    private static final String EVENT_URL_TEMPLATE =
            "https://api.worldaquatics.com/fina/events/%s";

    public static void main(String[] args) {
        Path outDir = Path.of(args.length > 0 ? args[0] : "snapshot");
        try {
            run(outDir);
        } catch (Exception e) {
            System.err.println("采集失败: " + e.getMessage());
            System.exit(1);
        }
    }

    static void run(Path outDir) throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        ApiClient api = new ApiClient();
        Path rawDir = outDir.resolve("raw");
        Files.createDirectories(rawDir);

        String eventsJson = api.get(EVENTS_URL);
        Files.writeString(rawDir.resolve("events.json"), eventsJson, StandardCharsets.UTF_8);
        String athletesJson = api.get(ATHLETES_URL);
        Files.writeString(rawDir.resolve("athletes.json"), athletesJson, StandardCharsets.UTF_8);

        JsonNode eventsRoot = mapper.readTree(eventsJson);
        JsonNode athletesRoot = mapper.readTree(athletesJson);

        DataFile data = new DataFile();
        data.setSchemaVersion(1);
        data.setCompetition(SnapshotTransformer.transformCompetition(eventsRoot, COMPETITION_ID));
        data.setPlayers(SnapshotTransformer.transformPlayers(athletesRoot));

        List<Event> events = SnapshotTransformer.extractTargetEvents(eventsRoot);
        if (events.size() != 8) {
            throw new IllegalStateException("目标项目应为 8 个，实际 " + events.size() + " 个");
        }
        for (Event event : events) {
            String detailJson = api.get(EVENT_URL_TEMPLATE.formatted(event.getEventId()));
            Files.writeString(rawDir.resolve(event.getEventId() + ".json"), detailJson, StandardCharsets.UTF_8);
            SnapshotTransformer.fillFinalResults(event, mapper.readTree(detailJson));
        }
        data.setEvents(events);

        Path dataPath = outDir.resolve("data.json");
        mapper.writeValue(dataPath.toFile(), data);
        String sha256 = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(dataPath)));

        ObjectNode manifest = mapper.createObjectNode();
        manifest.put("schemaVersion", 1);
        manifest.put("retrievedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        ObjectNode source = manifest.putObject("source");
        source.put("provider", "World Aquatics");
        source.put("competitionEndpoint", EVENTS_URL);
        source.put("athletesEndpoint", ATHLETES_URL);
        source.put("eventEndpointTemplate", "https://api.worldaquatics.com/fina/events/{eventId}");
        manifest.putObject("files").putObject("data.json").put("sha256", sha256);
        mapper.writeValue(outDir.resolve("manifest.json").toFile(), manifest);

        System.out.println("快照已生成: " + outDir.toAbsolutePath());
        System.out.println("选手数: " + data.getPlayers().size() + ", 项目数: " + events.size());
        System.out.println("data.json SHA-256: " + sha256);
    }
}