// 采集器纯转换逻辑 —— 将 World Aquatics API 原始 JSON 转换为固定数据包 schema，
// 不发起网络请求、不读写文件，可用离线 fixture 独立测试。
package com.dwa.collector;

import com.dwa.model.DataFile;
import com.dwa.model.Event;
import com.dwa.model.Player;
import com.dwa.model.ResultEntry;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class SnapshotTransformer {

    private SnapshotTransformer() {}

    public static DataFile.Competition transformCompetition(JsonNode eventsRoot, String competitionId) {
        DataFile.Competition c = new DataFile.Competition();
        c.setId(competitionId);
        c.setName(eventsRoot.path("Name").asText());
        c.setFrom(eventsRoot.path("From").asText().substring(0, 10));
        c.setTo(eventsRoot.path("To").asText().substring(0, 10));
        return c;
    }

    public static List<Player> transformPlayers(JsonNode athletesRoot) {
        List<Player> players = new ArrayList<>();
        for (JsonNode country : athletesRoot) {
            for (JsonNode p : country.path("Participations")) {
                Player player = new Player();
                player.setFullName(p.path("PreferredLastName").asText() + " " + p.path("PreferredFirstName").asText());
                player.setGender(p.path("Gender").asInt() == 1 ? "Female" : "Male");
                player.setCountry(country.path("CountryName").asText());
                player.setCountryCode(country.path("CountryCode").asText());
                players.add(player);
            }
        }
        players.sort(Comparator.comparing(Player::getCountry).thenComparing(Player::getLastName));
        return players;
    }

    public static List<Event> extractTargetEvents(JsonNode eventsRoot) {
        List<Event> events = new ArrayList<>();
        for (JsonNode sport : eventsRoot.path("Sports")) {
            for (JsonNode d : sport.path("DisciplineList")) {
                String gender = d.path("Gender").asText();
                String eventType = eventTypeOf(d.path("Code").asText());
                if (eventType == null || !(gender.equals("Men") || gender.equals("Women"))) continue;
                Event event = new Event();
                event.setEventId(d.path("Id").asText());
                event.setGender(gender);
                event.setDiscipline(d.path("Name").asText());
                event.setEventType(eventType);
                event.setCommand("result " + gender.toLowerCase(Locale.ROOT) + " " + event.getDiscipline() + " " + eventType);
                events.add(event);
            }
        }
        events.sort(Comparator.comparing(Event::getCommand));
        return events;
    }

    public static void fillFinalResults(Event event, JsonNode detailRoot) {
        JsonNode finals = null;
        for (JsonNode heat : detailRoot.path("Heats")) {
            if ("Finals".equals(heat.path("PhaseName").asText())) {
                finals = heat;
                break;
            }
        }
        if (finals == null) {
            throw new IllegalStateException("响应缺少 Finals 阶段: " + event.getCommand());
        }
        List<ResultEntry> results = new ArrayList<>();
        for (JsonNode r : finals.path("Results")) {
            ResultEntry entry = new ResultEntry();
            entry.setFullName(resultName(r));
            entry.setRank(r.path("Rank").asInt());
            entry.setCountryCode(r.path("NAT").asText());
            List<JsonNode> dives = new ArrayList<>();
            r.path("Dives").forEach(dives::add);
            dives.sort(Comparator.comparingInt(d -> d.path("DiveOrder").asInt()));
            entry.setScores(dives.stream().map(d -> d.path("DivePoints").asText()).toList());
            entry.setTotalPoints(r.path("TotalPoints").asText());
            results.add(entry);
        }
        results.sort(Comparator.comparingInt(ResultEntry::getRank));
        event.setResults(results);
    }

    private static String eventTypeOf(String disciplineCode) {
        return switch (disciplineCode) {
            case "002" -> "springboard";
            case "003" -> "platform";
            case "202", "203" -> "synchronised";
            default -> null;
        };
    }

    private static String resultName(JsonNode result) {
        JsonNode competitors = result.path("Competitors");
        if (competitors.isArray() && !competitors.isEmpty()) {
            List<JsonNode> list = new ArrayList<>();
            competitors.forEach(list::add);
            list.sort(Comparator.comparing(c -> c.path("LastName").asText()));
            return list.stream().map(c -> c.path("FullName").asText()).collect(Collectors.joining(" & "));
        }
        return result.path("FullName").asText();
    }
}