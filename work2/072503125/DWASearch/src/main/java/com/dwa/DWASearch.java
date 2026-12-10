package com.dwa;

/**
 * 正式命令行入口；实际查询逻辑在 Main 中。
 * 成功时不向 stdout 打印额外内容，查询结果只写入 output.txt。
 */
public final class DWASearch {

    private DWASearch() {
    }

    public static void main(String[] args) {
        // 必须恰好两个参数，不做默认文件名兜底。
        int exitCode = Main.run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }
}