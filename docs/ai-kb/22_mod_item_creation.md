# Mod item creation

Follow [WORKFLOW](../WORKFLOW.md) and [asset contracts](../contracts/assets.md#mod-item-pipeline).
An item must close registration, creative visibility, Chinese names, model/texture,
recipe/tag and behavior boundaries as applicable. Generated resources are edited at
their generator. Actual new mod content needs a matching jar and usage instructions;
choose focused checks by impact, with separate owner visual/gameplay verdicts.

独立多格建筑构件示例：[魔契柱](../features/demon-pact-pillar.md)，由 `DemonPactPillarContent` 注册独立方块与物品，专用生成器同步整体纹理、逐格模型与实际碰撞。

[七府独立样板](../features/seven-lord-manors.md)由 `tools/lord_manors/generate.py` 组合各府手稿、通用建材和保留的专用雕构。跨建筑复用的瓦、木、石和陈设在 `tools/architecture_kit/` 定义，`LandmarkContent` 统一注册，`ManorContent` 将各款加入「七府营造」。中键取样保留造型，朝向由再次摆放决定。注册状态和打包入口见[建筑构件目录](../features/runtime-resource-packing.md#建筑构件目录)。
精雕的重叠面裁切归 `tools/lord_manors/surfaces.py`，`python3 -m tools.lord_manors.check_models` 独立检查共面与实心外壳；面裁切不改 profile 或碰撞身份。默认城市接入见[七府默认城市](../features/default-manor-capitals.md)。
部件显示名与材质说明由 `blueprints/lord_manors/presentation.json` 经同一生成器输出，`ManorPresentation` 供物品与可选 Jade 适配共用；用途标签不进入造型身份。Jade 兼容叶位于 `compat/jade/` 与 `client/manor/ManorJadeProvider`，公共方块、物品不导入 Jade 或客户端 API；归属说明由当前世界的三维施工位置决定。

0.105.4 的道路与住宅完成面继续由同一生成器拥有，authored 输入为 `blueprints/lord_manors/town_materials.json`；23 种材质具有独立中文名、模型、贴图与自身掉落。定向纹理的完整实心方块由 `TownSurfaceBlock` 注册四向状态；地区道路选择归[七府默认城市](../features/default-manor-capitals.md)，不把街面方向塞进精雕造型编号。

独立装饰样品：[剑意灵台](../features/sword-qi-decoration.md)；资源归
`tools/gen_sword_qi_decoration.py`，服务器方块状态控制开关，客户端只负责剑气表现。

铜箍木箱、青玉嵌匣和赤漆镇印匣在野外地标提供逐人保存的奖励。已开配色与原模型共用几何和纹理明暗，作者输入在 `blueprints/treasure_chests/`，生成入口为 `python3 -m tools.gen_treasure_chests`。箱位和残卷的研读入口见[个人探索箱](../features/wilderness-landmarks.md#个人探索箱)。

0.103.1 的[符灯与晒布架](../features/street-furniture.md)由
`blueprints/street_furniture/catalog.json` 和 `tools/street_furniture/generate.py` 维护。
两类设施各自注册方块及物品，多格占用、碰撞与模型同源，根格拥有唯一掉落；旧城市保持原样。

武器／防具制作先看 [装备制作源](../../equipment/README.md) 与
[装备制作基础](70_equipment_authoring.md)。防具可从目录草稿起步，复用挂接、UV、图标、注册与试衣间；
已有武器继续由原专用生成器拥有外形与动作。不要把方块模型的坐标／旋转限制直接套到穿戴模型上。

锭块由 `IngotBlockContent` 从主物品表和五境装备目录注册。炼器鼎使用同一批注册的锭块对，在「压块」和「拆块」之间按九锭换一块。选定的纹理存于 `equipment/ingot_blocks/`，每行左侧是侧面，右侧是端面，每面 16×16 像素。`equipment/ingot_blocks.json` 记录材料的行号和稿名。`tools.gen_ingot_blocks` 导出方块贴图、模型及掉落，并将图集中的法线、粗糙度和金属度转为 LabPBR 的 `_n` 和 `_s` 贴图。

材料、灵火、机关件、阵石、篆牒等 32 像素物品图标的构图在 `tools/item_icons/designs.py`，每件一个函数。`sculpt.py` 用高度场拼部件，统一打光后归到七级色阶，再描一圈深色边。贴图仍由各自原来的生成脚本输出：换图时改构图，再运行该物品的生成脚本；新物品加一个同名函数，在归属脚本里调用 `png(物品编号)`。`provincial.py` 和 `field_encounters/items.py` 在输出时才导入图标模块，改图标不会让地形任务重编。

普通渲染使用选稿的颜色贴图。启用支持 LabPBR 的光影包后，金属反射和表面起伏由光影包结合场景光照渲染。

Use `tools/validate_mod_items.py` for item relationships and the relevant generator
`--check` for authored assets. Existing `genops/contracts/items/` are machine inputs
where consumed by validators; keep them current. Ordinary items need no new process
manifest or mandatory subagent. `genops/pipelines/mod-item.full.yaml` remains an
optional complete pipeline when GenOps is explicitly selected.

0.68.0 的[月洞水院构件](../features/reference-courtyard-minecraft.md)使用独立生成器
`tools/reference_courtyard/minecraft.py`：统一分类入口、款式索引、整体多格放置与根节点掉落、
专用创造栏及独立结构模板。目录注册由 `CourtyardContent` 完成，物品校验器读取同一生成目录。

0.135.1新增[木格双开大门](../features/player-house-doors.md)，同一生成链输出闭合与全开的模型、局部碰撞；显式`behavior`选择可开门类，单款构件省略方块的`variant`属性。
