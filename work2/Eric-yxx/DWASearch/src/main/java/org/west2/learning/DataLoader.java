package org.west2.learning;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DataLoader {
    private static final ObjectMapper JSON = new ObjectMapper();

    private DataLoader() {}

    public static ContestData read(Path path) throws IOException {
        ContestData data = JSON.readValue(path.toFile(), ContestData.class);
        validate(data);
        return data;
    }

    public static void validate(ContestData data) throws IOException {
        if (data == null || blank(data.source()) || blank(data.capturedAt())
                || data.players() == null || data.players().isEmpty() || data.events() == null) {
            throw new IOException("赛事 JSON 缺少来源、抓取时间、选手或项目");
        }
        validatePlayers(data.players());
        validateEvents(data.events());
    }

    private static void validatePlayers(List<ContestData.Player> players) throws IOException {
        Set<String> names = new HashSet<>();
        for (ContestData.Player player : players) {
            if (player == null || blank(player.fullName()) || blank(player.lastName())
                    || blank(player.gender()) || blank(player.country())) {
                throw new IOException("赛事 JSON 中有不完整的选手记录");
            }
            if (!names.add(player.fullName())) {
                throw new IOException("赛事 JSON 中有重复选手: " + player.fullName());
            }
        }
    }

    private static void validateEvents(Map<String, List<ContestData.Result>> events) throws IOException {
        if (!events.keySet().equals(QueryEngine.EVENT_NAMES)) {
            throw new IOException("赛事 JSON 必须恰好包含八个指定决赛项目");
        }
        for (var event : events.entrySet()) {
            validateEventResults(event.getKey(), event.getValue());
        }
    }

    private static void validateEventResults(String eventName, List<ContestData.Result> results) throws IOException {
        if (results == null || results.isEmpty()) {
            throw new IOException("赛事 JSON 中缺少决赛成绩: " + eventName);
        }
        Set<Integer> ranks = new HashSet<>();
        for (ContestData.Result result : results) {
            if (result == null || blank(result.fullName()) || result.rank() <= 0
                    || result.scores() == null || result.scores().isEmpty() || blank(result.total())) {
                throw new IOException("赛事 JSON 中有不完整的成绩: " + eventName);
            }
            if (!ranks.add(result.rank())) {
                throw new IOException("赛事 JSON 中有重复排名: " + eventName + " / " + result.rank());
            }
            validateScores(eventName, result);
        }
    }

    private static void validateScores(String eventName, ContestData.Result result) throws IOException {
        String context = eventName + " / " + result.fullName();
        try {
            BigDecimal sum = BigDecimal.ZERO;
            for (String score : result.scores()) {
                sum = sum.add(parseScore(score));
            }
            if (sum.compareTo(parseScore(result.total())) != 0) {
                throw new IOException("总分与逐跳得分不一致: " + context);
            }
        } catch (NumberFormatException exception) {
            throw new IOException("赛事 JSON 分数无效: " + context, exception);
        }
    }

    private static BigDecimal parseScore(String value) {
        if (blank(value)) {
            throw new NumberFormatException("分数缺失");
        }
        BigDecimal score = new BigDecimal(value);
        if (score.signum() < 0 || score.scale() > 2) {
            throw new NumberFormatException("分数必须非负，且最多两位小数: " + value);
        }
        return score;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
