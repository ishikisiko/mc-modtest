# 游戏内指南与 JEI

游戏内《修行入门录》使用 GuideME，指南 ID 为 `yuanxian:cultivation`。默认中文，说明应与当前服务器实际行为一致。共享约束见[资源契约](../contracts/assets.md)，检查范围见[工作流程](../WORKFLOW.md)。

## 指南来源与打包

根目录 `guidebook/` 是唯一 Markdown 来源。`yxGuidebook` 整理页面与插图，完整 JAR 的 `processResources` 和整合包的 `yxGuide` 都使用 `assets/yuanxian/guides/yuanxian/cultivation/` 路径。单独构建 `guide.zip` 无需生成世界或建筑。整合包可在[外观目录](../features/yuanxian-content-packs.md)覆盖指定页面，不在 `src/main/resources` 维护镜像。

- `guidebook/index.md` 按玩家卡在哪一步给出入口，新玩家先看 `getting_started/route.md`。`topics/` 下的六个分组页挂在首页，其余章节用 `navigation.parent` 挂到对应分组，`position` 只在组内排序。任务书会点开指南页，页面改名或移动时同步改[任务书](../features/journey-and-quest-book.md)。
- 已有 `_en_us/` 兼容翻译保留并修正过时事实；新章节只编写中文，不要求新增英文镜像。
- 开局、天命与技能、修炼、筑基、金丹雷劫、炼丹、种植、炼器、附魔、仙纹图书馆、制符、灵石、舆图宗门、御剑、遗迹和敌人均有对应章节。当前玩家可修至化神后期。「查询配方与材料来源」串起制作、采集和获取路线；[街市、订单、特供与寻书](../../guidebook/getting_started/commerce.md)解释街摊、州城和宗门柜台的操作。
- [八州地标](../../guidebook/getting_started/capital_landmarks.md)以城镇地图的服务点为参照，按州说明位置、材料和使用条件。天露、双味暖膳、定潮灵水和功法残卷通过 `item_ids` 关联此页。[州城兽潮与城门](../../guidebook/getting_started/beast_tide.md)说明受袭城门、绞盘、战报定位、补给和管理员指令。调整城门、地标或服务点时，对照正式城镇数据更新方位和距离。
- 探索页由 `tools/gen_exploration_guide.py` 生成；五行法修、野外战利品和亡灵页分别归其专用生成器。先改拥有者，再重新导出，不能手改这些生成页。
- 操作键使用 `KeyBind` 组件显示当前映射。不要把默认字母写成不可变的操作条件。GuideME 的默认 G 保持不被本模组占用，收功默认句点键，不自动迁移玩家键位。

指南定义位于 `src/main/resources/assets/yuanxian/guideme_guides/cultivation.json`。GuideME 通过 Maven 依赖，客户端和服务器均需要 `[21.1.17,22)`；模组不内嵌 GuideME JAR。21.1.17 的定义不使用 `custom_colors`。

## 开书与预览

新玩家首次进入世界时随[初始物资](71_capital_opening.md)领到 `yuanxian:cultivation_handbook`，模组创造栏也有。右键使用，或在 H 面板左侧点「手册」，都由客户端调用 `GuidesCommon.openGuide`，没有新增开书网络协议。从 H 面板打开时，关掉手册会回到面板。图标是 `textures/item/cultivation_handbook.png`，64×64 手绘，沿用功法书册的描边、米纸和朱印；GuideME 自带的指南物品也用这张图。

```mcfunction
/give @s yuanxian:cultivation_handbook
/guidemec yuanxian:cultivation open
/guideme open @s yuanxian:cultivation
/guideme give @s yuanxian:cultivation
```

作者预览可用 `./gradlew runGuide`，监听根 `guidebook/`，启动时校验并打开本指南。游戏和 Gradle 运行位置按当前工作流程选择。

## JEI 工位与获取信息

