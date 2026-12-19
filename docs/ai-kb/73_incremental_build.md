# 增量构建与云端作业

从项目根目录运行 Gradle Wrapper。完整 JAR 和整合包版共用作者输入与资源编码器。检查范围和发版要求见[开发流程](../WORKFLOW.md)，安装与改动示例见[整合包说明](../features/yuanxian-content-packs.md)。

## 常用入口

| 需要的结果 | 命令 | 边界 |
| --- | --- | --- |
| 查看本次输入变化 | `./gradlew yxExplain` | 只读上次清单、当前文件和已有输出，不生成资源。上游重算后结果相同，下游仍可复用。 |
| 编译代码 | `./gradlew compileJava` | 依赖品牌常量核对和住宅变体注册类，不依赖整套资源。 |
| 纯逻辑测试 | `./gradlew yxLogicTest --tests '*RoadAStarTest'` | 只编译[白名单](../../gradle/yx-verification.gradle)里的测试；需要注册表、世界预设或道路配置时用常规 `test`。 |
| 调整东荒街巷 | `python3 tools/province_capitals/web_review/local.py donghuang --road 西岸工坊道` | [复用已有设施底图](../../tools/province_capitals/web_review/README.md)，直接读工作区改稿。只查施工加 `--check-only`；打包后只核对本城用 `--verify-jar`。 |
| 从上游构建东荒 | `./gradlew yxCityDonghuang` | 输入包括首次所需的设施和街坊。只输出本城的地形、模板、清单及检查结果；`yxGateDonghuang` 和 `yxMapDonghuang` 分别采样门洞和绘图。 |
| 生成安装包 | `./gradlew jar` | 以 `build/reports/yx/artifact.json` 指向的实际文件和摘要为准。完整测试和 `build` 保留原入口。 |
| 更新整合包版 | `./gradlew yxBundle` | 输出 `build/bundle/`。日常使用这个入口，重新装配有变化的分包和配套清单，不依赖完整 JAR。 |
| 检查实际安装目录 | `./gradlew yxBundleTest` | 测试进程只从核心 JAR、分包与依赖读取，覆盖专服和客户端两种加载方式。 |
| 输出两端安装 ZIP | `./gradlew yxDist` | 输出到 `build/distributions/yuanxian/`，外层采用存储模式，不再压缩内层 ZIP。 |
| 核对完整与拆分版 | `./gradlew yxVerifyBundle` | 独立还原两个版本的全部归档条目，检查跨包重复、遗漏及字节差异。结果见 `build/reports/yx/bundle-parity.json`。 |
| 写回指定作者的受管副本 | `./gradlew yxSyncGenerated -PyxOwner=roads` | 先改作者输入，再同步。检查列出的增删改及 `tools/yxbuild/managed.json`，不手改生成结果。 |
| 比较现有对照包 | `./gradlew yxCheckParity -PyxBaseline=/path/to/control.jar` | 对比两个归档逐条解压后的路径和字节，单独报告整包哈希。应提供来源已核对的独立文件。 |
| 同源冷、热对照 | `./gradlew yxCheckParity` | 先生成常规包，再使用空的构建目录和独立工程缓存全量生成。仅在有必要核对冷结果时使用。 |

`./gradlew jar -PyxVerify=all` 强制打包器回读每个逻辑文件。若需从源码重做所有产物，运行 `./gradlew jar -PyxReuse=off --no-build-cache --rerun-tasks`。这一轮输出在 `build/yx-clean/<运行编号>/`，不覆盖热构建目录。

## 如何判断哪些工作要重做

[分包任务](../../gradle/yx-content.gradle)在压缩前按[实际读取路径](../../tools/yxbuild/content.py)分配内容。`yxCheckLayers` 的输入是每个生产者的整棵输出树；校验通过后记录各层的清单摘要。只改静态配方时，合并器复核这份摘要，省去对未改生成层的逐文件回读。`yxContentPlan` 将各包需要的路径、作者、内容摘要及构件组数量写入 `build/yx/content/inputs/`，其他包或提交号的变化不会单独使本包失效。

单独检查某一包时可用 `yxCoreJar`、`yxWorld`、`yxRules`、`yxBlocks`、`yxArt`、`yxCombat` 或 `yxGuide`。指南只读取专用作者目录与静态入口；其他包在缺少缓存时仍需生成上游资源、核对归属。核心单独引入编译结果、元数据、内部依赖和注册用资源。方块掉落与客户端模型分别分组，几何模板和 OBJ 分量只引用本包。单包任务写入中间目录；交给游戏前用 `yxBundle` 更新成套清单。

[任务登记表](../../tools/yxbuild/catalog.py)把作者输入、命令、所用工具、上游文件和输出归属一起交给 [Gradle](../../gradle/yx-generator.gradle)。每个任务只把声明的文件复制到空目录，子脚本也在那里按原相对路径运行。缺少输入时应补实际读取者的声明，不能把整个旧构建目录复制进来。成功后在 `build/generated/<owner>/manifest.json` 记录输入键、路径和字节摘要。普通构建不向代码、配置、指南或受管资源目录回写。

