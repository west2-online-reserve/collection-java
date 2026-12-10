package com.dwa;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class CommandAndFormatTest {

    @TempDir
    Path tempDir;

    private final String javaBin = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";

    @Test
    public void testComplexInputBoundaries() throws Exception {
        // 每个测试使用独立目录，避免修改项目根目录的 data.json。
        Files.copy(Paths.get("data.json"), tempDir.resolve("data.json"));

        Path input = tempDir.resolve("in.txt");
        Path output = tempDir.resolve("out.txt");

        String content = "  players  \n" +                    // 1. 前后多余空格
                         "\n" +                               // 2. 空行
                         "PLAYERS\n" +                        // 3. 大小写错误 (应输出 Error)
                         "unknown_command\n" +                // 4. 未知命令 (应输出 Error)
                         "result\n" +                         // 5. 单独的 result (应输出 N/A)
                         "result unknown_event\n" +           // 6. 非法项目名 (应输出 N/A)
                         "result women 3m springboard\n" +    // 7. 合法命令
                         "result women 3m springboard\n";     // 8. 重复命令

        Files.writeString(input, content);

        RunResult runResult = runMain(input, output);

        assertEquals(0, runResult.exitCode, "正常执行流程退出码应为0");
        assertTrue(Files.isRegularFile(output), "必须生成第二个参数指定的输出文件");

        String outContent = Files.readString(output);
        assertTrue(outContent.contains("Error"), "未知指令/大小写错误应输出 Error");
        assertTrue(outContent.contains("N/A"), "单独 result / 非法项目名应输出 N/A");
        assertTrue(outContent.contains("-----"), "缺失分隔线");
        assertTrue(outContent.contains("Full Name:"), "players/result 合法查询应有结果");
        assertTrue(outContent.contains("Score:"), "合法 result 查询应有成绩");
        assertTrue(outContent.contains("Country:Australia"), "国家代码应转换为英文国家名");
        assertTrue(Pattern.compile("Score:\\d+\\.\\d{2} \\+ ").matcher(outContent).find(),
                "每跳成绩应保留两位小数");
        assertFalse(outContent.contains("\r"), "输出应使用 LF 换行，而不是 Windows 的 CRLF");
        assertTrue(countOccurrences(outContent, "N/A") >= 2, "单独 result 和非法项目名都应输出 N/A");
        int firstResult = outContent.indexOf("Rank:");
        String playersSection = firstResult >= 0 ? outContent.substring(0, firstResult) : outContent;
        assertEquals(1, countOccurrences(playersSection, "Full Name:KEENEY Maddison"),
                "同一选手出现在多个项目时，players 段应只输出一次");

        // 正式入口成功时不能向 stdout 输出任何内容。
        assertTrue(runResult.stdout.isBlank(), "正式入口成功时不应输出状态信息");
        assertFalse(runResult.stdout.contains("Full Name:"), "查询结果不应输出到 stdout");
        assertFalse(runResult.stdout.contains("Score:"), "成绩不应输出到 stdout");
    }

    @Test
    public void testDocumentedErrorTable() throws Exception {
        Files.copy(Paths.get("data.json"), tempDir.resolve("data.json"));

        Path input = tempDir.resolve("invalid.txt");
        Path output = tempDir.resolve("invalid-out.txt");
        String content = "player\n" +
                         "Players\n" +
                         "players extra\n" +
                         "resultwomen 3m springboard\n" +
                         "result sss\n" +
                         "result women 10m springboard\n" +
                         "result women 3m springboard details\n" +
                         "result men 10m     synchronised\n" +
                         "result women 3m springboard\n";
        Files.writeString(input, content);

        RunResult runResult = runMain(input, output);

        assertEquals(0, runResult.exitCode, "非法命令不应影响后续合法命令");
        String outContent = Files.readString(output);
        assertEquals(4, countOccurrences(outContent, "Error\n"), "四种未知命令都应输出 Error");
        assertEquals(4, countOccurrences(outContent, "N/A\n"), "四种错误 result 都应输出 N/A");
        assertTrue(outContent.contains("Full Name:CHEN Jia"), "最后一条合法 result 仍应输出成绩");
    }

    @Test
    public void testBlankLinesAreIgnored() throws Exception {
        Files.copy(Paths.get("data.json"), tempDir.resolve("data.json"));

        Path input = tempDir.resolve("blank.txt");
        Path output = tempDir.resolve("blank-out.txt");
        Files.writeString(input, "\n\n  \n");

        RunResult runResult = runMain(input, output);

        assertEquals(0, runResult.exitCode, "只有空行的输入应正常结束");
        assertEquals(0, Files.size(output), "空行应被忽略，不产生错误或查询结果");
    }

    @Test
    public void testEmptyInputProducesEmptyOutput() throws Exception {
        Files.copy(Paths.get("data.json"), tempDir.resolve("data.json"));

        Path input = tempDir.resolve("empty.txt");
        Path output = tempDir.resolve("empty-out.txt");
        Files.writeString(input, "");

        RunResult runResult = runMain(input, output);

        assertEquals(0, runResult.exitCode, "空输入应正常结束");
        assertTrue(Files.isRegularFile(output), "空输入也应生成输出文件");
        assertEquals(0, Files.size(output), "空输入应产生空输出");
        assertFalse(runResult.stdout.contains("Full Name:"), "空输入不应向 stdout 输出查询结果");
        assertFalse(runResult.stdout.contains("Score:"), "空输入不应向 stdout 输出成绩");
    }

    private RunResult runMain(Path input, Path output) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(javaBin);
        command.add("-Dfile.encoding=UTF-8");
        command.add("-cp");
        command.add(absoluteClasspath());
        command.add("com.dwa.DWASearch");
        command.add(input.toString());
        command.add(output.toString());

        Path stdout = tempDir.resolve("stdout.log");
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(tempDir.toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(stdout.toFile());

        Process process = pb.start();
        int exitCode = process.waitFor();
        return new RunResult(exitCode, Files.readString(stdout));
    }

    private String absoluteClasspath() {
        return Arrays.stream(System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator)))
                .map(entry -> Paths.get(entry).toAbsolutePath().normalize().toString())
                .collect(Collectors.joining(File.pathSeparator));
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

    private static class RunResult {
        private final int exitCode;
        private final String stdout;

        private RunResult(int exitCode, String stdout) {
            this.exitCode = exitCode;
            this.stdout = stdout;
        }
    }
}