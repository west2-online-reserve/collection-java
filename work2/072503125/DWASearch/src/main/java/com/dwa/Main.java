package com.dwa;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.swing.JOptionPane;

import com.dwa.model.DivingData;
import com.dwa.service.DataLoader;
import com.dwa.service.PlayerService;
import com.dwa.service.ResultService;

public class Main {

    public static void main(String[] args) {
        // 先打印启动信息：如果这一行都看不到，说明 VS Code 启动的不是 Main。
        System.out.println("DWASearch: main started (args=" + args.length + ")");

        // 根目录下的 input.txt/output.txt。
        String[] effectiveArgs = args;
        if (args.length == 0) {
            System.out.println("DWASearch: no arguments, using input.txt -> output.txt");
            effectiveArgs = new String[] {"input.txt", "output.txt"};
        }

        int exitCode = run(effectiveArgs);
        Path outputPath = effectiveArgs.length >= 2
                ? Paths.get(effectiveArgs[1]).toAbsolutePath().normalize()
                : Paths.get("output.txt").toAbsolutePath().normalize();
        if (exitCode == 0) {
            printSuccess(outputPath);
        } else {
            System.out.println("DWASearch: FAILED (exit=" + exitCode + ")");
        }
        System.out.flush();

        if (args.length == 0) {
            boolean dialogShown = showRunFeedback(exitCode, outputPath);
            if (!dialogShown) {
                waitForEnter();
            }
        }
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

   
     //查询结果本身仍然只写入 output.txt，控制台只打印运行状态。
    
    static void printSuccess(Path outputPath) {
        System.out.println("DWASearch: SUCCESS");
        System.out.println("  output file: " + outputPath);
        try {
            long bytes = Files.size(outputPath);
            System.out.println("  size: " + bytes + " bytes");
            try (java.util.stream.Stream<String> lines =
                         Files.lines(outputPath, StandardCharsets.UTF_8)) {
                System.out.println("  lines: " + lines.count());
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("  warning: cannot read output file: " + e.getMessage());
        }
    }

    
    private static boolean showRunFeedback(int exitCode, Path outputPath) {
        if (Boolean.getBoolean("dwa.test")) {
            return false;
        }

        String message = exitCode == 0
                ? "运行完成。\n\n结果已写入:\n" + outputPath + "\n\n请打开这个文件查看。"
                : "运行失败。\n\n请查看 VS Code 的“终端”或“调试控制台”里的错误信息。";
        try {
            JOptionPane.showMessageDialog(
                    null,
                    message,
                    "DWASearch",
                    exitCode == 0 ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
            return true;
        } catch (RuntimeException e) {
            // 弹窗失败不能影响程序退出码，错误信息已经输出到 stderr。
            System.err.println(message);
            return false;
        }
    }

    private static void waitForEnter() {
        if (Boolean.getBoolean("dwa.test") || System.console() == null) {
            return;
        }
        System.out.print("Press Enter to exit...");
        System.out.flush();
        try {
            System.in.read();
        } catch (IOException ignored) {
            // 读不到输入就直接退出。
        }
    }

    /**
     * 执行一次查询。所有查询结果只写入 output.txt，stdout/stderr 仅用于诊断信息。
     */
    static int run(String[] args) {
        if (args.length != 2) {
            if (args.length < 2) {
                String missing = args.length == 0 ? "输入文件和输出文件" : "输出文件";
                System.err.println("Error: 缺少" + missing + "参数（当前 " + args.length + " 个，需要 2 个）");
            } else {
                System.err.println("Error: 参数过多（当前 " + args.length + " 个，需要 2 个）");
            }
            System.err.println("用法: java -jar DWASearch-1.0-SNAPSHOT.jar <input.txt> <output.txt>");
            return 1;
        }

        Path inputPath = Paths.get(args[0]).toAbsolutePath().normalize();
        Path outputPath = Paths.get(args[1]).toAbsolutePath().normalize();
        Path dataPath = Paths.get("data.json").toAbsolutePath().normalize();

        if (!Files.isRegularFile(dataPath)) {
            System.err.println("Error: data.json file not found: " + dataPath);
            return 1;
        }

        try {
            // 先读输入再打开输出：即使输入和输出是同一个文件，也不会先把输入截断。
            if (sameFile(inputPath, outputPath)) {
                System.err.println("Error: 输入文件和输出文件不能是同一个文件: " + inputPath);
                return 1;
            }

            String content = Files.readString(inputPath, StandardCharsets.UTF_8);
            if (content.startsWith("\uFEFF")) {
                content = content.substring(1);
            }

            // 先校验 data.json，再创建/截断输出文件；坏数据不会留下空输出文件。
            DivingData data = DataLoader.loadData(dataPath);

            try (BufferedWriter bufferedWriter = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
                PrintWriter writer = new PrintWriter(bufferedWriter);
                process(content, data, writer);
                writer.flush();

                // PrintWriter 会吞掉 IOException，必须用 checkError() 才能发现写失败。
                if (writer.checkError()) {
                    System.err.println("Error: 写入输出文件失败，输出可能不完整: " + outputPath);
                    return 1;
                }
                // 不把 PrintWriter 放进 try-with-resources：只由 BufferedWriter 负责关闭，
                // 这样 close() 阶段的 IOException 仍会抛出并被外层捕获，而不是被 PrintWriter 吞掉。
            }
            return 0;
        } catch (IOException e) {
            System.err.println("Error: 读取输入文件、data.json 或写入输出文件失败: " + e.getMessage());
            return 1;
        } catch (IllegalArgumentException e) {
            System.err.println("Error: data.json 数据不合法: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            System.err.println("Error: 程序执行失败: " + e.getMessage());
            return 1;
        }
    }

    private static boolean sameFile(Path input, Path output) throws IOException {
        if (Files.exists(input) && Files.exists(output)) {
            return Files.isSameFile(input, output);
        }
        return input.equals(output);
    }

    private static void process(String content, DivingData data, PrintWriter writer) {
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.strip();
            if (line.isEmpty()) {
                continue;
            }

            if (line.equals("players")) {
                PlayerService.printPlayers(data.players, writer);
            } else if (line.equals("result") || line.startsWith("result ")) {
                // result 与项目名之间只允许一个空格；项目名内部也不允许多个连续空格。
                String eventName = line.equals("result") ? "" : line.substring(7);
                if (eventName.isEmpty() || eventName.startsWith(" ") || eventName.contains("  ")) {
                    writer.print("N/A\n");
                    writer.print("-----\n");
                } else {
                    ResultService.printResults(data.results, eventName, writer);
                }
            } else {
                writer.print("Error\n");
                writer.print("-----\n");
            }
        }
    }
}