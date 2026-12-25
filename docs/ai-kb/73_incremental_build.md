# 增量构建与云端作业

从项目根目录运行 Gradle Wrapper。完整 JAR 和整合包版共用作者输入与资源编码器。检查范围和发版要求见[开发流程](../WORKFLOW.md)，安装与改动示例见[整合包说明](../features/yuanxian-content-packs.md)。

## 常用入口

| 需要的结果 | 命令 | 边界 |
| --- | --- | --- |
| 整合包作者改现有数值、配方、外观或指南 | 在实例的 `config/yuanxian/tuning/data/` 或 `config/yuanxian/appearance/assets/` 覆盖相同路径 | 无须构建。数据包使用 `/reload`，客户端资源使用 F3+T。启动时固定的资源需重启；可调字段见[覆盖示例](../features/yuanxian-content-packs.md)。 |
| 查看本次输入变化 | `./gradlew yxExplain` | 只读上次清单、当前文件和已有输出，不生成资源。上游重算后结果相同，下游仍可复用。 |
| 编译代码 | `./gradlew compileJava` | 依赖品牌常量核对和住宅变体注册类，不依赖整套资源。 |
| 纯逻辑测试 | `./gradlew yxLogicTest --tests '*RoadAStarTest'` | 覆盖寻路、修炼时间和治疗计算。不读取游戏资源。 |
| 炼丹、炼器与灵膳 | `./gradlew yxRulesTest --tests '*AlchemyRulesTest' --tests '*ForgingJeiRecipeTest'` | 使用正式规则、装备目录、药识标签等少量文件。不带筛选时运行该组全部用例。 |
| 只测玩法重载和网络同步 | `./gradlew yxReloadTest` | 运行 `GameplayTuningTest`。除了制作与交易规则、妖兽材料，还读取招式时间轴以核对货架容量，省去遗迹生成。 |
| 玩法重载、同步和天衡交易 | `./gradlew yxTuningTest` | 包含上一行的测试，并运行 `TianhengAuctionTest`。拍卖品还需核对功法和遗迹战斗数据。两行按需选一条。 |
| 其他测试或完整资源读取 | `./gradlew test --tests '*PackedResourcesIntegrationTest'` | 准备正常运行类路径。四个定向入口与普通 `test` 的测试源相同，可用的类以[各组声明](../../gradle/yx-verification.gradle)为准。 |
| 单独改指南 | `./gradlew yxGuide` | 在 `build/yx/content/guide/guide.zip` 查看结果，空缓存也不需要生成州城。 |
| 古迹原版箱表 | `./gradlew yxDungeonLoot` | 核对原版箱位、奖励和配方引用，输出 `build/generated/dungeon_loot/resources/`。无需施工地牢或主城。 |
| 调整东荒街巷 | `python3 tools/province_capitals/web_review/local.py donghuang --road 西岸工坊道` | [复用已有设施底图](../../tools/province_capitals/web_review/README.md)，直接读工作区改稿。只查施工加 `--check-only`；打包后只核对本城用 `--verify-jar`。 |
| 从上游构建东荒 | `./gradlew yxCityDonghuang` | 输入包括首次所需的设施和街坊。只输出本城的地形、模板、清单及检查结果；`yxGateDonghuang` 和 `yxMapDonghuang` 分别采样门洞和绘图。 |
| 准备客户端分包 | `python3 -m tools.yxbuild.push --build-only` | 复用现有分包或从 Colab 取回成品，不连接玩家电脑。日常[推送到电脑](../../devbridge/README.md#推送源仙客户端分包)直接省略 `--build-only`。 |
| 默认分包构建 | `./gradlew yxBundle` | 直接运行 `./gradlew` 或 `./gradlew assemble` 也会生成 `build/bundle/`。`build` 另执行 `check`。 |
| 单独生成完整 JAR | `./gradlew jar` | 只在需要完整 JAR 时使用。以 `build/reports/yx/artifact.json` 指向的实际文件和摘要为准。 |
| 检查实际安装目录 | `./gradlew yxBundleTest` | 测试进程只从核心 JAR、分包与依赖读取，覆盖专服和客户端两种加载方式。 |
| 输出两端安装 ZIP | `./gradlew yxDist` | 输出到 `build/distributions/yuanxian/`，外层采用存储模式，不再压缩内层 ZIP。 |
| 核对完整与拆分版 | `./gradlew yxVerifyBundle` | 独立还原两个版本的全部归档条目，检查跨包重复、遗漏及字节差异。两边默认同时读取，用 `--max-workers=1` 可顺序读取。结果见 `build/reports/yx/bundle-parity.json`。 |
| 写回指定作者的受管副本 | `./gradlew yxSyncGenerated -PyxOwner=roads` | 先改作者输入，再同步。检查列出的增删改及 `tools/yxbuild/managed.json`，不手改生成结果。 |
| 比较现有对照包 | `./gradlew yxCheckParity -PyxBaseline=/path/to/control.jar` | 对比两个归档逐条解压后的路径和字节，单独报告整包哈希。应提供来源已核对的独立文件。 |
| 同源冷、热对照 | `./gradlew yxCheckParity` | 先生成常规包，再使用空的构建目录和独立工程缓存全量生成。仅在有必要核对冷结果时使用。 |

`./gradlew jar -PyxVerify=all` 强制打包器回读每个逻辑文件。若需从源码重做所有产物，运行 `./gradlew jar -PyxReuse=off --no-build-cache --rerun-tasks`。这一轮输出在 `build/yx-clean/<运行编号>/`，不覆盖热构建目录。

## 如何判断哪些工作要重做

[分包任务](../../gradle/yx-content.gradle)在压缩前按[实际读取路径](../../tools/yxbuild/content.py)分配内容。更新完整安装目录用 `yxBundle`，需要压缩成两个下载文件时再用 `yxDist`。

- 只改 Java 且不影响生成输入或资源解码时，重新编译相关类，重建核心 JAR 和配套清单。指南正文变化只重建指南包和清单。普通合成配方变化只重建玩法包和清单。
- 修改源码里的丹方后，储物袋生成器要核对材料标签，古迹箱表要核对丹药和材料引用。灵膳变更还会检查厨房资源。它们与世界模板分开生成。只改回灵丹耗时时，其他六份安装文件的 SHA-256 应保持不变。
- 每个生成器的输出由对应的 `yxCheckLayer_<所有者>` 核对。当前工作区用 Gradle 快照识别改动，跨工作区复用时先读取实际文件计算摘要。输入与上次一致时可复用校验结果。`yxCheckLayers` 汇总结果，合并器使用前再次核对清单摘要。`yxContentPlan` 将各包需要的路径、作者、内容摘要及构件组数量写入 `build/yx/content/inputs/`。其他包或提交号变化不会单独使本包失效。
- 完整 JAR 分别使用 `build/yx/raw/` 下的 `encoded.json`、`textures.json` 和 `plain.json`。只改一张普通贴图时，`yxPackTextures` 处理 PNG，`yxPackGroups` 可沿用模型和结构的压缩组。普通配方、语言、普通方块状态和掉落表由 `yxPlainResources` 直存。`yxArchitectureCatalog` 汇总各生成器的构件，核心只保存一份[总目录](../features/runtime-resource-packing.md)，游戏按注册名提供状态、方块模型、物品和掉落入口。原件、作者输入、编译目录和运行目录的增删改由 [Gradle 文件索引](../../gradle/yx-index.gradle)记录。预建采集仍独立重读磁盘检查实际文件。
- 修改普通中文文案后，品牌、指南和物品等仍按各自使用的语言表检查。丹霞遗迹告示牌使用的功法名由遗迹配置和功法的 `translation_key` 决定；古迹构件核对 `block.yuanxian.dungeon_` 开头的中文键。只有这些输入改变时，文字修改才会触发相应结构的生成。遗迹和月洞水院输出的翻译、原版剑标签按作者合并；告示牌借用的功法名仍归原作者。

单独检查某一包时可用 `yxCoreJar`、`yxWorld`、`yxRules`、`yxBlocks`、`yxArt`、`yxCombat` 或 `yxGuide`。指南只读取专用作者目录与静态入口；其他包在缺少缓存时仍需生成上游资源、核对归属。核心单独引入编译结果、元数据、内部依赖和注册用资源。方块掉落归入核心，客户端普通模型单独分组，OBJ 分量只引用本包。单包任务写入中间目录；交给游戏前用 `yxBundle` 更新成套清单。

[任务登记表](../../tools/yxbuild/catalog.py)把作者输入、命令、所用工具、上游文件和输出归属一起交给 [Gradle](../../gradle/yx-generator.gradle)。每个任务只把声明的文件复制到空目录，子脚本也在那里按原相对路径运行。缺少输入时应补实际读取者的声明，不能把整个旧构建目录复制进来。成功后在 `build/generated/<owner>/manifest.json` 记录输入键、路径和字节摘要。普通构建不向代码、配置、指南或受管资源目录回写。

独立生成器可以同时运行。默认并发上限为 3，且不超过 Gradle 的 `--max-workers`。V8 只有中州和七州两个导出入口，最多占两个名额。后续能按城并行的任务有两个名额时就可以启动，并在启动时按实际城市数申请其余空闲名额。普通生成器各用一个名额。内存紧张时用 `-PyxCityWorkers=1` 将生成器改为串行。上游失败时，依赖它的任务不会读取半成品。

- 住宅按几何记录、分组计数和外观分别生产。仅改[贴图引用](../../tools/housing/textures.json)不应改变 Java 或住宅施工单。街坊用 `roof_shapes.json` 判定屋檐半砖；如果改了判定所需材质或几何，街坊必须更新。
- 东荒的[溪流水位](../../tools/province_capitals/renovation/region_rules/donghuang.py)由东荒单独读取。街坊施工按[职业与编号](../../tools/npcgen/street_roles.py)分配布景人；只改[服装、面容与图集](../../tools/npcgen/street.py)时，由 `yxCapitalCommon` 输出模型，汇总时补全来源摘要，城市不用重新施工。
- 八州主城从 `yxCapitalBase` 取得实际继承的地形、生态过渡带、聚落与维度设置。V8 会替换云山旧城，日常构建可省去旧城切片。要做云山专项检查时仍可显式调用 `generateWorldPlanAssets`。V8–V10 [并发导出各自负责的城市](../../tools/yxbuild/capital_exports.py)，全部完成后才交给该阶段的聚合器核验。
- V9 核对本次 V8 的八份城市清单，只接收仍在使用的中州地形和切片。其他七城使用各自重新导出的 v2 资源。V10 按各城的 `base_version` 选择底图。V11 的共用设施只从这些阶段读取中州的 v1 底图和 v3 街景，另七城由正式街坊蓝图施工。聚合仍按全部八城的实际输出核对。
- `yxCapitalFacilities` 生产城主府、宅地、千机阁和传送站等设施，`yxCapitalDonors` 在设施上组织街坊、经济板、天衡殿和折街。分城任务从底图副本出发。聚合时重验来源、完整城市身份和世界规则。城门探测窗口覆盖可能经过的列和切片；最终端口仍记录正式城市文件的摘要。
- 各作者将语言、标签成员或受管副本交给[合并器](../../tools/yxbuild/merge.py)。它检查冲突，保留无关条目及原顺序。`build/yx/raw/` 只记录原始字节摘要和每个路径的归属；打包器据此从源码或相应生成目录读取文件，逐项核对后写到 `build/yx/packed/`。集成测试从原始清单独立核对路径和摘要。`yxGuidebook` 将指南复制到 `build/yx/guidebook/`，插图沿用相同的无损 PNG 编码。最后加入指南和版本元数据。
- 整项输出交给 Gradle 缓存。打包器根据输入字节、次序、编码器、读取器及依赖复用分组。OBJ 引用在包内重新分配。校验记录还绑定当前的分量表；新组逐条还原。打包统计在 `build/reports/runtime-resources.json`。其中 `decoded_now` 和 `verified_by_digest` 分别表示本次还原数和复用校验数。Gradle 直接恢复完整输出时统计仍来自产出它的那次打包。
- `build/reports/yx/checks.json` 记录最近一次调用的任务时间和状态；同目录的 JSONL 记录开始及结束事件。区分实际执行、`UP-TO-DATE` 和 `FROM-CACHE`。单项耗时包括等待并发名额的时间，多个任务会相互重叠；评估提速时看整条命令的耗时。预建采集会再核对源码、实际类、资源、依赖和启动参数。

官道合并器逐项核对工作区副本与正式采样。只有 `city_sha256` 和 `gate_source_templates` 两项来源引用允许随本次施工自动更新；门洞位置、朝向、净宽、地坪或配置变化仍需显式同步。构建后，端口测试将独立采样结果与实际打包输入逐字节比较。`gen_road_ports.py --check` 专供要求工作区副本也逐字节一致时使用。

## Colab

选择已经准备好 JDK 21、Python 3.11+、Pillow、NumPy、SciPy、PyYAML、Node 和 Gradle 依赖的会话。提交命令只读取指定 Git 提交，不包括工作区未提交的修改。根目录 PAL 单独核对和传输。较大的对象包使用 colab-operator 分块上传工具。

```sh
python3 -m tools.yxbuild.colab -s SESSION submit --goal test --tests '*RoadGeometryTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxRulesTest --tests '*AlchemyRulesTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxReloadTest
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxTuningTest
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxCityDonghuang
python3 -m tools.yxbuild.colab -s SESSION submit --revision HEAD --tests '*RoadGeometryTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxBundleTest --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxBundle --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxDist --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION status JOB
```

省略 `--goal` 时构建 `yxBundle`；附带 `--tests` 时在装配后运行指定测试，推送会等待作业成功。只做定向测试用 `--goal test --tests 模式`，只编译用 `--goal compileJava`，单独生成完整 JAR 用 `--goal jar`。云端提交参数 `--workers` 同时设置 Gradle 和生成器的并发上限，默认 3。`yxBundle` 和 `yxDist` 作业在本次尝试的 `delivery/` 留下只读副本，状态中的 `artifacts` 列出各文件路径、字节数和 SHA-256。`yxVerifyBundle` 单独保留对照报告。

首次可以用 `--seed /content/已有的固定检出目录` 提供 Git 对象。后续按会话内的已知基底发送差量。小差量随启动请求发送，核对 SHA-256 后写入对象库；基底缺失时发送完整当次源码。云端检出按依赖顺序直接引用已有对象库。保留仍有检出依赖的基底；加 `--full` 可不使用基底。多个请求由同一会话的生产锁协调。相同请求返回原作业；失败后加 `--retry` 保留原尝试记录并重新执行。提交阶段失联时先查已打印的作业编号。

同一会话内，`compileJava`、四个定向测试、`yxGuide` 和 `yxDungeonLoot` 可以暂不展开客户端模型。完整 Git 树仍在对象库里。后续请求需要模型时，构建器在同一份固定源码上恢复模型，继续使用已有的编译结果。显式要求模型文件的任务从一开始就使用完整检出。

固定源作业用新目录检出每个提交。第一次需要静态资源时，云端直接遍历 Gradle 选中的文件，在一次读取中记录路径和 SHA-256。随后在同一检出继续打包或测试，只有资源子树相同、目录干净且索引文件完整时，才会复用索引。检查包含未跟踪和被 Git 忽略的资源。普通工作区长期复用同一目录，继续用 Gradle 增量索引。

云端按[生成任务的输入](../../gradle/yx-layers.gradle)复用同一会话中已校验的输出。选择时比较任务声明、工具、源文件路径与字节、上游输入。当前检出的生成目录由 Gradle 跟踪。借用其他检出的目录时，[文件索引](../../gradle/yx-index.gradle)会实际读取每个文件，按相对路径和 SHA-256 汇总为该目录的任务输入。借用目录损坏时保留该次失败记录，只对故障目录切回本次检出并重新检查一次。测试或编译错误仍按失败返回。阡镇场景测试直接读当前生成目录，因此保留本地恢复。

换到新提交时，如果编译结果、核心资源、内嵌依赖、版本信息、语言原件、打包工具和运行环境都相同，`yxCoreJar` 可以从 Gradle 缓存恢复整份核心。首次修改核心中的类或翻译时会重新打包。随完整 JAR 一起提交的测试会复用刚核对过的运行目录；单独提交 `test` 会照常准备资源。

运行记录在 `/content/yuanxian-build/jobs/<作业编号>/`。构建通过并校验副本后，状态中才会出现 `artifact`；即使后续测试失败，也可以按该 SHA 核对当时使用的候选。场景实测应另记实际加载路径、哈希、世界身份、操作和观察结果。仅有构建回执不能说明界面、行走或外观已经验收。

## 0.210.0 耗时对照

在同一台 Colab 上对比拆分刚完成时的 `29ab0a7c5` 和优化后的 `6d8cf83a6`。使用 JDK 21、3 个 Gradle worker、4 GiB Gradle 堆。每组先预热，再对同一处做三次改动，逐次核对两边输入文件的 SHA-256。下表为整条命令耗时的中位数，单位为秒。计时关闭 Gradle 整项构建缓存，保留工作区增量判断和已核对的压缩缓存。不含上传、排队、启动游戏或手工操作。

| 改动 | 完整 JAR 优化前 | 完整 JAR 优化后 | 更新分包目录优化前 | 更新分包目录优化后 |
| --- | ---: | ---: | ---: | ---: |
| 青铜炉壁合成产量 | 83.62 | 22.52 | 15.92 | 9.35 |
| 丹炉菜单中的 Java 文本 | 49.02 | 30.45 | 20.42 | 18.45 |
| 指南交易页正文 | 42.90 | 18.45 | 6.45 | 6.23 |
| 不改文件，重复执行 | 6.00 | 9.77 | 5.09 | 8.92 |

最后一行的差距没有稳定复现。在上述两版的工作区，把新旧命令交替再跑三次，完整 JAR 从 6.13 秒变为 6.64 秒，分包目录从 6.32 秒变为 5.41 秒。另外显式加上 `--watch-fs` 后，完整 JAR 是 10.33 和 9.88 秒，分包目录是 9.46 和 10.96 秒。文件监听那组有一轮两个版本都用了接近 18 秒。复测的 24 次命令均未实际执行编译、生成或打包任务。无改动时仍需启动 Gradle、检查依赖和文件快照，耗时随机器状态波动。

只改回灵丹的 `duration_ticks`，`yxBundle` 从 71.46 秒降到 14.96 秒。优化后三次为 21.76、14.96、11.29 秒，较早的优化版本 `cffe55d86` 三次中位数是 10.08 秒。原来有一次花了 25.10 秒生成世界模板、24.03 秒重新聚合州城，原因是古迹箱表与世界模板共用任务。拆出箱表后，成品仅有 `rules.zip` 和清单变化。上表的分包目录不包含额外的 `yxDist` 封装。

相同的 `AlchemyRulesTest` 和 `ForgingJeiRecipeTest` 共 9 项，用普通 `test` 从 10.01 秒变为 9.33 秒，改用 `yxRulesTest` 需 2.55 秒。完整的 `yxRulesTest` 用了 9.30 秒，含天衡交易的 `yxTuningTest` 用了 8.71 秒。`yxLogicTest` 从 2.94 秒变为 2.71 秒；安装目录读取测试从 13.67 秒变为 13.05 秒。这些样本都强制重新执行选中的测试。

贴图和文案另外对比 `cffe55d86` 与 `2aea802af`，两边都显式启用文件监听。每次只换一份物品 PNG，完整 JAR 从 41.40 秒降到 22.36 秒，模型和结构分组保持有效。增加或修改一条普通中文文案，分包目录从 35.60 秒降到 12.90 秒，省去遗迹与世界模板生成。分别改错生成器负责的古迹封印和剑痕碑名称，两次构建均按预期拒绝，恢复文件后正常通过。

### 生成、打包与校验

云端单独用 40,522 个方块模型测了索引任务。新目录首次建立 Gradle 快照并取得索引的中位数是 17.35 秒，直接读文件生成同一份索引是 1.03 秒。同一目录再次执行且文件未变时，前者只需 0.07 秒，若每次都重读则仍需 0.97 秒。因此固定源作业只在首次计算或索引失效时直接读取，普通工作区继续跟踪增量。

八州生成原来要先导出云山旧城，再由八州主城替换。用 `70ffb5bc6` 分开计时，完整云山导出任务单次用了 225.57 秒，日常只提取继承数据的 `yxCapitalBase` 用了 0.39 秒。两条路径使用的 36 项世界规则和维度预设一致，单独导出云山时 286 份结果与改动前逐文件一致。这里比较的是一个前置步骤，其他任务可与它并行。

州城流水线直接传给 V9、V10、共用设施的上游城市文件分别从 5,633、7,301、13,165 份减到 4,103、5,761、8,185 份，合计少复制 8,050 次。同一份文件传给不同任务会分别计数。三个阶段的输出与缩小输入前逐文件一致。

单独比较 `yxVerifyBundle` 的任务时间，顺序解码一次为 81.45 秒，同时解码一次为 42.56 秒。两次都独立读取同一套完整 JAR 和分包，100,499 条逻辑路径和内容逐项相符。日常修改普通规则时不需要重复执行这项全量对照。

### 从空目录生成客户端和专服 ZIP

测试使用同一台 8 核、约 51 GiB 内存的 Colab，JDK 和游戏依赖已就绪。每次用新的构建目录和工程缓存执行 `yxDist`，关闭 Gradle 整项缓存、生成目录复用和压缩缓存。下表每个组合测一次，记录整条命令的耗时。四次都执行了 129 个任务，客户端和专服 ZIP 的 SHA-256 分别相同。

| 并发上限 | 调度调整前（`2aea802af`） | 按实际导出任务分配名额（`9c8597acc`） |
| --- | ---: | ---: |
| 3 | 19 分 13 秒 | 15 分 49 秒 |
| 6 | 17 分 08 秒 | 13 分 31 秒 |

原来州城导出器会等整组名额空出，两个导出入口也会占满全部名额。调整后，6 个名额的对照中，共用设施生成从第 411 秒提前到第 185 秒开始。其余工作仍需时间，例如这次建筑包和世界包分别用了 77 秒和 96 秒。单次计时会受机器负载影响。

普通构建保留默认上限 3。在相近的高内存环境需要从头生成时，云端提交可以加 `--workers 6`，直接运行 Gradle 用 `./gradlew yxDist --max-workers=6 -PyxCityWorkers=6`。这次调整后，3 和 6 个名额下每两秒采样的系统可用内存最低分别为 28.3 和 23.8 GiB。只改规则时，瓶颈通常在文件核对和装配，增加分城名额不会省去这些步骤。

### 云端提交和换目录

同一份 29,249 字节差量，分别提交三次作业，小文件随启动请求发送后，提交耗时的中位数从 12.52 秒降到 6.94 秒。这里只计算提交命令到拿到作业编号和回执的时间。

在 `6df78df67` 上分别检出八次。连续三个提交只改回灵丹耗时，核心 JAR 均从缓存恢复，分别用了 126、133 和 118 毫秒。修改丹炉菜单的 Java 文本、修改一条普通中文翻译，核心 JAR 分别重新生成，读回了改过的类和语言原件。两次撤销也都从缓存恢复了原来的核心。以上是核心 JAR 单项任务的耗时，作业还要检出源码、核对资源并准备安装目录。

在独立目录用相同的三次提交内容对比 `6df78df67` 和 `fd505e586`，分别把回灵丹耗时改为 390、380、370 刻。每次从 Git 差量检出新目录，启用 Gradle 构建缓存，运行 `yxBundle`，检查交付目录并从玩法包读回原件。两个版本对应的七份安装文件逐一相同。

| 计时范围 | 给外部目录建立 Gradle 快照 | 按实际路径和字节汇总摘要 |
| --- | ---: | ---: |
| 云端工作进程启动至交付目录核对完成 | 54.85 秒 | 26.17 秒 |
| 其中，核对 25 个共用生成目录 | 28.39 秒 | 5.02 秒 |

上表均为三次中位数。两边的 25 个目录都显示 `FROM-CACHE`，仍要先确定输入内容。改用汇总摘要后，这一步少用了约 23 秒。后一次测试还复用了前一轮的储物袋、箱表及原始资源清单，因此整条作业的时间差也包含这部分收益。

再改成此前未测过的 391、381、371 刻，三次都实际执行了储物袋生成、古迹箱表校验、资源收集和玩法包打包。每次只需重新压缩 `rules.zip` 的 1,496 个条目中的一份，其他六份安装文件保持不变。云端从新提交检出到校验完成分别用了 32.84、28.40、26.64 秒，中位数 28.40 秒，其中共用目录核对的中位数为 4.81 秒。以上均不含本地上传、排队和启动游戏。

另在独立副本中改坏妖兽材料文件的一个字节，并保留文件长度与修改时间。构建记录了 `yxCheckLayer_beast_materials` 的失败，随后只恢复这一组，其余 26 组继续使用。恢复后的七份文件与损坏前相同。
