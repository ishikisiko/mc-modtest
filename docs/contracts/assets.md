# 数据格式、物品与资源

<a id="blueprint-v1"></a>
<a id="structure-json-dsl"></a>
<a id="mod-block-catalog"></a>
<a id="modset-profile"></a>
<a id="runtime-mod-fallback"></a>
<a id="orientation-adapter"></a>
<a id="resource-export"></a>
<a id="mod-decor-block-family"></a>
<a id="mod-decor-motif"></a>
<a id="plaque-block-family"></a>
<a id="inscription-image-library"></a>
<a id="spirit-stone-resources"></a>
<a id="guideme-cultivation-guide"></a>
<a id="mod-item-pipeline"></a>

本文件保留跨模块的兼容性约束；具体字段、数值和资源清单以当前 schema、生成器与注册表为准。检查范围按 [工作流程](../WORKFLOW.md) 选择。

## 输入和导出

- 模组 ID 和资源命名空间使用 `yuanxian`。Java 实现包和 Gradle 组名使用 `com.example.yuanxian`。这些标识由 `tools/branding.json` 声明。旧版资源 ID 迁移的历史见[源仙名称与指令入口](../features/yuanxian-name.md)。
- Blueprint v1 与 Structure JSON 是两种输入。前者包含版本、namespaced id、正尺寸、局部 palette、整数坐标和字符串 state；占位 `export_nbt.py`/`export_schem.py` 不能冒充已实现导出器。
- Structure JSON 面向 Minecraft 1.21.1：有界正尺寸，确定性解析 palette/blockstate，支持 set、fill、轴对齐 line 和旧 blocks；只有显式 `fill_air` 才补空气。元数据尺寸须匹配；道路需至少两个连接锚点。
- 实际 NBT 导出为 gzip Java structure template，包含 DataVersion、author、size、palette、blocks、entities；生成网格先归一化到最小坐标零。模板导出不应被描述为通用实体、战利品或任意复杂 BlockEntity 导出器；模组已有独立世界生成与实体系统。
- 生成库与 gallery/single-place 函数同源。`placeat`/`galleryat`/`townat`/`sectat` 复用玩家命令的放置和回退逻辑；生成结构的地表对齐偏移不能因入口不同而改变。命令以 README 为准。

- 装备立体物品与炼器工件通过 authored 部件派生；`equipment/display.json`、`equipment/workshop/` 维护取景、工具和阶段参数。剑枪几何继续归专用生成器，防具归装备导出器。OBJ/MTL 与贴图引用必须完整打包，不另画替代器型；GUI 变换不得改变既有手持、PAL 或服务器战斗合同。
- 十六套防具的穿戴模型、物品栏图标和立体物品都由 `tools/worn_armor` 制作：物品栏用 16×16 图标，手持、地面和展示框用穿戴模型导出的三维几何。格式见[护甲外观的运行时接口](immortal-equipment-runtime.md)。

## 调色板、模组与朝向

- `tools/buildgen/modset.py` 和 `exmod/mod_block_catalog.json` 决定模组合法性；禁止另写 namespace 白名单。区分未启用 namespace 与启用 namespace 中未知 block id。
- 外部模组槽按可用 namespace 过滤，必需槽保留末尾原版 fallback；缺少可选槽就省略对应装饰。`yuanxian:` 自有资源在 vanilla/full 模式均合法。
- 运行时先查真实 registry：已注册方块及属性原样保留；缺失外部方块使用确定性、非空气的原版替代。回退表由槽数据生成，冲突使用稳定优先级，不在 Java 复制表格。
- 朝向由注册的方块族语法解释；未知族明确失败，不能猜测原版楼梯属性。屋顶和 motif 经注册表与风格 allow-list 分派。

## 物品闭合与生成归属