- 住宅按几何记录、分组计数和外观分别生产。仅改[贴图引用](../../tools/housing/textures.json)不应改变 Java 或住宅施工单。街坊用 `roof_shapes.json` 判定屋檐半砖；如果改了判定所需材质或几何，街坊必须更新。
- 东荒的[溪流水位](../../tools/province_capitals/renovation/region_rules/donghuang.py)由东荒单独读取。街坊施工按[职业与编号](../../tools/npcgen/street_roles.py)分配布景人；只改[服装、面容与图集](../../tools/npcgen/street.py)时，由 `yxCapitalCommon` 输出模型，汇总时补全来源摘要，城市不用重新施工。
- V7–V10 保留当前生成所需的中间产物。`yxCapitalFacilities` 生产城主府、宅地、千机阁和传送站等设施，`yxCapitalDonors` 在设施上组织街坊、经济板、天衡殿和折街。设施底图和街坊可以按城同时生成，默认不超过 3 个进程，并受 Gradle 的 `--max-workers` 限制；低内存机器可以指定 `-PyxCityWorkers=1`。分城任务从底图副本出发。聚合时重验来源、完整城市身份和世界规则。城门探测窗口覆盖可能经过的列和切片；最终端口仍记录正式城市文件的摘要。
- 各作者将语言、标签成员或受管副本交给[合并器](../../tools/yxbuild/merge.py)。它检查冲突，保留无关条目及原顺序。`build/yx/raw/` 只记录原始字节摘要和每个路径的归属；打包器据此从源码或相应生成目录读取文件，逐项核对后写到 `build/yx/packed/`。集成测试从原始清单独立核对路径和摘要。`yxGuidebook` 将指南复制到 `build/yx/guidebook/`，插图沿用相同的无损 PNG 编码。最后加入指南和版本元数据。
- 整项输出交给 Gradle 缓存。打包器根据输入字节、次序、编码器、读取器及依赖复用分组。模板和 OBJ 引用在整包中重新分配。校验记录还绑定当前的模板表和分量表；新组逐条还原。打包统计在 `build/reports/runtime-resources.json`。其中 `decoded_now` 和 `verified_by_digest` 分别表示本次还原数和复用校验数。Gradle 直接恢复完整输出时统计仍来自产出它的那次打包。
- `build/reports/yx/checks.json` 记录最近一次调用的任务时间和状态；同目录的 JSONL 记录开始及结束事件。区分实际执行、`UP-TO-DATE` 和 `FROM-CACHE`，不要累加相互重叠的时间。预建采集会再核对源码、实际类、资源、依赖和启动参数。

官道合并器逐项核对工作区副本与正式采样。只有 `city_sha256` 和 `gate_source_templates` 两项来源引用允许随本次施工自动更新；门洞位置、朝向、净宽、地坪或配置变化仍需显式同步。构建后，端口测试将独立采样结果与实际打包输入逐字节比较。`gen_road_ports.py --check` 专供要求工作区副本也逐字节一致时使用。

## Colab

选择已经准备好 JDK 21、Python 3.11+、Pillow、NumPy、SciPy、PyYAML、Node 和 Gradle 依赖的会话。提交命令只读取指定 Git 提交，不包括工作区未提交的修改。根目录 PAL 单独核对和传输。较大的对象包使用 colab-operator 分块上传工具。

```sh
python3 -m tools.yxbuild.colab -s SESSION submit --goal test --tests '*RoadGeometryTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxCityDonghuang
python3 -m tools.yxbuild.colab -s SESSION submit --goal jar --revision HEAD --tests '*RoadGeometryTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxBundleTest --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxDist --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION status JOB
```

按目的选一条提交命令。只编译用 `--goal compileJava`，单城任务名取自登记表。定向 `test` 要求指定 `--tests`，会按需准备测试资源。省略 `--goal` 仍沿用原来的 `jar` 行为。`yxBundle` 和 `yxDist` 作业在本次尝试的 `delivery/` 留下只读副本，状态中的 `artifacts` 列出各文件路径、字节数和 SHA-256。`yxVerifyBundle` 单独保留对照报告。

首次可以用 `--seed /content/已有的固定检出目录` 提供 Git 对象。后续按会话内的已知基底发送差量；基底缺失时发送完整当次源码。云端检出按依赖顺序直接引用已有对象库，连续提交时也能读取最早的文件。保留仍有检出依赖的基底；加 `--full` 可不使用基底。多个请求由同一会话的生产锁协调。相同请求返回原作业；失败后加 `--retry` 保留原尝试记录并重新执行。提交阶段失联时先查已打印的作业编号。

运行记录在 `/content/yuanxian-build/jobs/<作业编号>/`。构建通过并校验副本后，状态中才会出现 `artifact`；即使后续测试失败，也可以按该 SHA 核对当时使用的候选。场景实测应另记实际加载路径、哈希、世界身份、操作和观察结果。仅有构建回执不能说明界面、行走或外观已经验收。
