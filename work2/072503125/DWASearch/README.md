# DWASearch 项目说明

## 环境要求

- JDK 21
- Maven 3.8+


### 命令规则

- `players`：输出去重后的全部选手，先按英文国家名升序，再按 `LastName` 升序；`data.json` 中保存 IOC 国家代码，输出时转换为 `Australia`、`China` 等英文国家名。
- `result <event>`：只接受以下 8 个项目，按 `Rank` 升序输出；每跳成绩和总分统一用 `BigDecimal` 格式化并保留两位小数：
  - `women 3m springboard`
  - `women 10m platform`
  - `women 3m synchronised`
  - `women 10m synchronised`
  - `men 3m springboard`
  - `men 10m platform`
  - `men 3m synchronised`
  - `men 10m synchronised`
- 单独的 `result`、空项目名、连续多个空格、非法项目名、以及合法项目但没有成绩：输出 `N/A` 和分隔线 `-----`。
- 未知命令（如 `PLAYERS`）：输出 `Error` 和分隔线 `-----`；`result` 后项目名大小写不匹配或非法：输出 `N/A` 和分隔线 `-----`。
- 空行会被忽略；行首尾空格会被去掉；UTF-8 BOM 会被兼容处理。
- 输出文件统一使用 UTF-8 和 LF（`\n`）换行。
- 同一选手可能同时出现在多个项目中，`players` 按“姓名 + 国家 + 性别”去重，只保留首次出现的记录。

## 数据来源

- 赛事：World Aquatics Diving World Cup 2026 - Super Final
- 官方接口（8 个项目）：
  - `https://api.worldaquatics.com/fina/events/2b08da89-8232-4ffc-8df3-95865ba41b82`
  - `https://api.worldaquatics.com/fina/events/581a26af-8e97-427c-9adb-5fdd8f4fc9c1`
  - `https://api.worldaquatics.com/fina/events/61b483ec-4022-4555-9960-fba9cd1d702d`
  - `https://api.worldaquatics.com/fina/events/c3cca7c9-5ef7-4a69-a173-82fe75ffcc4b`
  - `https://api.worldaquatics.com/fina/events/4c18d241-ad14-436a-bd38-25dfb47f1cb7`
  - `https://api.worldaquatics.com/fina/events/450a9e84-5db0-40c4-a45c-4c3bb2392f48`
  - `https://api.worldaquatics.com/fina/events/08d17e1c-94c2-4c56-bf2b-603eeba24f8c`
  - `https://api.worldaquatics.com/fina/events/f86bd80d-a342-40f7-a521-90a50ad9d5c5`
- 请求方式：HTTP GET；带浏览器 User-Agent，连接超时 15 秒、请求超时 30 秒；请求间隔 300ms，429/5xx 最多重试 3 次
- 抓取时间：2026 年 9 月 27 日
- 抓包工具：Edge 浏览器开发者工具（F12）→ Network → Fetch/XHR

## 项目结构

```text
src/main/java/com/dwa/DWASearch.java            作业要求的命令行入口（委托给 Main）
src/main/java/com/dwa/Main.java                 核心流程：读取 input.txt，写入 output.txt
src/main/java/com/dwa/Crawler.java              抓取并生成 data.json
src/main/java/com/dwa/model/                    Player / DivingResult / DivingData
src/main/java/com/dwa/service/DataLoader.java   读取并校验 data.json
src/main/java/com/dwa/service/PlayerService.java 选手去重、排序、格式化
src/main/java/com/dwa/service/ResultService.java 成绩过滤、排序、总分计算
src/test/java/com/dwa/                           JUnit 5 测试
pom.xml                                         Maven 构建与 shade 配置
data.json                                       本地数据快照
input.txt                                       示例输入
output.txt                                      示例输出
```

## 数据抓取说明

