# 湾口台地集：普通世界与修仙大陆聚落

在普通主世界开启“生成结构”后，新的合适区块会出现湾口台地集。
使用 `/locate structure yuanxian:bay_terraces` 查找；该 ID 是真实注册的原生结构。
世界种子决定候选位置与四向整体旋转，内部布局使用已确认的围场、坡巷与上台民居方案。
这不是任意聚落自动设计器，也不要求切换到修仙大陆世界类型。

## 资源与几何归属

- `blueprints/regiongen/bay_terraces_v1.json` 拥有地形、河湾、建筑位置、道路连接、标高、材料及自然选址参数。草木由当地群系装饰；正式蓝图不包含预置云杉。
- 新聚落族经 `tools/buildgen/groups.py` 注册，原云山建筑仍由各自生成器拥有。
- `tools/regiongen/bay.py` 将道路交叉点、门前平台与相邻道路边缘作为共同约束求解，直线段安置连续台阶；实际方块再接受完整模板、净空、支撑、楼梯朝向、地基、河床和连通检查。
- `tools/regiongen/bay_assets.py` 生成 `build/generated/regiongen/resources`。地表逐列数据与 16×16 的 NBT 覆盖层来自同一方块结果，覆盖层保留建筑内部空气和告示牌；生成时逐块回读 NBT。
- Gradle 的 `generateBayTerracesAssets` 负责打包前生成，不手改输出。
- 生成器为当版布局（含装饰保留列）和各切片计算摘要，运行时使用对应资源；开发阶段不保留旧版布局。

## 自然生成

`BayTerracesStructure` 使用原生 biome predicate、random-spread structure set 和高度采样选址；
候选高度与高差越界则拒绝。位置不合适时不会把任意山峰削平成台地。
`BayTerracesLayout` 是有边界校验的不可变数据，`BayTerracesPiece` 保存原点、旋转、站点种子与布局身份。

包含过渡带的结构占地不超过原生引用范围。生成器在 CARVERS 阶段完成当前区块的整地，此时地表高度仍来自生成器；相邻区块的树在 FEATURES 阶段看到的也是整地后的坡面。`postProcess` 只放置当前区块的建筑和设施，模板随场地旋转，不强制加载邻区。外围逐渐接回原生高度，局部水面在规划核心内闭合。

`BayTerracesGuard` 使用已缓存的原生结构引用和旋转后的施工保留图，保护建筑、道路及其净空；矿石写入仍避让完整核心。`WorldGenRegion` 在本次区块装饰中校验整棵树，只要根、干、冠有一处撞到施工列就放弃该次生成。玩家对 `ServerLevel` 的修改不受生成保护限制。

这些改动应用于新生成的区块。已有区块不会重新施工或重种树。

## 最小检查与证据范围

```bash
python -m unittest tools.tests.test_bay_terraces
python -m tools.regiongen.bay_assets
python -m tools.regiongen.bay_assets --check
# 远程固定源，含资源、regiongen Java 单测、jar，以及普通世界生成/重启检查：
.venv-modal/bin/python -m tools.modal_runner run --preset bay-terraces-native --ref <commit> --timeout 3600
```

原生采集器 `tools/regiongen/bay_native.py` 建独立普通世界，实际执行 locate，
只用有界加载票据触发自然生成；不会 `/place` 或导入聚落方块。
先保存部分生成与管理员测试标记，重启后补齐区域，核对结构身份、覆盖层、核心地表、告示牌及标记保留。
测试票据释放后正常停服，独立交接存档开启创造与作弊。

离线通过不代表原生通过。运行结果见对应 `reports/regiongen/bay-native/`，
以 `selected/completed/unrun` 与 `checks[*].pass` 为准。
首次完整运行保留在源 `6c95bd44` 的报告中：原生定位与重启保留通过，
装饰覆盖造成 337 个方块差异，另有四处告示牌文本比较差异，故整体失败。
原版文本 codec 允许把无样式文字编码成 JSON 字符串，比较器须与等价的 `{"text":"…"}` 形式统一，仍严格比较文字和样式。
后续修复不能将该轮报告改为通过；复验使用新固定源和独立新世界。
本工具不自动执行玩家步行；玩家通行、外观、FPS、NPC 寻路和多种子原生覆盖分别记录，不能由生成检查推断。
新聚落目前没有居民、商业或剧情绑定。

0.87.0 本次实际定位、固定源、完整存档比对和用户游戏交接见
[自然生成验证记录](../testing/2026-10-25-bay-terraces-worldgen.md)。

## 修仙大陆聚落

修仙大陆将湾口作为规划聚落，使用与普通世界相同的建筑模板及地形数据。选址次数、半径、数量上限和避让距离来自聚落规则；布局尺寸、坡度、群系准入和施工保留列从当前聚落资源写进冻结规则。

`WorldPlan` 在城市和出生点确定后，对各地区进行有界、确定性选址。选中的聚落保存 ID、地区、原点、旋转、站点种子和布局哈希；地区过渡带、海面、高差、群系或既有预留不满足条件时跳过，不能强造一个悬空地点。选址仅覆盖有限核心地区，不声称实现无限外域聚落。

聚落完整占地及缓冲进入 `RegionGeometry`，由 `GatePlacement` 避让；`PlannedChunkGenerator.createStructures` 拒绝碰撞的原生结构。规划站点由 `PlannedSettlement` 调用 `BayTerracesPiece`，CARVERS 阶段整地、FEATURES 阶段放置施工切片，省去独立随机结构。`WorldPlanGuard` 根据施工保留图保护装饰写入；矿石路径继续保护整块核心。

`/yuanxian worldplan settlements` 输出冻结站点，`worldplan.json` 包含同一清单。它与主城一样是规划切片，不是原生 StructureStart；普通世界继续使用 `/locate structure yuanxian:bay_terraces`。舆图的地形采样仍是装饰前地形，不承诺展示聚落局部地表或新增聚落图标。

针对性检查为 `CapitalPerimeterTest`、现有 regiongen 测试及资源检查。`python -m tools.worldplan.settlement_native --request <fixed-source-request.json> --out <new-directory>` 只在明确授权的 Colab/Modal 工作区运行；它使用独立新世界，完整比对一个规划聚落并检查重启保留，不能代替人工手感或多种子原生验收。

0.88.0 的固定源、首轮采集器误报、复验与旧版兼容证据见 [主线聚落接入验证记录](../testing/2026-10-25-settlements-mainline.md)。
