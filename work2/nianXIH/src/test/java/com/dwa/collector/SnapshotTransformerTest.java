// SnapshotTransformer 离线单元测试 —— 使用真实 API 响应结构的精简 fixture，全程不联网。
package com.dwa.collector;

import com.dwa.model.DataFile;
import com.dwa.model.Event;
import com.dwa.model.Player;
import com.dwa.model.ResultEntry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SnapshotTransformerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode load(String name) throws IOException {
        try (InputStream in = SnapshotTransformerTest.class.getResourceAsStream("/collector/" + name)) {
            assertNotNull(in, "fixture 不存在: " + name);
            return MAPPER.readTree(in);
        }
    }

    @Test
    void playersAreMappedAndSortedByCountryThenLastName() throws IOException {
        List<Player> players = SnapshotTransformer.transformPlayers(load("athletes-sample.json"));

        assertEquals(3, players.size());
        assertEquals("COLE Ellie", players.get(0).getFullName());
        assertEquals("ROUSSEAU Cassiel", players.get(1).getFullName());
        assertEquals("VERZYL Sophia", players.get(2).getFullName());

        Player cole = players.get(0);
        assertEquals("Female", cole.getGender());
        assertEquals("Australia", cole.getCountry());
        assertEquals("AUS", cole.getCountryCode());
        assertEquals("Male", players.get(1).getGender());
    }

    @Test
    void targetEventsAreEightSortedByCommandAndExcludeMixed() throws IOException {
        List<Event> events = SnapshotTransformer.extractTargetEvents(load("events-sample.json"));

        assertEquals(8, events.size());
        assertEquals("result men 10m platform", events.get(0).getCommand());
        assertEquals("result women 3m synchronised", events.get(7).getCommand());
        assertTrue(events.stream().noneMatch(e -> e.getCommand().contains("mixed")));

        Event first = events.get(0);
        assertEquals("450a9e84-5db0-40c4-a45c-4c3bb2392f48", first.getEventId());
        assertEquals("Men", first.getGender());
        assertEquals("10m", first.getDiscipline());
        assertEquals("platform", first.getEventType());
    }

    @Test
    void finalResultsUseFinalsPhaseAndDiveOrder() throws IOException {
        Event event = new Event();
        event.setCommand("result men 10m platform");
        SnapshotTransformer.fillFinalResults(event, load("event-individual-sample.json"));

        List<ResultEntry> results = event.getResults();
        assertEquals(2, results.size());

        ResultEntry bai = results.get(0);
        assertEquals("BAI Yuming", bai.getFullName());
        assertEquals(1, bai.getRank());
        assertEquals("CHN", bai.getCountryCode());
        assertEquals(List.of("81.60", "86.40"), bai.getScores());
        assertEquals("168.00", bai.getTotalPoints());
    }

    @Test
    void synchronisedNamesAreSortedByLastNameAndJoinedWithAmpersand() throws IOException {
        Event event = new Event();
        event.setCommand("result men 10m synchronised");
        SnapshotTransformer.fillFinalResults(event, load("event-synchro-sample.json"));

        assertEquals("YANG Zhihao & ZHAO Renjie", event.getResults().get(0).getFullName());
    }

    @Test
    void missingFinalsPhaseThrows() throws IOException {
        JsonNode detail = MAPPER.readTree("{\"Heats\":[{\"PhaseName\":\"Semifinals\",\"Results\":[]}]}");
        Event event = new Event();
        event.setCommand("result men 10m platform");
        assertThrows(IllegalStateException.class, () -> SnapshotTransformer.fillFinalResults(event, detail));
    }

    @Test
    void competitionKeepsConfiguredIdAndTrimsDates() throws IOException {
        DataFile.Competition c = SnapshotTransformer.transformCompetition(load("events-sample.json"), "5019");

        assertEquals("5019", c.getId());
        assertEquals("World Aquatics Diving World Cup 2026 - Super Final", c.getName());
        assertEquals("2026-05-01", c.getFrom());
        assertEquals("2026-05-03", c.getTo());
    }

    @Test
    void serializedPlayerMatchesFixedDataSchemaWithoutLastName() throws IOException {
        List<Player> players = SnapshotTransformer.transformPlayers(load("athletes-sample.json"));
        JsonNode json = MAPPER.valueToTree(players.get(0));

        assertFalse(json.has("lastName"), "快照 schema 不应包含派生字段 lastName");
        assertEquals(4, json.size());
        assertTrue(json.has("fullName"));
        assertTrue(json.has("gender"));
        assertTrue(json.has("country"));
        assertTrue(json.has("countryCode"));
    }
}