- 新增物品需明确 id、注册类型、创造栏、中文名称、模型/贴图、可选 recipe/tag、行为归属和获取方式；这些事实可以直接在代码/数据中表达，不要求独立任务合同或流程审批。
- 玄铁、赤铜、血灵锭的物品贴图复用 `tools/ingot_shape.py` 的扁锭轮廓。五境十五种锭使用 `equipment/immortal/ingots/` 的逐件手绘 32×32 PNG，由装备导出器原样写入物品资源，以 `minecraft:item/generated` 显示。图稿以扁锭风格为基础，切角和材质按各锭绘制。
- 功能物品的耗材、冷却、命中、掉落与持久化由服务器决定。注册存在不等于模型/配方/资源完整。
- 生成资源只改 authored inputs 后再生成；生成器的 `--check` 用于被修改的资源族。准确列出的 jar 内容检查只在需要交付/检查 jar 时执行。
- 建筑构件的作者目录由 `yxArchitectureCatalog` 合成核心包里的 [建筑构件总目录](../features/runtime-resource-packing.md)。底框、体积和表面独立复用。状态、物品、选框、碰撞、透明遮罩与掉落使用同一组造型编号。打包时排除中间目录和逐造型模型；客户端按需烘焙，服务端读取器不引用客户端类型。
- `tools/runtime_resources` 对普通模型和结构做无损分组，必须能按原逻辑路径恢复原始字节及 NBT 摘要，包内不重复存放展开副本。
- [整合包版](../features/yuanxian-content-packs.md)在压缩前按逻辑路径分配资源。方块掉落保留在核心；OBJ 分量和城市记录的索引只能指向本包。除分包标记和物理压缩结构外，各包合并后的逻辑内容必须与同源完整 JAR 逐字节一致。由 `yxVerifyBundle` 直接回读成品核对。
- 核心按 `config/yuanxian/content/bundle.json` 校验版本、安装端、字节数和摘要；专服只打开核心、世界和玩法三项。整合包调整使用 `tuning/data/` 和 `appearance/assets/` 下的标准路径。注册定义与碰撞只读配套原件，制作与交易数值由服务端校验，通过整轮重载后统一切换并同步。
- 宗门按柱剖面及柱基准高度导出；省城横排分组保留稀疏位置、显式空气、方块实体和原始 NBT 摘要；炼器 OBJ 共享分量保留行顺序和原字节。新资源按配置的目录根发现，实际直存例外和共享数量记入当次打包报告。
- 模型与结构的普通消费者使用 `ResourceManager`，用户资源包保持原路径覆盖。内置固定数据确需绕过覆盖时使用 `BuiltinResources` 并保留调用方原有摘要检查。`getResourceAsStream` 只能读取核心 JAR；装配分包时会扫描核心里的类，用它读取已外置路径的会使构建失败（运行时才拼出整条路径的查不到）；开发工具读取打包构建输出时使用 `DirectoryResources`。缓存限制由打包配置维护，资源包关闭时释放所属缓存。
- [材质包生成器](../../tools/texture_pack/generate.py)在核心 JAR 的 `resourcepacks/` 下分别输出 `trees`、`ground` 和 `workblocks`。客户端第一次发现时排在玩家自选包下面，以后保留各自的开关和顺序。地表包的 `yuanxian:terrain` 模型按世界坐标和实际朝向选取 4×4 大图中的一格。服务器从世界分包读取 `data/yuanxian/worldgen/trees.json.gz`。五种枫叶沿用古迹方块 ID，由生成器合并到原版树叶的方块和物品标签。
- 共享语言文件保持UTF-8、两格缩进及末尾换行；生成器更新既有键时保留其位置，仅清理自己拥有的过期键，再追加新键。清理后重建键表的入口经 `tools/language_assets.py` 合并；禁止为统一排序重排其他模块的条目。构建在资源复制前校验语言结构，在JAR写出后逐字节核对当前源文件；顺序漂移也应失败并给出分类。
- 灵石矿工具等级、Silk Touch/Fortune、掉落和 Overworld 分层以资源 JSON 为准。普通灵石保持普通物品，修炼、炼丹等消费者拥有自己的扣除事务。玩家可用主动兑换获取高阶灵石，铁匠也会在妖兽材料回收时按品级结算。
- 炼器矿材由 `tools/forging/acquisition.py` 生成资源；自然矿脉/砂层的参数来自 `forging/acquisition.json`。玄铁锭使用原 registry ID，挖掘产物为 `raw_xuantie` 并在熔炉/高炉加工成锭；天然获取只在新生成区块接入，采集与精准采集不能造成材料重复掉落。
- 两块入门石碑分别注册、分别交互，不拥有玩家档案的 BlockEntity；获取方法与自然生成状态按当前实现说明。
- 经架是上下两格、下格唯一归属根；两格交互均回到该根。拆除最多掉落一次，修复不覆盖障碍，也不丢弃仍有合法归属的旧下格。

## 外观设计约束

- 必须保留 Minecraft 的方块人比例、完整硬边体块和像素材质；HTML 预览仅代表暂不实装，不能据此换成修长真人、圆滑管袖、球肩或塑料高光。
- 用户明确要求：不能整体全部由分片构成，但是可以小部分存在分片提高层次感。局部拼片、鳞片、叠甲、分段护面与护肩均允许；不得再次泛化为一概禁止。主体、衣襟裁切、局部层次、材质明暗、像素花纹与超凡构件共同形成差异。横向纹理接缝允许。
- 五境各三套锭与四件防具，越高境界越有仙神气质；同境三款必须具有不同主体轮廓，不能同模板换色。所有模型均按 MC 方头宽臂玩家比例设计。
- 锭保留血灵同族低扁形状；材料、表面与像素纹样各自绘制。不得使用图像生成。设计交付不等于游戏实装或用户外观认可。

## 灵石公共标签

