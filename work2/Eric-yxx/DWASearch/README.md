# DWASearch

查询 2026 年世界泳联跳水世界杯北京总决赛的选手与八项决赛成绩。

[第一轮 Java 考核题面](https://github.com/west2-online/learn-backend/blob/main/docs/1-%E5%9F%BA%E7%A1%80%E8%AF%AD%E6%B3%95-java.md)

## 构建和运行

项目以 Java 17 为编译目标。实测环境为 Windows 11、JDK 25.0.4.1 和 Maven 3.9.11。Maven 随 IntelliJ IDEA 2026.1.5 提供，也可以使用独立安装的 Maven。

在项目根目录执行：

```text
mvn clean package
java -jar target/DWASearch.jar input.txt output.txt
```

只运行测试可执行 `mvn test`。Maven Shade 插件打包依赖，并在清单中将 `Main-Class` 设为 `org.west2.learning.DWASearch`。运行时从当前目录读取 `data.json`，请在解压后的项目根目录运行命令。

## 数据来源

FetchData 从 OMEGA Timing 的成绩 XML 读取八项决赛成绩，从报名 PDF 读取完整名单。本次快照使用 2026 年 9 月 21 日留存的原始文件，于 2026 年 12 月 4 日 10:53:58 UTC 重建。89 名选手的姓名、性别和代表队均已逐条核对。展示姓名保留 OMEGA 写法，例如 Viktoriia 与 Sophie 在 World Aquatics 接口中分别写作 Viktoria 与 Sophia。[成绩 XML](https://www.omegatiming.com/File/00011A0102FFFFFFFFFFFFFFFFFFFFC0.xml) · [报名名单 PDF](https://www.omegatiming.com/File/00011A0102FFFFFFFFFFFFFFFFFFFF02.pdf) · [World Aquatics 5019 参赛名单](https://api.worldaquatics.com/fina/competitions/5019/athletes?gender=&countryId=)

打包后可在项目根目录执行第一条命令联网取数。如已下载原始文件，把第二条命令中的路径替换成实际文件路径即可离线重建。两种方式都会在当前目录生成 `data.json`。

```sh
java -cp target/DWASearch.jar org.west2.learning.FetchData
java -cp target/DWASearch.jar org.west2.learning.FetchData --files "omega-results.xml" "omega-entry-list.pdf"
```

FetchData 生成 data.json。source 记录数据来源，capturedAt 记录快照生成时间。players 保存全名、姓氏、性别和国籍，events 按项目名称保存姓名、排名、各跳和总分。分数以十进制字符串保存。查询与测试使用本地数据。重新抓取依赖上游文件可访问且格式兼容。线上下载遇到 HTTP 403 或 429 会立即停止，提示检查访问限制。

报名 PDF 的文本由 PDFBox 提取。解析规则同时接受 19xx 和 20xx 出生年份。生成前要求 PDF 有 89 条记录且规范化姓名唯一，并确认成绩 XML 中的每名选手都能在 PDF 中匹配，性别和国籍也一致。

## 命令和错误处理

DWASearch 读取 UTF-8 命令文件并写出结果。DataLoader 读取和验证快照。QueryEngine 区分大小写，按国籍再按姓氏排列选手，按排名排列成绩，分数保留两位小数。空行忽略，只有空格的行按非法命令处理。重复命令重复输出。未知命令返回 Error，已识别但项目无效的 result 返回 N/A，并继续处理后续行。

阅读代码时，可以从 FetchData 的 parse 方法看数据如何生成，再从 DWASearch 的 run 方法看程序如何消费快照。成绩 XML 解析负责按 ID 收集选手、提取决赛成绩，随后的名单合并负责核对并补齐选手。DataLoader 分别校验选手、项目和分数，错误信息会指出有问题的项目。

参数数目错误返回退出码 2。读取、解析或写入失败向标准错误报告，并返回退出码 1。写入失败时输出文件可能不完整。

题面把 men 10m synchronised 同时列为固定有效项目和 N/A 示例。这里遵循八项固定清单，将其作为有效查询。

## 验证与 AI 使用

11 项 JUnit 测试全部通过，覆盖名单完整性、跨世纪出生年份解析、排序、分数格式、命令处理、坏数据、文件故障及下载访问限制。403 和 429 由本机测试服务模拟，检查每种响应只触发一次请求。名单回归逐条比较快照与 `src/test/resources/roster-5019.txt` 中核对过的姓名、性别和国籍。同样是 89 人，漏掉一人并补入另一人也会失败。可执行 JAR 的 `players` 已验证输出 89 人。

AI 辅助了代码复核、局部重构和测试验证。报名来源、解析规则和校验逻辑均可从源码和测试复查。程序使用确定性的 Java 逻辑离线查询。
