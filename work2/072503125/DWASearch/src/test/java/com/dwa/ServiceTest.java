package com.dwa;

import com.dwa.model.Player;
import com.dwa.model.DivingResult;
import com.dwa.service.PlayerService;
import com.dwa.service.ResultService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ServiceTest {

    @Test
    public void testPlayerSortingAndFormat() {
        List<Player> players = Arrays.asList(
            createPlayer("China", "SMITH", "M"),
            createPlayer("Australia", "CHEN", "F"),
            createPlayer("Australia", "CHEN", "F")
        );

        StringWriter sw = new StringWriter();
        PrintWriter writer = new PrintWriter(sw);
        PlayerService.printPlayers(players, writer);

        String result = sw.toString();
        assertTrue(result.indexOf("Australia") < result.indexOf("China"), "排序错误");
        assertTrue(result.contains("-----"), "缺失分隔线");
        assertEquals(2, countOccurrences(result, "Full Name:"), "同一选手应去重");
    }

    @Test
    public void testResultServiceQuery() {
        DivingResult r1 = new DivingResult();
        r1.event = "women 3m springboard";
        r1.diverName = "Player A";
        r1.rank = 1;
        r1.scores = Arrays.asList(50.0, 50.0);

        StringWriter sw = new StringWriter();
        PrintWriter writer = new PrintWriter(sw);

        ResultService.printResults(Arrays.asList(r1), "women 3m springboard", writer);

        String result = sw.toString();

        assertTrue(result.contains("Score:50.00 + 50.00 = 100.00"), "每跳成绩和总分都应保留两位小数");
        assertTrue(result.contains("-----"));
        assertFalse(result.contains("\r"), "输出应使用 LF 换行");
    }

    @Test
    public void testResultServiceEmptyDataReturnsNa() {
        StringWriter sw = new StringWriter();
        PrintWriter writer = new PrintWriter(sw);

        ResultService.printResults(Collections.emptyList(), "women 3m springboard", writer);

        String result = sw.toString();
        assertTrue(result.contains("N/A"), "合法项目无成绩时应输出 N/A");
        assertTrue(result.contains("-----"), "N/A 后应有分隔线");
    }

    @Test
    public void testPrintWriterErrorIsDetected() {
        Writer failingWriter = new Writer() {
            @Override
            public void write(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("simulated write failure");
            }

            @Override
            public void flush() throws IOException {
                throw new IOException("simulated flush failure");
            }

            @Override
            public void close() {
            }
        };

        PrintWriter writer = new PrintWriter(failingWriter);
        PlayerService.printPlayers(
                Collections.singletonList(createPlayer("China", "SMITH", "M")),
                writer);
        writer.flush();

        assertTrue(writer.checkError(), "PrintWriter 写入失败后 checkError() 应为 true");
    }

    private Player createPlayer(String country, String lastName, String gender) {
        Player p = new Player();
        p.country = country;
        p.lastName = lastName;
        p.fullName = lastName;
        p.gender = gender;
        return p;
    }

    private int countOccurrences(String text, String needle) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }
}