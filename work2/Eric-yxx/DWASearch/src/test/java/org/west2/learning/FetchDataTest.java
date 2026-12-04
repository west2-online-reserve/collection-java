package org.west2.learning;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FetchDataTest {
    private static final Path VERIFIED_ROSTER = Path.of("src/test/resources/roster-5019.txt");

    @ParameterizedTest
    @ValueSource(ints = {403, 429})
    void stopsAfterOneRequestWhenServerRestrictsAccess(int status) throws IOException {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/entries", exchange -> {
            requests.incrementAndGet();
            try {
                exchange.sendResponseHeaders(status, -1);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/entries";
            IOException error = assertThrows(IOException.class, () -> FetchData.download(url));
            assertTrue(error.getMessage().contains("HTTP " + status));
            assertEquals(1, requests.get(), "访问被限制后应立即停止下载");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsBirthYearsFromBothCenturies() throws IOException {
        String extractedPdfText = """
                GBRLAUGHER Jack 30 JAN 1995 3M SM
                CHNLIN Shan 3 AUG 2001 TEF
                USAMcAFEE Sophia 27 DEC 2002 TEF
                """;

        var players = FetchData.parseEntryLines(extractedPdfText);

        assertEquals(3, players.size());
        assertEquals("LAUGHER Jack", players.get(0).fullName());
        assertEquals("MCAFEE Sophia", players.get(2).fullName());
    }

    @Test
    void bundledSnapshotContainsTheCompleteRoster() throws IOException {
        ContestData data = DataLoader.read(Path.of("data.json"));
        Set<String> expected;
        try (Stream<String> lines = Files.lines(VERIFIED_ROSTER, StandardCharsets.UTF_8)) {
            expected = lines.filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
        Set<String> actual = data.players().stream()
                .map(player -> String.join("|", player.fullName(), player.gender(), player.country()))
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(89, expected.size(), "核对基准应有 89 人");
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(actual);
        Set<String> unexpected = new TreeSet<>(actual);
        unexpected.removeAll(expected);
        assertEquals(expected, actual, () -> "缺少 " + missing + "，多出 " + unexpected);
    }
}
