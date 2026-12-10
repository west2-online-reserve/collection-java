package com.dwa.service;

import com.dwa.model.DivingData;
import com.dwa.model.DivingResult;
import com.dwa.model.Player;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class DataLoader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static DivingData loadData() throws IOException {
        return loadData(Path.of("data.json"));
    }

    public static DivingData loadData(Path path) throws IOException {
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("data.json 不存在: " + path);
        }

        DivingData data;
        try {
            data = MAPPER.readValue(path.toFile(), DivingData.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("data.json 解析失败: " + e.getOriginalMessage(), e);
        }

        validate(data);
        return data;
    }

    private static void validate(DivingData data) {
        if (data == null) {
            throw new IllegalArgumentException("根对象为空");
        }
        if (data.players == null) {
            throw new IllegalArgumentException("缺少 players 字段");
        }
        if (data.results == null) {
            throw new IllegalArgumentException("缺少 results 字段");
        }

        for (int i = 0; i < data.players.size(); i++) {
            Player player = data.players.get(i);
            if (player == null) {
                throw new IllegalArgumentException("players[" + i + "] 为空");
            }
            requireText(player.fullName, "players[" + i + "].fullName");
            requireText(player.gender, "players[" + i + "].gender");
            requireText(player.country, "players[" + i + "].country");
            requireText(player.lastName, "players[" + i + "].lastName");
        }

        for (int i = 0; i < data.results.size(); i++) {
            DivingResult result = data.results.get(i);
            if (result == null) {
                throw new IllegalArgumentException("results[" + i + "] 为空");
            }
            requireText(result.event, "results[" + i + "].event");
            requireText(result.diverName, "results[" + i + "].diverName");
            if (result.rank <= 0) {
                throw new IllegalArgumentException("results[" + i + "].rank 缺失或不合法");
            }
            if (result.totalScore == null || !Double.isFinite(result.totalScore)) {
                throw new IllegalArgumentException("results[" + i + "].totalScore 缺失或不是有限数");
            }
            if (result.scores == null || result.scores.isEmpty()) {
                throw new IllegalArgumentException("results[" + i + "].scores 为空");
            }
            for (int j = 0; j < result.scores.size(); j++) {
                Double score = result.scores.get(j);
                if (score == null || !Double.isFinite(score)) {
                    throw new IllegalArgumentException("results[" + i + "].scores[" + j + "] 为空或不是有限数");
                }
            }
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 为空");
        }
    }
}