1. 抓取入口是 `src/main/java/com/dwa/Crawler.java`。
2. 脚本遍历 8 个项目 UUID，获取每个项目 `Finals` 轮次的数据；请求之间间隔 300ms，对 429/5xx 等瞬时失败最多重试 3 次。
3. 单人项目直接提取选手；双人项目从 `Competitors` 数组提取两名选手，并把组合成绩写入一条 `results` 记录。
4. 选手按“姓名 + 国家 + 性别”去重，避免同一选手在多个项目中重复出现。
5. 每条成绩先解析 `Dives` 和 `TotalPoints`，无法解析的记录会跳过，不会因为一条坏数据中止整个项目。
6. 只有 8 个项目全部抓取成功时才替换 `data.json`；先写 `data.json.tmp`，再原子移动到 `data.json`，避免网络失败清空原数据。
7. 主程序运行时只读取本地 `data.json`，不发起网络请求。
8. 自定义 JSON 结构：

```json
{
  "players": [
    { "fullName": "...", "gender": "...", "country": "CHN", "lastName": "..." }
  ],
  "results": [
    {
      "event": "...",
      "rank": 1,
      "diverName": "...",
      "scores": [73.5, 74.4],
      "totalScore": 147.9
    }
  ]
}
```

`country` 字段使用 IOC 三字母代码（如 `CHN`、`AUS`），查询输出时由 `PlayerService` 转为英文国家名。

## 数据校验与错误处理

- `data.json` 必须是对象，且包含 `players`、`results` 两个数组。
- 每个选手必须包含 `fullName`、`gender`、`country`、`lastName`。
- 每条成绩必须包含 `event`、`diverName`，`scores` 不能为 `null` 或空数组，分数元素不能为 `null`、非有限数或无法解析。
- 数据校验在创建输出文件之前完成；数据不合法时不会留下空输出文件。
- 输入文件读取失败、输出路径不可写、输入输出相同等情况都会明确报错并非零退出。

## 测试

使用 JUnit 5，共 3 个测试类、17 个测试，实际执行 `mvn clean test` 全部通过：

- `CommandAndFormatTest`：端到端验证第二个参数指定的输出文件确实生成、查询结果不写 stdout、单独 `result` 输出 `N/A`、非法项目名输出 `N/A`、未知命令输出 `Error`、选手去重、国家英文名、每跳两位小数、LF 换行，以及空文件/只含空行的输入产生空输出。
- `ErrorExitAndDataTest`：正式入口的参数缺失、只缺输出参数、参数过多、输入不存在、输出路径不可写、JSON 损坏、JSON 缺字段、输入输出相同、`data.json` 缺失共 9 个非零退出用例；另有 1 个 `Main` 无参数默认读取 `input.txt`/`output.txt` 的成功用例。
- `ServiceTest`：选手排序/去重、`BigDecimal` 每跳和总分格式、合法项目无数据输出 `N/A`、`PrintWriter` 写失败可被 `checkError()` 检测。

执行：

```bash
mvn test
```

## 打成可执行 JAR

`pom.xml` 使用 `maven-shade-plugin` 把依赖打进 `DWASearch-1.0-SNAPSHOT.jar`，主类是作业要求的 `com.dwa.DWASearch`；该类把调用委托给 `com.dwa.Main`，因此已有调用方仍可使用 `Main`。已设置 `createDependencyReducedPom=false`，构建不会在根目录额外生成 `dependency-reduced-pom.xml`。

## 职责划分

- 数据抓取：`com.dwa.Crawler`，负责请求 8 个项目接口、转换结构、去重并原子写入 `data.json`。
- 数据读取：`com.dwa.service.DataLoader`，负责读取并校验根目录 `data.json`。
- 命令处理：`com.dwa.Main`，负责参数检查、读取输入、逐行分发命令、创建输出文件并检查写入错误；`com.dwa.DWASearch` 是对外入口。
- 结果输出：`com.dwa.service.PlayerService` 和 `com.dwa.service.ResultService`，通过 `Main` 传入的 `PrintWriter` 写入输出文件。

## 已知限制

- `Crawler` 需要联网访问官方接口；接口不可达或字段结构变化时会失败并保留旧 `data.json`，不会生成伪造数据。
- 抓取按 8 个项目顺序执行，已有 300ms 请求间隔和对 429/5xx 的有限重试，但没有本地缓存；网络持续不稳定时需要重新运行。
- 单人项目只取官方 `Finals` 轮次；如果某项目没有 `Finals` 数据，该项目不会写入结果。
- 输出不是原子写入；写入中途失败时可能留下部分文件，程序会在 stderr 明确提示“输出可能不完整”。