「矿物生成」由 `OreGenerationCategory` 注册，矿块、变体、原料和加工锭都能按 R 查询。`tools/forging/mineral_guide.py` 在炼器资源导出时读取实际放置配置、群系、工具标签和掉落表，写入 `forging/ore_guide.json`。高度曲线按尝试次数加权，矿石实际落地还依赖母岩、伴生矿及地貌；岸边、海床展示深度条件。新增矿物或改变放置条件时同时检查图表数据和游戏端资源。

可选客户端插件位于 `client/forging/jei/`，装备成器的分类 ID 为 `yuanxian:forging`。安装 JEI 后可从成品配方、材料用途或锻器台／炼器鼎入口进入。

`ForgingJeiRecipe` 枚举 `WorkshopRules.crafts()`，通过对应 `ForgingRules.Recipe` 获取成品，并调用服务器同用的 `WorkshopRules.blankCosts()` 取得起坯主材。不能复制十种器物的成本表，也不能把炼灵灵石、专长辅材算入起坯成本。材料标签按客户端实际标签成员循环显示并保留数量。

页面左侧为主材，右侧为最终器物，中间使用现有炼器鼎物品图标。器谱使用 `CATALYST` 槽表示永久学习条件；无需器谱的工具不显示该条件。图标的提示说明锻器台工序和另外准备的工序辅料，成品提示说明品质按装配时资质决定。

`WorkstationJeiCatalog` 从各工位的现有规则接入炉方、器物改造、炼丹、制符、灵膳、储物袋炼制和阵石七类。修改工位费用或产物时应从玩法规则更新，JEI 读取对应数据。普通工作台配方沿用 JEI 的原生类别。`AcquisitionJei` 提供默认地区掉落、凝晶、常见药材及秘籍获取提示。玩家当前可买的货物、价格、权限和库存仍由游戏内柜台展示。

工坊配方按 `IndustryRules.recipes()` 的工位分组，每种设备有单独的 JEI 页签，图标和用途查询入口来自实际工位方块。工坊图纸可查所有设备页。成品装备沿用成器类别。

JEI 查询不改变服务器工序或玩家物品。JEI 是 `compileOnly` 可选依赖，所有引用留在客户端叶子包；普通服务器和未装 JEI 的客户端不需要加载插件。开发运行用现有 `-Pcourtyard_jei_test` 加载相同版本 JEI。

炼器已有语言键归 `tools/gen_forging_assets.py`。只更新界面文字时使用 `--lang-only`，避免重导出无关器物几何：

```bash
python3 tools/gen_forging_assets.py --lang-only --check
python3 tools/validate_guideme_cultivation_guide.py
python3 -m unittest tools.tests.test_validate_guideme_cultivation_guide
```

## 检查含义

指南校验器保留六个基础中英文页面的存在要求，继续严格检查原有入门、修炼和当前上限，但不再把整本书错误限制为六页。它解析全部实际页面，检查导航、所有站内链接、物品／方块引用及嵌入配方，拒绝会造成 GuideME 解析失败的 HTML 注释；明确拒绝将已实现的金丹雷劫写成未实现。

源码检查会读取物流生成器的配方声明。指定 `--jar` 时还要求所有嵌入配方实际入包，页面和 PNG 配图的清单必须与作者目录一致。Markdown 页面逐字节比较，PNG 允许打包器无损重压缩。手册模型从逻辑资源读取，校验压缩资源组和恢复后的字节。开发者检查不能证明玩家已认可导航、中文排版、手感或外观；未观察项保持 `not_verified`。

相关说明：[锻器工坊](54_forging.md)、[修炼闭环](30_cultivation_playable_loop.md)、[炼丹](49_alchemy.md)、[金丹雷劫](../features/tribulation.md)。

本轮固定来源、定向测试、实机检查及保留失败见[0.111.5 交付记录](../testing/2026-11-04-wiki-forging-jei.md)。
