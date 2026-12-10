package com.dwa.service;

import com.dwa.model.DivingResult;

import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ResultService {

    // 8个合法项目名称
    private static final Set<String> VALID_EVENTS = new HashSet<>(Arrays.asList(
        "women 3m springboard",
        "women 10m platform",
        "women 3m synchronised",
        "women 10m synchronised",
        "men 3m springboard",
        "men 10m platform",
        "men 3m synchronised",
        "men 10m synchronised"
    ));

    public static void printResults(List<DivingResult> results, String eventName, PrintWriter writer) {
        String normalizedEvent = eventName == null ? "" : eventName.strip();
        // 非法项目名，或该项目没有任何成绩时，统一输出 N/A。
        if (!VALID_EVENTS.contains(normalizedEvent) || results == null || results.isEmpty()) {
            printNotAvailable(writer);
            return;
        }

        List<DivingResult> filtered = new ArrayList<>();
        for (DivingResult result : results) {
            if (result != null && normalizedEvent.equals(result.event)) {
                filtered.add(result);
            }
        }

        if (filtered.isEmpty()) {
            printNotAvailable(writer);
            return;
        }

        filtered.sort(Comparator.comparingInt(result -> result.rank));

        for (DivingResult result : filtered) {
            if (result.scores == null || result.scores.isEmpty()
                    || result.scores.stream().anyMatch(score -> score == null || !Double.isFinite(score))) {
                printNotAvailable(writer);
                continue;
            }

            writer.print("Full Name:" + result.diverName + "\n");
            writer.print("Rank:" + result.rank + "\n");

            // 用 BigDecimal 避免浮点数精度丢失；每跳成绩与总分统一保留两位小数。
            BigDecimal total = BigDecimal.ZERO;
            List<String> scoreStrings = new ArrayList<>();

            for (Double score : result.scores) {
                BigDecimal currentScore = BigDecimal.valueOf(score);
                total = total.add(currentScore);
                scoreStrings.add(currentScore.setScale(2, RoundingMode.HALF_UP).toPlainString());
            }

            String detail = String.join(" + ", scoreStrings);
            String finalScore = total.setScale(2, RoundingMode.HALF_UP).toPlainString();

            writer.print("Score:" + detail + " = " + finalScore + "\n");
            writer.print("-----\n");
        }
    }

    private static void printNotAvailable(PrintWriter writer) {
        writer.print("N/A\n");
        writer.print("-----\n");
    }
}