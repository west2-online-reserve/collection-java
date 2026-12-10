package com.dwa;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class ErrorExitAndDataTest {

    @TempDir
    Path tempDir;

    private final String javaBin = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
    private Path dataFile;

    @BeforeEach
    public void setUp() throws Exception {
        dataFile = tempDir.resolve("data.json");
        Files.copy(Paths.get("data.json"), dataFile);
        Files.writeString(tempDir.resolve("input.txt"), "players\n");
    }

    @Test
    public void testMissingArgs_ExitCode() throws Exception {
        int code = runMain(); // 少两个参数
        assertNotEquals(0, code, "参数缺失应返回非零退出码");
    }

    @Test
    public void testMissingOutputArg_ExitCode() throws Exception {
        int code = runMain("input.txt");
        assertNotEquals(0, code, "只给输入文件时缺少输出文件参数，应返回非零退出码");
    }

    @Test
    public void testTooManyArgs_ExitCode() throws Exception {
        int code = runMain("input.txt", "out.txt", "extra");
        assertNotEquals(0, code, "多传参数应返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "参数错误时不应生成输出文件");
    }

    @Test
    public void testMainDefaultArgsForVscode() throws Exception {
        int code = runClass("com.dwa.Main");
        assertEquals(0, code, "Main 无参数时应使用默认 input.txt/output.txt，便于 VS Code 点击运行");
        assertTrue(Files.isRegularFile(tempDir.resolve("output.txt")), "默认模式应生成 output.txt");
    }

    @Test
    public void testMainWithOneArgFailsCleanly() throws Exception {
        int code = runClass("com.dwa.Main", "input.txt");
        assertNotEquals(0, code, "Main 只给一个参数时应失败");
        String log = Files.readString(tempDir.resolve("stdout.log"), StandardCharsets.ISO_8859_1);
        assertTrue(log.contains("Error"), "应给出参数错误提示");
        assertFalse(log.contains("ArrayIndexOutOfBoundsException"), "不应因读取缺失的第二个参数而崩溃");
    }

    @Test
    public void testInputFileNotExist_ExitCode() throws Exception {
        int code = runMain("not_exist.txt", "out.txt");
        assertNotEquals(0, code, "输入文件不存在应返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "读取输入失败时不应生成空输出文件");
    }

    @Test
    public void testInvalidOutputPath_ExitCode() throws Exception {
        Path outputDirectory = tempDir.resolve("out-dir");
        Files.createDirectory(outputDirectory);

        int code = runMain("input.txt", outputDirectory.toString());
        assertNotEquals(0, code, "输出路径不可写应返回非零退出码");
        assertTrue(Files.isDirectory(outputDirectory), "原目录不应被破坏");
    }

    @Test
    public void testCorruptedJson_ExitCode() throws Exception {
        Files.writeString(dataFile, "{ damaged json ");

        int code = runMain("input.txt", "out.txt");
        assertNotEquals(0, code, "JSON损坏时，应明确失败返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "data.json 校验失败时不应生成输出文件");
    }

    @Test
    public void testMissingJsonFields_ExitCode() throws Exception {
        Files.writeString(dataFile, "{}");

        int code = runMain("input.txt", "out.txt");
        assertNotEquals(0, code, "JSON缺少必要字段时，应明确失败返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "data.json 校验失败时不应生成输出文件");
    }

    @Test
    public void testMissingRank_ExitCode() throws Exception {
        Files.writeString(dataFile, minimalJson().replace("\"rank\":1,", ""));

        int code = runMain("input.txt", "out.txt");
        assertNotEquals(0, code, "缺少 rank 时，应明确失败返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "data.json 校验失败时不应生成输出文件");
    }

    @Test
    public void testMissingTotalScore_ExitCode() throws Exception {
        Files.writeString(dataFile, minimalJson().replace("\"totalScore\":50.0", "\"totalScore\":null"));

        int code = runMain("input.txt", "out.txt");
        assertNotEquals(0, code, "缺少 totalScore 时，应明确失败返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "data.json 校验失败时不应生成输出文件");
    }

    @Test
    public void testInputAndOutputSameFile_ExitCode() throws Exception {
        Path same = tempDir.resolve("same.txt");
        Files.writeString(same, "players\n");

        int code = runMain(same.toString(), same.toString());
        assertNotEquals(0, code, "输入和输出相同时应拒绝执行");
        assertEquals("players\n", Files.readString(same), "拒绝执行时不能截断输入文件");
    }

    @Test
    public void testMissingDataFile_ExitCode() throws Exception {
        Files.delete(dataFile);

        int code = runMain("input.txt", "out.txt");
        assertNotEquals(0, code, "data.json 不存在时应返回非零退出码");
        assertFalse(Files.exists(tempDir.resolve("out.txt")), "缺少 data.json 时不应生成输出文件");
    }

    private String minimalJson() {
        return """
                {
                  "players": [
                    {"fullName":"A B","gender":"Female","country":"AUS","lastName":"B"}
                  ],
                  "results": [
                    {"event":"women 3m springboard","rank":1,"diverName":"A B","scores":[50.0],"totalScore":50.0}
                  ]
                }
                """;
    }

    private int runMain(String... args) throws Exception {
        return runClass("com.dwa.DWASearch", args);
    }

    private int runClass(String className, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(javaBin);
        command.add("-Dfile.encoding=UTF-8");
        // 子进程也关闭 Main 的结果弹窗/等待，避免测试依赖图形界面或阻塞。
        command.add("-Ddwa.test=true");
        command.add("-cp");
        command.add(absoluteClasspath());
        command.add(className);
        for (String arg : args) {
            command.add(arg);
        }

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(tempDir.toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(tempDir.resolve("stdout.log").toFile());
        return pb.start().waitFor();
    }

    private String absoluteClasspath() {
        return Arrays.stream(System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator)))
                .map(entry -> Paths.get(entry).toAbsolutePath().normalize().toString())
                .collect(Collectors.joining(File.pathSeparator));
    }
}