package org.west2.learning;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class QueryEngine {
    private static final String BLOCK_SEPARATOR = "-----\n";
    private static final String RESULT_PREFIX = "result ";

    public static final Set<String> EVENT_NAMES = Set.of(
            "women 3m springboard", "women 10m platform", "women 3m synchronised",
            "women 10m synchronised", "men 3m springboard", "men 10m platform",
            "men 3m synchronised", "men 10m synchronised");

    private static final Comparator<ContestData.Player> PLAYER_ORDER =
            Comparator.comparing(ContestData.Player::country)
                    .thenComparing(ContestData.Player::lastName)
                    .thenComparing(ContestData.Player::fullName);

    private final ContestData data;

    public QueryEngine(ContestData data) {
        this.data = data;
    }

    /** Executes nonempty lines in order, including repeated commands. */
    public String execute(List<String> commands) {
        StringBuilder output = new StringBuilder();
        for (String command : commands) {
            if (command.isEmpty()) {
                continue;
            }
            if (command.equals("players")) {
                appendPlayers(output);
            } else if (command.equals("result") || command.startsWith(RESULT_PREFIX)) {
                String eventName = command.equals("result") ? "" : command.substring(RESULT_PREFIX.length());
                appendResults(output, eventName);
            } else {
                output.append("Error\n").append(BLOCK_SEPARATOR);
            }
        }
        return output.toString();
    }

    private void appendPlayers(StringBuilder output) {
        List<ContestData.Player> players = new ArrayList<>(data.players());
        players.sort(PLAYER_ORDER);
        for (ContestData.Player player : players) {
            output.append("Full Name:").append(player.fullName()).append('\n')
                    .append("Gender:").append(player.gender()).append('\n')
                    .append("Country:").append(player.country()).append('\n')
                    .append(BLOCK_SEPARATOR);
        }
    }

    private void appendResults(StringBuilder output, String eventName) {
        if (!EVENT_NAMES.contains(eventName)) {
            output.append("N/A\n").append(BLOCK_SEPARATOR);
            return;
        }

        List<ContestData.Result> results = new ArrayList<>(data.events().get(eventName));
        results.sort(Comparator.comparingInt(ContestData.Result::rank));
        for (ContestData.Result result : results) {
            List<String> scores = result.scores().stream().map(QueryEngine::twoDecimals).toList();
            output.append("Full Name:").append(result.fullName()).append('\n')
                    .append("Rank:").append(result.rank()).append('\n')
                    .append("Score:").append(String.join(" + ", scores)).append(" = ")
                    .append(twoDecimals(result.total())).append('\n')
                    .append(BLOCK_SEPARATOR);
        }
    }

    private static String twoDecimals(String value) {
        return new BigDecimal(value).setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