- `c:ores/spirit_stone` 同时提供 block/item 标签，包含普通与深层原矿，并挂入 `c:ores`。`c:gems/spirit_stone`、`c:gems` 和 `c:spirit_stones` 仅作分类。
- `c:spirit_stones/low_grade` 是明确的一枚抵一枚下品灵石入口，默认只含 `yuanxian:low_grade_spirit_stone`。数据包可追加同级外部物品；不根据名称、namespace 或宽泛 gems 标签推断等价性，不自动接入未知模组。
- 修炼、宗门供奉、丹炉燃料/补料、炼器/维修和灵石合成原料消费此分级标签；产物/掉落仍是原 registry ID。修炼面板采用相同标签；混合库存扣料失败须恢复原堆叠及组件。
- 丹炉保留单燃料槽，不合并不同物品/组件的堆叠；补料受实际堆叠上限限制。交易货币仍由 commerce rules 的具体物品决定，不开放标签兑换。
- 新公共标签为 authored JSON；已有 `c:ores` 汇总由 `tools/forging/acquisition.py` 生成。配方仍由各自生成器维护，不手改生成结果。

外部兼容数据包在 `data/c/tags/item/spirit_stones/low_grade.json` 追加物品（将示例 ID 换成实际物品）：

```json
{"replace": false, "values": [{"id": "othermod:low_grade_spirit_stone", "required": false}]}
```

服务器重载后，标签消费端重新读取当前成员；客户端面板使用同步后的标签。不要把中品/上品灵石加入此一比一支付入口。


## 灵石袋

- 灵石袋持久余额归原物品 `yuanxian:spirit_stone_balance` 组件，按精确物品/组件身份聚合并用 BigInteger 记数，无固定容量上限；不额外复制死亡数据。旧 container 幂等迁移，不丢弃失去标签资格的物品。袋子不嵌套，缺款/满背包失败不丢失或重复物品。
- 袋和散装灵石由 `SpiritStoneSources` / `SpiritStoneStorage` 统一暴露。修炼、供奉、炼器、丹炉补料和交易使用其原有服务器事务；交易继续核对具体普通货币，不能按宽泛标签兑换。
- 自动入袋仅服务器执行；额外装备/饰品来源必须提供稳定、去重且可原子替换的槽位，普通产物不能插入这些位置。Curios 只读取已启用的功能槽；未安装时保留物品栏和副手入口。灵石袋取出与街市批量购买须先在同一份库存快照上完成整笔交易。
- 扫描间隔以 `spirit_stones/bag.json`、品级整数量级以 `spirit_stones/denominations.json` 为唯一来源。袋内已有余额按原品级保存。主动兑换经 `/灵石`，仅接受配置的普通物品且完整事务提交。资源归 `tools/gen_spirit_stone_bag.py` 和 `tools/gen_spirit_stone_grades.py`。 [用法和扩展接口](../ai-kb/59_spirit_stone_bag.md)

## 装饰块、匾额与书籍

- 装饰类别各有 block id、变体和碰撞表，不以一个 `family` 属性混合不相干类别。保留 variant/facing/moss，以及需要时的 waterlogged；手放 BlockItem 支持 pick-block。
- 模型与碰撞由同一离线来源生成，合并 AABB 控制复杂度；外观细节不自动成为碰撞体。庭院双开门按显式`behavior`选择运行时类，闭合与全开的逐格模型、碰撞均从已确认的门体输入派生；服务器校验整件归属、权限与实体阻挡后统一开合，任一部位拆除仅由根格掉落一件。
- 匾额保留横/竖、壁挂/悬挂四种 id；multipart 的左右顺序是外侧观察顺序，不是递增世界坐标。悬挂链是装饰，不作为存活支撑条件。
- frame 与 inscription 是独立目录；binding 校验方向和尺寸桶。整幅题字按完整画布烘焙到共享整牌纹理，各分块用 UV 裁切，不能拆成逐字低清贴图或用 painting 实体替代当前匾额。
- GuideME 通过 Maven 依赖；根 `guidebook/` 是唯一 authored Markdown，构建单向打包。使用绑定组件显示按键，保持 G 不被源仙默认占用；不自动迁移玩家键位。手册调用 GuideME API，不新增开书网络协议；21.1.17 的 custom_colors 限制见 KB31。
- 指南检查覆盖整棵实际页面树，允许中文新增章节并保留现有兼容翻译；完整 JAR 或 `guide.zip` 内页面必须与作者目录清单及内容完全一致。嵌入生成配方的源码检查以生成器声明为准，成品包还要包含对应文件。JEI 作为可选客户端查询，成器、炉方、器物改造和其他工位类别从实际制作规则读取费用和产出，研读条件单列。

入口：[蓝图](../ai-kb/02_blueprint_schema.md)、[DSL](../ai-kb/05_vanilla_structure_nbt.md)、[物品](../ai-kb/22_mod_item_creation.md)、[GuideME](../ai-kb/31_guideme_cultivation_guide.md)。
