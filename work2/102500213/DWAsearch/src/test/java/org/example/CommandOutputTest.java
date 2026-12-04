package org.example;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CommandOutputTest {

    private Player player(String fullName, boolean female, String country) {
        Player p = new Player();
        p.setFullName(fullName);
        p.setGender(female);
        p.setCountry(country);
        return p;
    }

    private Result result(String fullName, int rank, List<String> scores, String totalPoints) {
        Result r = new Result();
        r.setFullName(fullName);
        r.setRank(rank);
        r.setScores(scores);
        r.setTotalPoints(totalPoints);
        return r;
    }

    private Data buildRealData() {
        Data data = new Data();

        List<Player> playerList = new ArrayList<>(List.of(
                player("KEENEY Maddison", true, "Australia"),
                player("CULLEN Matt", false, "Canada"),
                player("CHEN Jia", true, "People's Republic of China"),
                player("KNIGHT Kyndal", true, "United States of America")
        ));
        data.setPlayers(playerList);

        Final wnSpringboard = new Final();
        wnSpringboard.setDisciplineName("Women's 3m Springboard");

        wnSpringboard.getResults().add(result(
                "CHEN Jia", 1,
                List.of("73.50", "74.40", "76.50", "72.00", "78.00"),
                "374.40"
        ));
        wnSpringboard.getResults().add(result(
                "CHEN Yiwen", 2,
                List.of("69.00", "72.00", "76.50", "79.05", "76.50"),
                "373.05"
        ));
        wnSpringboard.getResults().add(result(
                "KEENEY Maddison", 3,
                List.of("66.00", "49.50", "67.50", "74.40", "81.60"),
                "339.00"
        ));
        wnSpringboard.getResults().add(result(
                "KOLOI Alysha", 4,
                List.of("67.50", "65.10", "40.50", "58.50", "63.00"),
                "294.60"
        ));

        data.getFinals().add(wnSpringboard);
        return data;
    }

    @Test
    void players_only_should_match_exact_output() {
        QueryEngine engine = new QueryEngine();
        String actual = engine.runQuery(List.of("players"), buildRealData());

        String expected =
                "Full Name:KEENEY Maddison\nGender:Female\nCountry:Australia\n-----\n" +
                        "Full Name:CULLEN Matt\nGender:Male\nCountry:Canada\n-----\n" +
                        "Full Name:CHEN Jia\nGender:Female\nCountry:People's Republic of China\n-----\n" +
                        "Full Name:KNIGHT Kyndal\nGender:Female\nCountry:United States of America\n-----\n";

        assertEquals(expected, actual);
    }

    @Test
    void result_command_should_match_exact_output() {
        QueryEngine engine = new QueryEngine();
        String actual = engine.runQuery(
                List.of("result women 3m springboard"), buildRealData()
        );

        String expected =
                "Full Name:CHEN Jia\nRank:1\nScore:73.50 + 74.40 + 76.50 + 72.00 + 78.00 = 374.40\n-----\n" +
                        "Full Name:CHEN Yiwen\nRank:2\nScore:69.00 + 72.00 + 76.50 + 79.05 + 76.50 = 373.05\n-----\n" +
                        "Full Name:KEENEY Maddison\nRank:3\nScore:66.00 + 49.50 + 67.50 + 74.40 + 81.60 = 339.00\n-----\n" +
                        "Full Name:KOLOI Alysha\nRank:4\nScore:67.50 + 65.10 + 40.50 + 58.50 + 63.00 = 294.60\n-----\n";

        assertEquals(expected, actual);
    }

    @Test
    void players_then_result_should_match_exact_combined_output() {
        QueryEngine engine = new QueryEngine();
        String actual = engine.runQuery(
                List.of("players", "result women 3m springboard"), buildRealData()
        );

        String expected =
                "Full Name:KEENEY Maddison\nGender:Female\nCountry:Australia\n-----\n" +
                        "Full Name:CULLEN Matt\nGender:Male\nCountry:Canada\n-----\n" +
                        "Full Name:CHEN Jia\nGender:Female\nCountry:People's Republic of China\n-----\n" +
                        "Full Name:KNIGHT Kyndal\nGender:Female\nCountry:United States of America\n-----\n" +
                        "Full Name:CHEN Jia\nRank:1\nScore:73.50 + 74.40 + 76.50 + 72.00 + 78.00 = 374.40\n-----\n" +
                        "Full Name:CHEN Yiwen\nRank:2\nScore:69.00 + 72.00 + 76.50 + 79.05 + 76.50 = 373.05\n-----\n" +
                        "Full Name:KEENEY Maddison\nRank:3\nScore:66.00 + 49.50 + 67.50 + 74.40 + 81.60 = 339.00\n-----\n" +
                        "Full Name:KOLOI Alysha\nRank:4\nScore:67.50 + 65.10 + 40.50 + 58.50 + 63.00 = 294.60\n-----\n";

        assertEquals(expected, actual);
    }

    @Test
    void players_then_result_should_not_contain_blank_line() {
        QueryEngine engine = new QueryEngine();
        String actual = engine.runQuery(
                List.of("players", "result women 3m springboard"), buildRealData()
        );

        assertFalse(actual.contains("\n\n"), "不能出现空行");
    }

    @Test
    void players_with_no_players_should_return_empty_string() {
        Data data = new Data();
        QueryEngine engine = new QueryEngine();
        assertEquals("", engine.runQuery(List.of("players"), data));
    }
}
