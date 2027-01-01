0.156.2 新建修仙世界可选半径 6,000 格的小地图、8,000 格的中地图和默认的 10,000 格大地图。三档共用 V11 的八城、宗门、聚落和野外地貌资源。中、小档的覆盖参数由 `blueprints/worldplan/rules_v11.json` 的 `medium_map` 和 `small_map` 生成。建档方式见[修仙大陆说明](../worldplan/acceptance.md#1-如何创建并查看)。

0.210.2 起，修仙大陆将原版要塞的有序区块坐标存入生成器的 `stronghold_rings`。首次搜索沿用原版随机源分配和候选顺序，在独立线程池中并行查询群系。重开时校验地表规划、噪声和群系输入、要塞参数与坐标摘要；缓存缺失或不匹配时重新计算。每条工作线程只缓存有限的原始群系探针和最近一片外域邻格。地表列的缓存按坐标核对，地下洞穴仍按查询高度判断。

自动导出舆图时，`atlas.sha256` 记录导出输入及六个文件的整体摘要。地表规划、遗迹清单、采样范围或文件内容变化时会重绘；手动执行 `/yuanxian worldplan export` 总是重绘。

从 0.168.0 起，三档地图和外域共用普通地表起伏规则。 平缓台面和短陡坡由种子、原有海拔及局部起伏共同决定，台面标高随位置缓慢变化。海岸附近逐步减弱调整。城镇、宗门、官道、矿口和特色群系先按各自规则选址。普通地表的调整在工程和特色地貌周围逐渐减弱，避免破坏接路和局部地形。配置在 `blueprints/worldplan/rules_v11.json` 的 `surface_relief`。

小地图按外圈州城实际占地检查环带。某州的宗门地块排不下时，会在该州重新安排各地块的顺序。山门支路接入同州主干；超过目标长度时，规划器在预算内试换宗门落点并重新校验全网。最终存档保存采用的排除坐标与路网，重开时据此还原选址。开局矿场先检查官道干线，干线候选用尽后可检查出生州已接通的宗门支路。

> 0.128.1：中州西坡中段生成灰瓦庄园，替换已获准的31栋民居，保留外围公共巷道。大门外管家办理100枚上品灵石购房，服务器保留产权和完整禁入范围，未售出时禁入，购买后暂时对所有玩家开放；`player_estates` 与实际切片共同进入城市冻结摘要。见[庄园购买](../features/estate-purchase.md)。独立蓝图与外观预览仍保留各自证据边界。

## 东荒的折街街市

东荒折街在南驿设七家街铺，柜台右键打开购买界面，使用下品灵石。驿院面档供应熟食，客栈休整仍在回车驿院前堂。各柜台的货品、规格、售价和新食物效果见 [铺面货单](../../src/main/resources/data/yuanxian/market/catalog.json)。新增汤面与既有灵膳共用菜效位置，茶饮和糖食使用自身的短时效果。柜架、布檐、陈列件与灯具的模型和碰撞读取同一份形状定义，由 `tools/market/generate.py` 导出资源。

现行东荒店面、柜架、布檐和陈列由[折街施工器](../../tools/province_capitals/quarters/market.py)搭建。自 0.196.0 起，七店和马栏按[两城落位配置](../../blueprints/province_capitals/renovation/cities.json)排入新街区。马厩沿用预览的分栏和双扇门，三匹持久化原版马只在各自所属区块的生成阶段加入。街市模板和铺面坐标随现行 V11/v4 资源打包。七城的改造方向、两城街市的可交易范围和待完成事项见[整城与街市进度](../design/provincial-renovation/2026-12-08/README.md)。

## 地区强度与并列档位（0.132.0）

总舵书册的共享参数、区块模型及同源选框见[书册按位置生成](../features/procedural-bookcases.md)。

0.135.0-fix1修复分阁屋面中脊和八角斜缝。七州千机阁入城及街区地面分区处于[可查看草案](../features/qianji-city-layout-study.md)阶段；其后的[宅田区域规划](../features/player-land-plan.md)为七城各预留64×72格净用地，调整相邻街坊与五城城墙。以上草案均未改变正式城镇布局。

当前默认大陆使用六档地区分组：东荒 → 灵岳 → 北原 → 东海／西漠 → 南疆／魔域 → 中州。出生州为东荒，同档共用阶位与境界范围，下一档查询返回同档全部地区。相邻州和官道覆盖全部八城；魔域的两处关隘连接南疆与中州。地区分组来自 `blueprints/worldplan/rules_v11.json` 的 `region_progression.levels`，阶位来自地区 profile；冻结规则、世界摘要和道路缓存共同校验。东荒的生态群落与月度恢复见[东荒生态](../features/east-wilderness.md)。

石莲山在新建修仙大陆的东荒野外按种子择址，完整地形在州界内，并避让城镇、宗门、道路、矿洞和生态据点。地形源位于 `blueprints/worldplan/lotus_mountain/terrain.cjs`，选址配置和地形摘要进入 V11 冻结规则。区块完成洞穴雕刻后写入当前区块的山体、水池及中央战台，地表装饰避让。管理员可用 `/yuanxian worldplan lotus_mountain` 查询战台中心。

折山岭由灵岳野外的落点规则、确认的折层体素与灯苔和鳞蕨点位组成。V11 冻结规则记录地形压缩包摘要。区块在雕刻结束后写入本区块拥有的剖面，外围山脚与灵岳地表融合。独立群系 `yuanxian:folded_ridge` 定义两种自然生成条目。灯妖需要夹层地面，岩鳐需要有岩壁可攀的净空。夹层按折层剖面中的岩顶和岩底判定，灯苔使用独立的预览点位。管理员用 `/yuanxian worldplan folded_ridge` 取得入口。

自 0.153.0 起，伏莲兽由战台坐标触发。附近有生存或冒险玩家、地面完整且有足够净空时，服务器在已加载区块创建一只首领。世界按 UUID 保存占用状态，卸载后仍占用，击败后记下当时的修仙月，换月后回到待生成状态。和平模式移除会让战台回到待生成状态。定位命令的 `boss_state` 字段可查询这一状态。

自 0.153.0-fix1 起，伏莲兽使用现有水墨首领血条。血条上的境界取自遭遇配置，气血百分比和侧腹弱点状态由服务器同步。

侧甲的锁定、命中和收甲时点沿用妖兽时序，落下后对应侧腹会短暂受到更多伤害。服务器以 `beast/lotus_guard.json` 和 `beast/lotus_guard_boss.json` 为准。模型从 `art/entities/lotus_guard/author.cjs` 生成，骨骼和动画由 `tools/beastgen` 导出，包内资源由现有妖兽渲染器读取。刷怪蛋和召唤命令只创建独立实体。

前七州千机阁继续使用省城东侧署区，前三档为紧凑版、随后两档为大版。中州总舵位于御街西侧的159×170格住宅坊，撤并获准的73栋民居，保留功能建筑、庄园与原城域。`blueprints/qianji/zhongzhou_infill.json` 维护地块和楼院落位，`tools/qianji/infill.py` 保留单栋作者几何尺寸并生成台基、三格阶廊和公共路接点，`infill_export.py` 写入当前城市切片并核对保留楼体、原路与方块实体。总舵包含五层主阁、功能院落、高廊和水亭；常驻云气、流光和间歇阵纹、山河异象由迁址后的同一阵枢驱动。任务榜迁入办事廊，城市身份及原任务规则保留。详情见[千机阁署区](../features/qianji-halls.md)。


> 0.115.0：八城增加 25 处传送亭台。选址权威为 `blueprints/capital_waystones/sites.json`，材料和构件尺寸为同目录 `materials.json`；`tools/capital_waystones/generate.py` 在正式 v4 模板上构造并逐块回读，保留原方块实体 NBT，随后重算 V11 冻结摘要。`CapitalGameBundle.waystones` 与模板共用局部坐标，名称、坐标、朝向和 Waystones 方块类型进入清单身份。`CapitalGamePlacement` 在当前 FEATURES 区块内放置石碑双块及延迟 BE；可选适配仅在装有 Waystones 时加载，原生 BE 首次加载后建立并保存身份，不在区块加载时重放建筑或补块。未安装 Waystones 时只保留亭台建筑。外观由用户进游戏查看，不能把资源检查称为玩家验收。

> 当前开发策略（0.105.0）：仅打包 V11 规则、v4 主城资源及当前运行需要的聚落资源；只注册当前世界生成 codec。历史目录作为现有生成链的中间输入，不随 JAR 交付；不提供旧档兼容、资源别名或历史资源校验。以下早期版本的保留策略仅是历史记录。

0.107.0 官道随区块生成，沿用 A 青石官道与危险路段护栏；正式公共出口和门内只读地坪由当前城市资源导出。布局在独立线程计算并压缩保存，区块完成洞穴雕刻后、装饰前直接写入道路，结构与装饰避让道路实际范围。0.112.3-fix1 在完整路幅高度拟合失败后反馈约束来源并有界绕行，保留必经出口、全通和共享展开预算；新世界宗门选址同时保护双方完整缓冲和出口外转向空间。0.113.0-fix1 将省城公共接坡改为独立规划、同城道路共用的通行面，并统一道路地表与标高区间采样；限制陆地省城的地形锚点不低于配置海平面，避免按海底高度落位后与官道接坡要求冲突；普通路点仍要经过，但其天然高度不再作为硬性标高。完整行为与命令见 [道路说明](../features/intercity-roads.md)。本版游戏效果由用户实看。

[原包两城实验](../../tools/roadweaver_probe/README.md)保留原结论：野外道路已生成，原包匹配铺装未连续接门，CPU 全域精采样请求发生回退；不能用新原型的结果覆盖该实验的失败，也不能把开发者画面或局部映射步行当成全路程玩家验收。

八州整城蓝图统一从 `blueprints/province_capitals/blueprint_plan/catalog.json` 进入。七个区域城采用 `manor_relayout` 后端及 `layouts/<region>.json` 正式 authored 布局：原尺寸七府、地标内收、住宅由 437 减至 386 栋，51 栋原功能建筑保留；私院归属、公共院场用途、城门首层和全路幅 XYZ 均落实到实际施工。`runtime.py` 使用同一规划导出当前默认 V11/v4 资源，`compile_v11.py` 聚合七府与现有中州；入口、地形、舆图与生活岗位共用主城 manifest。新布局组经 `tools/buildgen/groups.py` 注册。府邸使用现有注册构件，保留架空层，独立样板土块不覆盖城内河海沟谷。独立 SVG、三维和试放包仍可单独生成；中州沿用原城主体，西坡庄园的局部替换见本页庄园说明。见[接入说明](../features/default-manor-capitals.md)和[工具说明](../../tools/province_capitals/blueprint_plan/README.md)；[最初灵岳试验记录](../testing/2026-10-30-lingyue-blueprint.md)只对应其当时固定源，不能作为后续改动的验收结论。

原生分批放置先落地全部地形和建筑，再放跨分块完整组件与依赖相邻分块支撑的注册墙牌。清单为全部保留方块实体提供 `block_entity_checks`，同时保留导出原始 NBT 摘要和保存世界的字段回读预期；方块审计通过不能替代招牌文字等内容回读。

八城本次已完整导出，中州也已完成整城模板放置。用户最终取消严格审计和行走测试；三处原版楼梯转角状态差异及原失败保留，不能称严格验收通过。来源与交付边界见[八州整城蓝图交付](../testing/2026-10-30-all-capital-blueprints.md)。

后续按用户要求删除中州南门外三块原作农田，恢复自然地形及植被，并同步院场引用。当前生成源、基础资源与蓝图预览已更新，之前的试验包和游戏存档不自动更新；见[农田删除记录](../testing/2026-10-30-zhongzhou-farmland-removal.md)。

> 0.103.0 候选：[V10 八州环境接入](../province-capitals-v10-integration.md)新增八州非房屋地标、七州庭园与城防；八城使用独立 v3 资源，旧 V1–V9 继续冻结。正式 Colab 构建及原生验收待 Terra 统一执行。

0.103.1 新建世界使用 V11，独立 v4 资源仅替换符灯和晒布架；V1–V10 保留，旧城不迁移。实现与获取方式见[符灯与晒布架](../features/street-furniture.md)。本轮游戏内查看由用户完成。

> 0.102.0：新建世界使用独立 `planned_v9` / `planned_source_v9` / `yuanxian:worldplan_v9`。七城改用 v2 authored 总图和建筑族，中州继续引用 v1；V1–V8 codec与资源保留。H → 天下 → 舆图点击城标可确认传送，由服务器验证冻结身份、加载预算和安全落点，取消保留视口。资源边界见[V9接入](../province-capitals-v9-integration.md)，网络与生命周期见[城标传送](../atlas-city-travel.md)。[基础验证](../testing/2026-10-29-province-capitals-v9.md)已覆盖正常构建、资源审计、32项Java及地图确认/取消原生场景；玩家外观、手感、FPS和多人仍未验收。

> 0.101.0 八州正式接入：全新 `yuanxian:cultivation` 使用独立 `planned_v8`，八州各一主城（含魔域）。中州完整城域保留 absolute originY=0，地基 heightfield 与稀疏 NBT 按当前区块消费；规则、资源摘要、城址、出生、聚落/宗门避让和地图共享冻结计划。固定源 `37985bd5` 已完成正常构建、资源审计、八城登记与代表区块原生检查、受控 V7 旧档加载及舆图开启；完整城体步行、水流、FPS 和玩家外观仍未验收，详见[验证记录](../testing/2026-10-29-province-capitals.md)。[运行时说明](../province-capitals-game-runtime.md)中的 V1–V7 codec、旧 frozen 资源、存档和已有出生不迁移。

> 0.100.2：全新建档默认选择 `yuanxian:cultivation`；手动切换世界类型仍有效，“重建”保留来源设置。专用服务器仅在 `level-type` 缺省/空白时采用该默认值。已有 `level.dat`、显式 normal/flat/custom、冻结 V1–V7 世界计划均不迁移。以下 opt-in 描述为历史行为。

> 2026-10-29 设计阶段：[八州独立地标与两城环境样板](../province-capitals-environment-design.md)提供八种非房屋核心物、灵岳/东海庭园街景和城防三维稿。尚未接入正式世界资源、功能或新布局版本，等待玩家确认视觉方向；当前游戏仍使用上述 V9。

# Seeded Cultivation Worldplan

区域与建筑群共同生成的首个离线样板见 [河谷区域工具](../../tools/regiongen/README.md)。
它使用独立的纯 Java 规划 CLI 与既有云山建筑，输出体素、SCHEM 和三维预览；
尚未接入世界类型、区块生成或运行时准入，不改变本文 V1–V4 的冻结算法。
第二份已选布局“湾口台地集”独立接入普通世界原生结构，见 [KB65](65_bay_terraces.md)；
0.88.0 将湾口聚落接入 V5 统一规划；0.89.0 的 V6 另接入第一章六处阡镇建筑，见 [KB66](66_qianzhen_region.md)。旧算法各自保留冻结行为。

> 0.64.0 更新：[完整云山 V4 与商业服务](58_yunshan_living_city.md)。本页保留所述历史版本的范围；该历史版本默认 V4；0.89.0 起新世界默认 V6，第一章建筑接入见 KB66。


0.59.0 adds the opt-in `yuanxian:cultivation` world preset. The existing normal world and the legacy region generator in [13](13_region_topology.md) remain available and are not migrated. This note supersedes legacy region-layer deferrals only for the new preset.

The owner-facing rules, creation instructions, CLI, safety model, constraints and acceptance procedure are in [Worldplan acceptance](../worldplan/acceptance.md).

## 地图首领（0.244.1）

- 场地、邀战点、群系和奖励由 `blueprints/wilderness/dungeons/boss_grounds.json` 定义。`tools/dungeons/arenas/` 复用古迹组件库，编出施工列和开战前后的方块差分，摘要进入世界规则。双阙复用通天之阶的原点和旋转。
- `ArenaPlanner` 在既有聚落、道路、矿场、生态据点、奇观和古迹规划完成后选址。`ArenaPlacement` 按施工列接坡，保留外缘原土和植被；配置在 `trees` 的乔木和通天之阶的树木由 `WorldPlanVegetationPlacement.plant` 调用原版树木特征。舆图和 `/yuanxian worldplan arenas` 读取同一布局。
- 青丘月泽位于灵岳层瀑石海。`tools/dungeons/arenas/qingqiu/` 将山涧、白梨林和祠院一起编入施工列，湖心使用含水的下半砖。九尾照壁与湖心相距较远，先记录参战者、点亮石刻，等参战者进入浅湖且湖心区块已能处理实体时再召出九尾妖狐。战斗范围以湖心为圆心。
- `ArenaRuntime` 处理守场、邀战和脱战。`ArenaLedger` 记录场次、双方实体 UUID、参战者、首胜者和本场换过的方块。复原时比对现场，玩家改过的方块保留。`ArenaCombat` 用最终损血判断切磋，禁止场外干预。
- 拳场木桩和剑坞桅杆用 `SCENERY` 层绘制，不参与碰撞或场景换块。同格的甲板照常承重。裴守灯在尸王冲阵时、照魄孔雀在收翎时，均由 `NascentBossEntity.hurt` 在本体实际损血后处理失衡。孔雀只保留本体命中部位，落翎不遮挡羽雨。
- 元婴首领参数在 `blueprints/beasts/nascent_bosses.json`，外观在 `art/entities/pei_shoudeng/` 和 `art/entities/zhaopo_peacock/`。运行 `python3 -m tools.beastgen.nascent` 更新两名首领、首胜物品和法器；三位修士的住处动作仍由 `tools.beastgen.human` 生成。

## Ownership and generation

0.59.1-fix1 makes new cultivation worlds use `planned_v3` / `worldplan_v3`. `rules_v3.json` restores the exact V1 biome as the source; `WorldPlanEcotone` consults eight unmodified source samples at a maximum Euclidean radius of 32 blocks. Only authored incompatible group pairs receive a transition biome. A transition never feeds into another sample, so it cannot propagate into the interior or depend on visit order. Outside this local neighbourhood the original biome ID, including `grove`, is retained. The canopy-safe spawn and city audit remain in place.

V2 was too broad: averaging climates changed entire biome interiors and displaced the snowline. The V3 regression measures original snow-type retention in the reproduction area, plus both original endpoints and the maximum transition width. `legacy_v2_hashes.json` and jar-derived V2 sample fixtures preserve already-created V2 saves.

0.59.1 originally made newly created cultivation worlds use `planned_v2` / `worldplan_v2`.
`rules_v2.json` adds a bounded continuous climate field and ordered temperature/moisture biome bands over the unchanged V1 geography. Core regions and outer cells blend climate with the same deterministic spatial ownership; the radial core/outer transition blends both sides. No per-block random biome dithering is used. Climate configuration is frozen into the save.

Existing V1 worlds retain their codec, algorithm, terrain, biomes and city templates. `legacy_v1_hashes.json` pins the released frozen rules and 35 NBT resources; generation fails on drift. The 0.59.0 jar-derived test fixture pins three seeds and 51 sample coordinates. New ecology therefore requires a new world, not a `/reload` or deletion of chunks from an old save.

New V2 rules enable `clear_spawn_canopy`: decoration cannot place a canopy anywhere above the spawn pad, and first-world creation caps `spawnRadius` at the pad radius. Player builds and existing worlds' gamerules remain untouched; older frozen V2 rules without this flag keep their previous behavior.

- `blueprints/worldplan/rules_v1.json`: authored macro rules and terrain profile weights.
- `blueprints/worldplan/yunshan_placeholder_v1.json`: the placement fixture of the four tracked Yunshan buildings. The missing external full D1 city is not recreated by assertion.
- `tools/worldplan/generate_assets.py`: compiles the original Yunshan blueprints, validates paths and services, cuts exactly 35 complete 16×32×16 NBT tiles, and writes frozen rules and the native world preset under `build/generated/worldplan/resources`.
- `worldplan/WorldPlanRules`, `WorldPlan`, `WorldPlanExporter`, `WorldPlanCli`: pure JDK/Gson core. The CLI and runtime use the same planner, not independent approximate implementations.
- `region/runtime/RegionGeometry`: optional frozen shape and site reservations. The old RegionGraph constructor and canonical legacy JSON stay unchanged when geometry is absent.
- `worldplan/runtime/PlannedChunkGenerator`: binds the actual world seed in `createState`; constructs the real settings-backed RandomState rather than using ChunkMap's dummy state for custom generators. It preserves native underground generation, implements the plan's surface in NOISE, delegates surface/carvers/decorations, then emits the one tile owned by the current city chunk.
- `PlannedBiomeSource`: reads holders only after registries bind; retains the native underground cave biomes and chooses surface ecology from the plan.
- `WorldPlanReservationMixin` protects ordinary WorldGenRegion writes; `WorldPlanOreMixin` protects the native OreFeature direct-section path. Decoration scopes are thread-local and closed in try-with-resources. Player edits are not blocked.

## Persistence and scope

Frozen JSON rules and a plan fingerprint are encoded in the generator in `level.dat`; tile resource hashes detect incompatible resource replacement. Do not mutate released V1/V2/V3 algorithms or remove their assets when old saves still use them. Introduce versioned algorithms and assets instead. Full chunks are never rebuilt from the atlas.

The core is a 4000-block radius, with a continuous terrain blend into stateless outer cells. Outer queries inspect only a bounded neighbourhood and return stable coordinate-based region IDs. Negative coordinates use floor. Queries and exports do not force chunks.

RegionRuntime and the finite core world-sim graph use the same planned geometry. GatePlacement avoids the city reservation. Wilderness reads outer ecological profiles but does not invent infinite ledger people. Region tier is not a player realm index, and the existing realm demographic balance has not been rewritten.

The city is emitted in chunk generation rather than as a vanilla StructureStart, so its lookup entry point is `worldplan city`, not a fictional `/locate` structure ID. Macro dashed routes are graph relationships, not generated highways. Maps sample pre-decoration terrain and cannot substitute for real chunk or visual evidence.

## Checks

The [0.59.1-fix1 local-ecotone verification record](../testing/2026-10-17-worldplan-local-ecotones.md) records V3's original-snow retention, seven native biome samples, mapped traversal, spawn/city checks and V1/V2/V3 reopen compatibility.

The [0.59.1 owner-PC and cloud verification record](../testing/2026-10-17-worldplan-ecology.md) records the initial canopy failure, the final scoped checks, the conservative uncovered-dirt limitation and the matching jar hash.

Focused cloud build: `.venv-modal/bin/python -m tools.modal_runner run --preset worldplan-build --ref <commit> --timeout 1800`. This generates/checks owned resources, tests worldplan/region and direct simulation consumers, and builds the jar. The owner-authorized DevHost client can separately verify old V1/V2 worlds, new V3 local ecotones and the audit classifier.

`audit_city` retains `raw_differences` and raw block hashes. It reports `natural_changes` separately only for expected grass becoming plain dirt while the original template's opaque cover is still intact. `differences` and `complete` refer to the remaining changes; `strict_complete` requires raw equality. Missing roads/walls, uncovered dirt edits and altered cover are not ignored. Exact reverse-order hash tests disable random ticks explicitly; gameplay audits keep normal random ticks.

Run `tools/worldplan/ci.py` in the isolated cloud environment configured by the feature workflow, or the separate commands in the acceptance document. Checks cover generated-resource round trips, 510 seed layouts, legacy region parity and sim boundaries, real NOISE columns, city tiling, save/restart, opposite visit order, preservation of a player-placed marker, ordinary-world opt-out and native client images. Results live in `reports/worldplan/`, not in an assumed pass statement in this note.

The normal project workflow and shared [world contracts](../contracts/world.md) continue to apply. This feature used GitHub Actions because Modal credentials were not available in the conversation environment; it did not fall back to the owner's Windows machine.

## In-game ink atlas (0.67.0)

H → 天下 → 舆图 opens a native independent screen in the approved 素纸淡墨 style.
It shows region names/borders, coarse land/sea and the local player's position, with pan,
zoom, overview, locate and return. It displays the complete bounded core including unexplored
areas, not an exploration fog map. The dashed core limit is an administrative boundary, not a coast.

`WorldAtlasSampler` reads only the current save's immutable `WorldPlan`: V1–V4 retain their
frozen rules. The server's one-plan `WorldAtlasCache` samples on a dedicated background thread,
returns LOADING through the existing throttled `WorldSimQuery.ATLAS`, and releases its work at
server stop. Neither sampling nor rendering requests game chunks. The reply contains a 256²
packed grid, at most 16 literal region names/centres, bounds and a plan fingerprint; no seed,
city templates or second ledger. The atlas works even when the world ledger is inactive.

Protocol 35 adds the nullable atlas section to the existing snapshot. Decoding bounds the
region count/text, raster and dimensions and rejects unknown cell owners. Client disconnect
clears snapshots/textures; resource reload releases textures. Java2D paints immutable images
in a background worker, with render-thread uploads; it uses the included OFL typefaces.

Ordinary worlds show an explicit unavailable message. The view is always of the overworld;
other dimensions hide the player marker. Players outside the bounded atlas can still browse it,
with an explicit message. Map samples omit vegetation, terrain details and player edits; coast
loops smaller than 12 sample cells are suppressed for readability. This does not alter generation.

Focused fixed-source Modal presets: `atlas-build` and `atlas-runtime`. The latter uses mapped
H/click/drag input on a real client for the entry, map and ordinary-world message. Actual evidence
and limitations are recorded in `docs/testing/2026-10-19-world-atlas.md`.

## 0.107.0 八城官道生成

0.211.0 新世界的入口是 `ShudaoPlanner`。`WorldPlan` 选址时预留转向空间，`RoadSurvey` 并行连接城门、关隘和山门。`RoadFoundation` 在全幅并集上使用 `RoadGrade` 计算半格标高；`RoadApproach` 和 `RoadTower` 负责换层。缓存格式 8 中，`at` 表示水平占地，`treadsAt` 返回该列各层的固定踏面。桥墩、洞廊、井道和阶楼使用 `RoadConstruction` 统一计算写入及避让范围。创宗支路独立保存在 `provisions`，不加入开档施工切片。见[山路、桥廊和阶楼](../features/intercity-roads.md#02110-山路桥廊和阶楼)。

0.207.0 起，`RoadTerracedHub` 组织单轴和双轴台地、复合岔口，`RoadJunctionGrades` 统一求解各枢纽与引道的标高。`RoadStairPlanner` 确定踏面后，`RoadHubFinishes` 在石缘安放设施。`RoadDirections` 按冻结路段计算去向，`RoadSignpostBlock` 在玩家读牌时查询宗门名。施工、检查和缓存范围见[错台广场和指路牌](../features/intercity-roads.md#02070-错台广场和指路牌)。

八城自动规划、正式关隘、共享路口、生成预留和路网缓存以 [道路说明](../features/intercity-roads.md) 为准。核心实现为 `RoadGeneration`、`RoadLayout`、`RoadChunkPlacement` 与 `PlannedChunkGenerator`；布局按区块记录列，摘要及世界身份不匹配时拒绝加载。门内只读地坪来自正式城市资源，旧世界已生成区块不回填。四个规划聚落尚无专用接入支路。
> 0.124.1：官道路口按实际分岔关系统一生成平台及外围接坡；东荒府前以精确半格宽阶接到真实门洞。规则与检查范围见[道路说明](../features/intercity-roads.md)和[七府接路说明](../features/default-manor-capitals.md#道路与住宅完成面)。

0.196.0 的东荒和灵岳在 V11 聚合前由 [两城施工器](../../tools/province_capitals/renovation/runtime.py) 根据整城研究稿及完整原生建筑模板重新组装。正式地形、入口、岗位、交易柜台、马匹与绞盘门槽同批生成。两城布置参数位于[施工输入](../../blueprints/province_capitals/renovation/cities.json)。

0.198.0 接入北原朔仓城。0.199.0 接入东海、西漠、南疆和魔域。四城的 [街坊施工器](../../tools/province_capitals/renovation/streetscape.py) 读取同名 JSON（墙线、设施、街路、门前接巷与店种）及 NPZ（地表、景物、1/64 格构件、材质与近景人物），从 V11 现有原生模板搬移功能建筑和岗位。总图的高度为脚底，地形文件记最高承托格。官道入口取正式门洞，东海南门、西漠北门、南疆南门、魔域南关与北原南关均按当前城域接路。

0.208.0 起，[街区施工器](../../tools/province_capitals/quarters/runtime.py)在 V11 切片前重建七座外州城的街市及八州天衡殿。东荒一并重建问程亭、市厅与沿街民居。构件复用城主府的单格模型、碰撞、旋转和物品形制。天衡殿原有的交易设施和站位仍由原服务管理。中州只改殿院涉及的切片。

0.247.0 起，七州的[房屋施工器](../../tools/province_capitals/renovation/houses/construction.py)沿用[确认的图纸](../design/seven-city-houses-20261228.md)，从本城街坊取用陈设，在入口和岗位落位后重做旧屋、院宅、亭楼与千机阁。西漠保留平顶和上人露台。正式施工与预览共用门窗、床位和方块实体的保护规则；整城步行检查覆盖千机阁各层，排除桌柜和坐凳作为踏步。中州沿用原来的施工流程。

[细部施工器](../../tools/province_capitals/renovation/street_details.py)保留各地城门、住宅和桥栏等细部，按页号和区块内列号读取外露面与碰撞。东荒、灵岳、北原的独立街市稿提供铺位和人物落点；另四城在同名整城 JSON 的 `market_detail_layers` 里按左闭右开的行号区间指定要替换的 NPZ `details` 图层。重排原稿时同步区间，避免裁到隔壁住宅。街坊人物只在客户端附近显示，正式岗位仍绑定 WorldSim。

[街市构件](../../src/main/java/com/example/yuanxian/market/QuarterBlock.java)在服务端用城内坐标、方块和形制确定所属店铺，柜身与柜面货品共用货单，见[物品配置](../../src/main/resources/data/yuanxian/market/catalog.json)的 `shops` 和 `street_offers`。在其他地点摆放同形制不会开店。[新增树位](../../blueprints/province_capitals/quarters/trees.json)由 `generateQuarterNativeTrees` 采集原版种植土和备选树形。施工器先确定店面、挑檐、台阶和通路净空，再给总图上的树和新增树池选整株树形。各朝向和尺寸都放不下时，新增树池还会尝试原版备选树形。

以下为原街市稿的来源与落位历史，当前铺面以街区施工器为准。

0.203.7 起，东荒折街也交给细部施工器落成。[预览转换脚本](../../tools/province_capitals/renovation/market_preview.py)把 12 月 7 日体素预览里的铺面、灯串、匾额、拱桥和人物换算到城坐标，结果存为 [donghuang_market.npz](../../blueprints/province_capitals/renovation/donghuang_market.npz)。预览改稿后要手动重跑这个脚本。施工时 [donghuang_market.py](../../tools/province_capitals/renovation/donghuang_market.py) 照预览铺街面，再从预览柜面中心认出柜格和买家站位。预览里的溪是一条东西向的直流，游戏里的溪却斜穿街西，所以落地构件压到水面的列会补砌灰石板驳岸，整件落在水上的溪石和草药则不放。预览拱桥平移一格，对上三驿主街，原来过溪的石堤拆掉，桥下通水；道路净空和步行检查都以桥面为准。街坊方块里铺满一整层四分之一格的格子会向寻路报告为实心，NPC 因此能把桥面当地面走。马厩仍用整格蓝图。

0.203.8 起，灵岳南关下市也交给细部施工器落成。[灵岳预览转换脚本](../../tools/province_capitals/renovation/lingyue_preview.py)重跑研究包里 12 月 8 日扩街稿的 `furnish()`，按 `cities.json` 的 1.5 倍水平比例把铺摊、药廊、灯串、横匾和人物换到城坐标，结果存为 [lingyue_market.npz](../../blueprints/province_capitals/renovation/lingyue_market.npz)。预览改稿后要手动重跑这个脚本。灵岳地形把预览地表取整后放在 `rint(L)+lift` 格，路面在这一格顶上，所以细木作整体抬 `lift+1` 格；整城景物跳过这段街市盒子。施工时 [lingyue_market.py](../../tools/province_capitals/renovation/lingyue_market.py) 把铺前贴地石台和四段主街按预览宽度铺成石板，再从预览柜面中心认出 16 个交易柜和买家站位，其余 9 处铺摊和药廊五柜只有陈设。步行检查对灵岳只验街铺，上城的城主府、地标和 31 号台地住宅在改街坊前就走不到。

斜放构件另存一份 `slants`：碰撞仍用 1/16 条带（材质带 `SLANT` 标记，不出面），渲染时每格只画裁好的凸多边形。几何记录面位为零即为多边形，首字节是顶点数，顶点按 1/192 格存成单字节，逆时针朝外；[区块模型](../../src/main/java/com/example/yuanxian/client/market/StreetModel.java)按扇形拆成四边形。打包时还会剔除紧贴另一块直角构件、被它整片盖住的面，盖住它的那块所在格被让空时不剔。灵岳下市因此从约 108 万个面降到约 18.5 万，东荒折街从约 9.2 万降到约 7.3 万。

0.203.9 起，北原夜市也交给细部施工器。12 月 12 日的整城预览是 three.js 页面，源码存在 [beiyuan-warmstreet.zip](../design/provincial-renovation/2026-12-12/beiyuan-warmstreet.zip)。[北原预览转换脚本](../../tools/province_capitals/renovation/beiyuan_preview.py)解开源码，用 node 运行 [beiyuan_preview.cjs](../../tools/province_capitals/renovation/beiyuan_preview.cjs)，在沙盒里重跑 `buildCity()`，取出 `marketFine` 里的摊位、灯串、暖炉和桌凳，以及 `person()` 画出的行人。贴图直接取预览 `marketAtlas` 的像素再乘构件颜色，结果存为 [beiyuan_market.npz](../../blueprints/province_capitals/renovation/beiyuan_market.npz)。北原地表与预览逐格相同，所以细木作水平不缩放，只抬 `lift` 格。预览构件常越过格线零点几厘，取整后会在邻格留下 1/64 薄片，转换时收回格内，否则柜前整排格子都会算作占用。施工时 [beiyuan.py](../../tools/province_capitals/renovation/beiyuan.py) 从预览柜面中心认出八个交易柜和买家站位，原来整格搭的摊位、链条灯串、篝火和食桌都去掉了，城墙与街巷照明照旧。本机没有北原捐赠数据，需要用 Colab 或旧的 `/tmp/yx-town-spawns-*/donors` 整城重建。

### 城门、墙身与角楼（0.204.0）

从 0.245.1 起，东荒南北两门、灵岳和北原的值房由城防施工器定位台基，[街区施工器](../../tools/province_capitals/quarters/architecture.py)按各州的营造用料搭建值房。种树时为屋身和挑檐留出空间，北门的开间朝北。

[城防施工器](../../tools/province_capitals/renovation/defences.py)统一处理七城的绞盘、门槽、门街及官道端点。东荒南关保留木廊，北关双亭和北原雪楼见[北关施工器](../../tools/province_capitals/renovation/northern_gate.py)，灵岳双楼见[石阶南关](../../tools/province_capitals/renovation/lingyue_gate.py)。三城四关的[横匾和挑灯](../../tools/province_capitals/renovation/gate_fittings.py)按朝向写入街坊网格，切片时检查匾面和两边灯芯。

北原及另外四城的墙身、基脚、压顶和台沿用料由[各城配置](../../blueprints/province_capitals/renovation/cities.json)指定。[砌体处理](../../tools/province_capitals/renovation/masonry.py)在搬入设施前按墙线选墙列，水门保留原有船道。细木作里的门台石面和七府营造的实体城砖共用[城砖纹理](../../tools/lord_manors/town_materials.py)。中州的三座门楼与敌楼由[中州建筑模板](../../tools/province_capitals/central/game_models.py)生成，[城墙施工器](../../tools/province_capitals/central/game_world.py)把墙端接到门台侧面。

### 七城街巷和街市人物

七城把接巷、门台、踏步与封边、主街中线和设施站位记入地形清单的 `lamp_clear_columns`，按本地 Z、X 排列，位图编码与 `decoration_columns` 一致。区块生成最后补放路灯时，选址跳过这些列，测量路宽时仍按实际铺面计算。

0.209.0 起，[街道定坡](../../tools/province_capitals/renovation/steps.py)按通行轴线和门台定半格标高，整排投到路肩。单级缓坡用底半砖。连续陡坡至少三格宽，左右各留整石封边，转弯前铺平台。非通行侧保留整石挡墙。半砖和楼梯从[道路构件表](../../config/roads/prototype.json)按整砖取同一纹理。陈设落位后，[接坡器](../../tools/province_capitals/renovation/approaches.py)将落在高差地形上的巷尾延伸到能从陆门走到的街面。[检查器](../../tools/province_capitals/renovation/checks.py)按实际踏面、朝向和净空逐段核对，另查室内岗位可达性。

0.263.0 起，州城[景观树](../../tools/province_capitals/vegetation.py)、[中州庭树](../../tools/province_capitals/central/game_world.py)、七府和千机阁与野外共用[树形和叶距生成器](../../tools/texture_pack/planting.py)。中州在种树前预留千机阁、西坡庄园、天衡殿和原有建筑的外框，避免后续改建截断邻树。总舵先建阶廊和路基，再按成品坡面检查每株树的种植土和枝冠。树池、房檐和道路有冲突时按整株选择朝向和大小。六面带皮的木块用于横枝、气根和板根，整树采伐按同种原木归属处理，排除玩家放置的木料。

[野外树形](../../src/main/java/com/example/yuanxian/worldplan/runtime/LandscapeTrees.java)按规划世界注册表中的树种匹配。原版树特征仍负责选址、附属物和叶距更新；区块装饰使用整株暂存和保留区检查。通天之阶在本区块内试放。古迹的枫叶和野外红枫共用五种方块，树冠按六面邻接设置自然叶距，作为建筑材料使用的叶块保留。客户端资源包独立于服务器施工，入口和导出见[源仙树木](../../tools/texture_pack/README.md)。

东荒溪流从北向南逐排取两岸的低点，按[整城配置](../../blueprints/province_capitals/renovation/cities.json)中 `river.runout` 的距离在低岸上游降水位，再按 `river.depth` 下挖河床。拱桥和水关沿用这条水线。检查沿河街巷时也要查看游戏中水流更新后的地面。

西岸工坊道和西坡坊巷沿溪段由 `river.west_bank` 定线。`routes` 使用成品坐标，标有 `splice` 的路段只替换两个接点之间的旧线。[东荒施工器](../../tools/province_capitals/renovation/region_rules/donghuang.py)在 `rows` 指定的范围内（末行不含）撤下样稿斜桥，按水边而非河道中线留砾滩。以整幅路面加两侧桥栏覆盖的水域定跨，先落石桥台和木桥，再铺两岸街道。桥头的灯随栏柱落位，`landing_clearance` 内及与桥面齐平的整段直街不再补放街灯。工坊道与北侧市坊之间的高差由 `landmark_terraces` 和五格宽的工坊市阶衔接。

东荒、灵岳和北原按[街路规则](../../blueprints/province_capitals/renovation/streets.json)从实际门槛接巷。[接路器](../../tools/province_capitals/renovation/access.py)在已铺街面上选择可接入的位置，避开院墙、柜台与地标占地，按两端高度布置台阶。七城在城墙、街坊和整株景观树落位后，从陆门检查住宅入口、生活点、地标、摊位和支巷；灵岳早期仅检查街铺的限制已取消。东荒谷壁与城外共用岩层配置，沿坡延伸到谷底平地边缘。

[整城配置](../../blueprints/province_capitals/renovation/cities.json)里的 `landmark_terraces` 给出各层台地的本地边界（右端和下端不含）、顶格高度和铺面。`landmark_streets` 使用成品坐标，同名路替换总图旧线。东海、西漠和魔域在原街坊基础上分别补上巨盘临埠阶、承露前街和玄鼎炉坊道。`street_landings` 按路名、矩形边界和承托层标高指定平台，魔域地火鼎路在天衡殿门外接平。灵岳下市只在店前石台和同高街面之间接平浅沟，保留水渠、台阶和原有柜台。

街坊切片按施工顺序裁去同平面重叠的部分，斜摊按投影轮廓裁面，碰撞和光照沿用原占格。[街市人物](../../tools/npcgen/street.py)沿用预览中的位置、朝向和职业，按相邻摊位选择不同的工装和姿态。各城的 `YXP2` 文件只记录落点和外观编号等实例数据，骨架与像素图集由七城共用。客户端只绘制附近已加载的布景人物，柜台负责交易，世界模拟中的居民仍使用各自的化身。

## 0.200.0 八座地标与多方块识别

[八件雕塑的建模源](../../tools/landmark_sculptures/__main__.py)各自维护体素场，共用材料表和跨格刻纹。美术改稿后用 `python3 -m tools.landmark_sculptures` 导出，附加 `--check` 可核对逐格数据、纹样和索引。导出需要 NumPy 和 SciPy，会检查从基座上方截取的主体是否连通。日常构建由[地标施工器](../../tools/province_capitals/renovation/landmarks.py)读取[一体化蓝图](../../blueprints/province_capitals/renovation/landmarks.zip)。每条 `.cells` 记录依次是有符号的局部格坐标、构件角色及按 X、Y、Z 排列的 4×4×4 个材质编号，0 为空气。原点由 `index.json` 标注。`.engraving` 收录古剑与玄璧的跨格纹样。中州只替换原悬桥上浑仪的占格；另七城完成街坊布置后复核每一格。

[地标格表](../../src/main/java/com/example/yuanxian/worldplan/landmark/LandmarkPattern.java)按页号和区块内列号定位构件。服务器每座只用一个[核心](../../src/main/java/com/example/yuanxian/worldplan/landmark/LandmarkAnchor.java)，缓存已加载分块的核对结果。换件后复查所在组，打开和结算时复读整座。缺件时显示整格原料；分块未载入时暂停结算，保留已知形态。稳定雕面交给区块编网，修复成形时按多方块丹炉的成形时长短暂绘制整件。古剑、玄璧沿用[流光配置](../../blueprints/province_capitals/renovation/landmark_lights.json)。

玩法见[游戏指南](../../guidebook/getting_started/capital_landmarks.md)，费用、间隔及恢复量见[地标规则](../../src/main/resources/data/yuanxian/capital_landmark/rules.json)。北原、南疆的成品和西漠凝露计时存入玩家附件。中州只移动 `AptitudeRuntime.add` 实际增加的点数，培养额度随资质一起转移，不动未结算的实践进度和已选天命。地标物品与中文名由 `python3 -m tools.gen_landmark_items` 导出。
