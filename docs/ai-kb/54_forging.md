# 兵器补铸与精炼

普通鼎、窑、锻器台和组装台右键打开界面，可点击槽位或按住 Shift 点击取放器坯，也可在工位外潜行右键放入或空手取回。锻器台菜单直接使用台面库存，放入热坯时沿用器物上的火候与时间。淬火和修补期间锁定槽位，护甲、拳套的淬火成品和修补结果只能取出。持锤潜行右键操作相邻窑与锻台，或敲打台上器物。普通鼎和组装台仍从结果槽领取成品。八州铁匠铺在 [街区施工阶段](../../tools/province_capitals/quarters/smithy.py) 按原铁匠岗位定向，窑、锻台、水槽同层相邻，水槽旁另设 2×2 水源池。

0.210.0 起，器谱与器坯注册只读取 `ForgingRules.bundled()` 和 `WorkshopRules.bundled()`。工位、界面和 JEI 通过 `get()` 获取服务端启用的用料、费用与工序时间。可调字段与重载方式见[整合包说明](../features/yuanxian-content-packs.md)。

普通炼器鼎和玄枢炼器鼎共用「炉方 → 兵器改造」。放入套装锭打造的成品剑、枪或拳套后，界面显示对应境界、耗锭与精炼效果。服务器按指定金属的炉方检查玩家境界和炉体档位，确认材料后直接结算。关闭菜单会返还尚未操作的输入或已经完成的产物。

补铸花两枚指定的高一境锭，每件兵器最多完成一次。累计历练门槛为 48 点，已经用于再锻的历练也计入，操作时保留现有历练和再锻次数。补铸后采用目标同类器谱的完整基础属性与耐久，保留本体、品质、手工工艺、柄材、附魔、专长和磨损比例。后续炼灵使用补铸时指定的金属和相应鼎阶。化神兵器可精炼。

精炼花一枚原器谱主锭，每件兵器可强化一项指定的本体特性。例如听雨剑「沾水」从 3 秒延长到 4 秒。补铸和精炼可以按任意顺序操作。路线、成本、历练门槛和精炼数值取自 `forging/weapon_upgrades.json`，结果保存在器物上。

# 炼器工具品质与挖掘速度

玄铁、白青灵金和日魄乌金共用 [四件薄型工具轮廓](../../equipment/workshop/tools.json)，不同材料使用各自的刃面、侧边和握柄贴图。粗坯保留独立的料形，成形至精磨使用成品刃面的几何和各阶段贴图。成品装配后增加握柄。工件、锻台、加热窑和淬火水槽按器谱选择同一套模型。

同一器型与工序的三个材料版本引用同一个 OBJ，模型里的 `mtl_override` 指向各自的材质。每种器型只导出粗坯、工具头和成品三种几何，各有手持物品和工位两种摆放模型。

新增工具的材料锭、原版工具阶和基础挖掘速度保存在 `forging/tool_sets.json`，起坯材料与成形点数由 `rules.json` 和 `workshop.json` 持有。筑基、金丹工具先研读对应器谱。

护甲、兵器和工具共用 `forging/rules.json` 的 `quality_steps`。未标记和下品使用基础值，中品到极品按当前材阶的境界分别加一至三份。单品按器谱的 `quality_tier` 取值。五境护甲的单件肉身防御来自 `equipment/immortal/balance.json`，覆锻后取新材阶对应的部位。玄铁甲下品的肉身防御为零。

`EquipmentQuality` 在属性查询时按槽位替换肉身防御，兵器先加品质攻击再计算柄材、工艺和攻击上限。工坊持久化属性时读原始组件，避免将查询结果重复写回。工具用 `MaterialGrades` 中的采掘速度，`WorkshopTool` 仅在匹配工具组件的挖掘规则时加品质数值，附魔、状态效果以及工艺与柄材倍率随后照常结算。

连锁采集从真实方块破坏后的服务端刻进入，依据器谱的 `quality_tier` 选工具境界。镐从首块沿同一 `c:ores/<矿种>` 方块标签扩展，新矿写好标签即可连锁，庚金矿母除外；权限拒绝的方块不继续传递。斧按自然树的根部划分连通的原木，按境界间隔逐格处理。方块权限、掉落、附魔、耐久与历练沿用原版玩家破坏入口。服务器可配置半径、数量和斧子间隔。玩家放置及活塞搬移的原木使用采集账本内独立的位置记录。

完整伐完自然树时，`WorkshopChainHarvest` 把本次实际砍掉的原木、根位、开砍时的斧子副本和伐木间隔交给 `WorkshopLeafDecay`。树根先被手或普通斧砍掉一节，剩余树干仍可从原根位认树。只伐枝条或未伐完时不启动落叶。每棵树单独计时，基础数量由 `yuanxian-workshop-harvest-server.toml` 的 `axe.leaves_per_step` 控制（默认 4，范围 1 至 64）。炼气至化神默认每 10、6、4、2、1 刻处理一次，快伐同时影响伐木和落叶。

从已伐原木沿六个面搜索相连自然叶，最远 6 格。仅对原版已失去支撑、非永久且有操作权限的叶片执行自然枯萎，等叶距更新最多 20 刻。树冠交叠时，同一格只归一个队列。按枯萎掉落表结算一次，用原斧子的归库去向，不消耗耐久。玩家死亡、离线、换维度、相关区块或世界卸载时停止加速。后续叶片仍按原版随机刻处理。

金乌斧每 4 根原木每次多落 2 片，最多 3 层；大日斧每 8 根多落 3 片，最多 4 层。白青凌云斧在根旁有树苗时让苗旁至多两片枯叶延后 120 刻复查。青帝斧和大日斧只能从实际获得的同种树苗中取一株，放置成功才扣除。青帝斧的护根优先处理新苗旁 1 格内的候选叶。各专长参数取自 `forging/innate_gear.json`。

器谱的 `infusion_material` 应引用本配方的一项主材。炼灵支付一份主材、该器谱对应的灵石以及专长配置中列出的辅材。坚韧和导灵都由器谱主材承担原先固定的金属材料。

工具专长经 `WorkshopToolSpecialties` 接收主手的方块右键事件，在原版物品放置的快照事务开始前处理。寻脉记忆只在首块矿石实际破坏后保存到物品组件，提示只发送给使用者。补种复用整树的归属和根位，伐完才走原版放置流程。整地使用本次服务器实际产生的掉落，补土成功后才从对应掉落扣除。留茬只处理成熟灵植并保留生长期，额外产量要求实际产生并保留了一份原有收获。数值分别来自器谱品质和 `forging/tool_specialties.json`，工具开炉继续使用器谱主材和灵石。

# 0.126.0 随机成败与品质

炼器成品使用[共用正态模型](../features/crafting-normal-quality.md)。各器谱显式引用品阶，普通鼎自动完成、新器坯装配及成品合成事件分别抽取一次；资质 0 也按公式参与，初始范围为 0～60。自动制作／装配在开始时冻结结果，失败以空产物继续计时，完整消费投入；保存版本验证失败结果与精确投入，堵输出和重启不重抽。只起坯不抽取品质。

成品换柄、炼灵、辅助火、再锻和修补继续保留原品质。普通鼎与组装台界面不公开未完成结果；新器坯预览不显示用于计算的下品占位品质。以下章节中的旧品质上限和“未觉醒固定下品”已由本节规则替代，其余工位及模型归属保持。

# 0.112.0 点数成形、独立工位、柄材与辅助火

当前工位分工：普通鼎 `PreparationBlockEntity` 起坯或自动完成标准器物；`HeatingKilnBlockEntity` 加热和保温；实体锻台持锤成形、淬火、再锻和维修，护甲与拳套淬火后直接成器；`AssemblyBlockEntity` 装配或换柄；完整玄枢多方块鼎炼灵并使用辅助火。普通鼎不再打开手工工坊或普通炼灵菜单。赤铜灌灵仍从普通鼎进入，返回其当前菜单。

`tools/forging/foundry.json` 经 `python -m tools.forging.foundry` 生成 `data/yuanxian/forging/foundry.json`、窑／组装台、分级锤、六柄、收火瓶、五种特殊火种和地下火源资源。原器谱与工序、历练参数仍由 forging 的 rules/workshop 持有；武器和护甲模型继续由专用生成器拥有。

四种锻锤的工作台配方共用 `equipment/workshop/hammer.json` 的排列：顶排三个对应金属锭，正中间一块任意木板，下排中间一根木棍。分级锤只替换金属材料及产物，避免再与原版铁镐的三锭、两木棍配方重合。

历史的[镐锄截面模板](../../equipment/workshop/pickaxe_hoe_shape_templates.json)记录了改为薄型工具前的造型。现用薄型轮廓见本页首节。

每个 craft 的 `forming_points` 与 `grade` 决定加工需求和练习难度。服务器接触帧按锤子、熟练度和器物火候增加有限点数；`ForgeCraft` 以点数加权保存手工成效，最后一锤只计算剩余工作量。`ForgingSkill` 独立 attachment 保存累计经验并在死亡时复制；经验按累计完成点数之差取整，低难度折扣也不会让小锤多敲获利。资质仍只负责装配成器品质，不按熟练度重抽。

`ForgeHeat` 保存热量和世界时间，转移器物不重置；闲置慢冷，锤击扣热，窑中有燃料时加热并保温。窑与锻台的持锤直接转移只在同层相邻、已加载且工位空闲时发生。菜单不拥有器物副本，窑显示真实库存的只读模型，热态复用既有工件模型。

自动炉次在开炉前规划完整材料并冻结结果，保存精确暂存、原器坯、操作者、进度和品质。已有手工贡献保留，未完成部分不凭空获得工艺。关闭界面继续，撤炉和拆鼎退还实际投入；载入复算结果与完整暂存，异常炉次锁定并允许退料，不生成冻结奖励，不补算离线时间。组装同样冻结原件和柄材，完成一次消费；取消不消耗。换柄退旧柄，保留品质、工艺、炼灵、名字、附魔、历练及损伤比例，刷新只重算固定命名修饰，不叠加。

> 六种装备柄的现有属性与特效方案已标为**废稿**，待重新设计。下文记录当前版本仍在使用的游戏规则。

六柄为普通木、竹、凝元木、荆骨、玄铁和赤铜。手工与辅助火同时改善所有适用基础属性；伤害、耐久与耗灵经过共享上限，并计入既有炼灵／再锻及柄材。护甲通过原版属性修饰改善防护，不增加第二次伤害减免。凝元木仅在脱战且灵力充足时温养；荆骨和赤铜的暂态增益绑定实际主手器物及动作修订号，命中后一次消费，派生攻击不触发。

辅助火只进入完整多方块鼎。地脉灵火绑定地下泉眼与距离，兽火来自虚弱烈焰人收取或稀有击杀掉落，雷火来自被雷击激活的避雷针，寒焰来自寒冷群系地下凝晶，三昧真火由技艺和灵力凝成并持续付灵力。火种成熟度单独保存，温养与完成炉次增长；每件器物仅可接受一次辅助火。已炼灵器物可补首次辅助精炼，保留其原专长，仍支付对应炼制耗材。炉次冻结火种与成熟度，载入核对，不能中途换火改变结果。

攻速由服务器冻结到动作，协议 58 同步倍率；服务器处理所有跨过的动作帧，客户端 PAL、轨迹和第一人称时间线使用同一倍率，不改武器姿态解算或 Python 几何。详见[游戏内完整操作章](../../guidebook/getting_started/forging.md)。以下旧版本段落为实现历史；工位分工、火候、成形与辅助火以本节为准，原生和玩家验收范围见[本次验证记录](../testing/2026-11-04-forging-overhaul.md)。

# 0.111.1 成器时确定品质

当前新增炼器 JEI 材料总览与中文完整操作章，见 [KB31](31_guideme_cultivation_guide.md)。该入口从本文件所述同一器谱和 `blankCosts` 读取成本，不改变本节成器品质与实体工位规则。

锻台完成装配时，`WorkshopEquipment.complete` 将装配者当时的炼器资质品质写入 `ForgeMark`，专长暂为空。分档仍由 `crafting/rules.json` 决定；未觉醒玩家制作入门工具时按下品处理。`ForgingCompletion` 同时处理配置支持的成品合成事件，已有品质不会覆盖。

`EquipmentInfusion.prepare` 只为已有品质的器物添加专长；高、低资质的炼灵者都保留原器物品质，未觉醒仍不能炼灵。裸 `/give` 物品没有成器记录，须先通过正常锻造获得成品；调试生成仍可使用品质选择器。重复炼灵继续拒绝，本轮不增加重炼升品或更换词条。

普通鼎和多方块鼎将原器物品质写入冻结炉次，载入时核对原物与冻结结果；再锻、修补、名字、损伤和附魔保持原有规则。未炼灵成品显示品质但不显示空专长，也不获得专长加成。协议 57 覆盖允许空专长的新组件语义。

定向测试为 `ForgingCompletionTest`、`EquipmentInfusionTest`、`WorldInfusionJobTest` 及相邻锻造测试。`-PforgingQualityEvidence` 仅用于独立服务端成器与保存重启探针，禁止将探针打入交付 jar；它调用真实服务端菜单和事件，不能作为映射输入或玩家体验验收。下列版本段落为历史记录，品质规则以本节为准。

实际固定源、定向测试、原生保存重启及交付包记录见[成器品质验证](../testing/2026-11-03-forging-quality.md)。

# 0.111.2 护甲承伤历练

本节说明当前实现；下文旧版本中“挨打不获益”的规则已由本节替代。`WorkshopProgress` 仍只处理 `WorkshopRules.crafts` 与炼器配方共同支持的器物，目前穿戴历练只涉及四件玄铁甲，不为十五套外观甲新增配方或成长记录。每件符合实际装备槽的护甲分别获得完整收益，不按穿戴件数分摊；背包、副手和放错槽位的护甲不参与。

所有比例和容量均来自 authored `data/yuanxian/forging/workshop.json`，下表是当前初值：

| 配置字段 | 初值 | 含义 |
|---|---:|---|
| `damage_per_experience` | 4.0 | 支持武器每累计 4 点有效主动近战伤害获得 1 点历练，保留原收益。 |
| `armor_melee_damage_per_experience` | 16.0 | 当前穿戴护甲每累计 16 点有效主动近战伤害获得 1 点历练，为原护甲主动收益的四分之一。 |
| `armor_received_damage_per_experience` | 4.0 | 当前穿戴护甲每累计承受 4 点合格最终伤害获得 1 点历练，按单位伤害计算为主动收益的四倍。 |
| `armor_received_budget_health_multiplier` | 1.0 | 同一攻击者实体累计可结算的承伤额度为其最大生命乘以本倍率，所有受击玩家共享。 |
| `damage_receipt_limit` | 4096 | 每个服务器 tick 最多保留的有效伤害收据数；满额时拒绝新增收据，不淘汰已消费标记。 |

`WorkshopRules` 拒绝非有限值、非正比例、越界容量，以及护甲主动收益不低于承伤收益或原武器收益的配置。既有工具采集、锄地收益和自然方块位置账本不变；每件器物的整数历练仍由 `TemperRecord` 持有，并受 `experience_limit` 限制。

承伤路径在服务端 `LivingDamageEvent.Pre` 记录受击前生命及合法来源，在 `Post` 读取已完成减伤与吸收的 `getNewDamage()`，并与受击前后的实际生命损失取较小值，排除致死溢出和浮点舍入后生命未减少的情况。它不调用伤害、减伤、吸收或耐久逻辑，不把原始攻击值、护盾抵消量或已吸收伤害当成实际承伤。零伤、非有限伤害、环境伤害、持续燃烧／反伤、自伤、创造、旁观及玩家互打均不给承伤历练。

来源必须是 `Mob`，且具有 `Enemy` 身份或正在以受击玩家为目标，并通过 `CombatActors.mayHarm` 的队伍／宗门权限。直接攻击只接受来源本人造成的 `mob_attack`、`mob_attack_no_aggro` 或 `sting`；投射伤害须有 `IS_PROJECTILE` 标签，直接实体须是 `Projectile`，其 owner 必须与 `DamageSource.getEntity()` 的生物一致。无 owner、归属不符、友方／同宗和派生伤害不计入；玩家射出的箭也不计入。

主动近战沿用目标的 `yuanxian_workshop_paid_damage`，武器与护甲从同一份已付伤害分别按各自比例取整数阈值差，目标总额度仍不超过其最大生命。承伤另外在攻击者原实体的持久数据中记录 `yuanxian_workshop_armor_received_paid_damage`，不占用主动近战额度。治疗、换甲、玩家重连和原实体保存重载都不清空已付额度；额度跟随原实体保存，不在玩家上维护可淘汰的来源列表。不足整点的伤害继续保留在同一实体账本中，换目标或攻击者不会把余数带走；只有跨过阈值当次实际穿戴的合格护甲获益。

临时收据以既有 `RealmArmorRuntime.currentContainer` 暴露的精确 `DamageContainer` 身份匹配，同一收据在提交前先标记已消费，重复 `Post` 或同 tick 重放 `Pre/Post` 不会再次发奖，嵌套命中和同 tick 的不同真实命中分别结算。收据按容器身份保留到 tick 结束，避免垃圾回收提前释放已消费记录而绕过当 tick 的容量上限；值只保存 UUID、生命值和消费标记，数量受配置约束，并在 tick 结束及服务器停止时清理。临时收据不保存、不补算；原实体上的两个有界伤害计数保存即可，无须新增玩家附件或更改协议。

历练只更新原物品的 `TEMPER` 组件；成器品质、专长、附魔、名字、损伤、已付锻数、维修及命簿所有权不变。统一候选的定向检查、原生服务端探针、交付包身份及未通过项见[护甲历练与矿物资源验证](../testing/2026-11-04-armor-training-ore.md)。界面 `armor_earned_hint` 已由原生成器同步为承伤主要获益、主动近战较少的提示。

Terra 的最小检查范围：配置解析及非法比例／容量拒绝；真实承伤与主动近战的整数累积及 4∶1 比例；零伤、吸收、致死溢出、浮点舍入后零损失、直接攻击、敌对箭矢、无 owner／归属不符、环境、自伤、玩家互打、友方／同宗、创造／旁观；同一来源治疗／换甲／双人／保存重载后的额度；重复与嵌套事件、同 tick 多次真实命中及容量上限；代表性剑枪和四种工具收益回归，并确认只变化 `TEMPER` 的历练。可复用 `WorkshopTest`、`PhysicalWorkshopTest`，并为本节新增事件边界做定向探针，无需全量生成或外观采集。

# 0.99.6 通用器谱卷轴

十本炼器器谱使用共享底板及中央器物图案。共用边饰配色、像素网格和纸面布局现由 `tools/scroll_art.json` 持有，`tools/forging/patterns.json` 只持有双件图案视角；`patterns.py` 从 `Catalogue.sources` 的现有武器／工具／护甲几何及归属材质渲染中央图案，由 `gen_forging_assets.py` 统一写出十个 PNG 和物品模型。腿甲／靴子的左右部件仅在纸面图案中拉开；不改穿戴模型、物品本体或锻台工件。支持五种边饰模板，正式器谱全部使用凡品；没有新增品质数据或成品品质效果。交付范围见 [卷轴器谱检查](../testing/2026-10-28-pattern-scrolls.md)。

生成环境使用 Python 3.13 与 `tools/scroll_art_requirements.txt`（`tools/forging/requirements.txt` 保留兼容入口）；这是已有模型浮点导出的一致环境，不应把其他 Python 版本产生的尾数差异并入外观改动。安装依赖后运行 `python tools/gen_forging_assets.py --check`；人工预览入口为 `python -m tools.forging.preview_patterns --out reports/pattern-scrolls/preview`。预览提供 16／32 像素及放大视图，品质样例只写入预览目录。资源测试为 `tools.tests.test_forging_patterns`，同主题基础检查仍为 forging/workshop 测试和物品校验。

# 0.99.5 器谱不限库存

药铺四本玄铁甲器谱改为不限库存；保留原价、永久研读和制作流程。外观卷轴设计为待确认预览，正式器谱仍沿用当前资源。验证与设计边界见 [不限库存与卷轴稿](../testing/2026-10-28-armor-pattern-unlimited.md)。

# 0.99.4 玄铁甲器谱商购

四本玄铁甲器谱由卖丹药的 `herbalist` 商人出售，工作台合成退役。`world_sim/commerce_rules.json` 持有价格和库存；炼器生成器移除旧 recipe 并保留器谱物品模型与注册。使用入口见 [玄铁甲炼器](../features/xuantie-armor-forging.md)，验证范围见 [器谱商购检查](../testing/2026-10-28-armor-pattern-merchant.md)。

# 0.99.2 鼎外装备炼灵

普通炼器鼎保留 `forging_table` registry ID，新增 `ForgingDingBlockEntity`。在独立炼灵页选专长并开始后自动关闭界面；`WorldInfusionJob` 保存原装备、精确材料暂存、操作者和冻结成品，按已加载服务端 tick 继续原 50 tick 工序，不补离线时间。完成后成品悬于鼎上，操作者或管理员右键取回；别人只能旁观。拆鼎时未完成只退原装备及暂存，完成只退成品。旧空鼎无需重做；没有旧方块实体数据时按空闲处理。

关界面不会丢失炉次，库存与结果仍由服务端决定。一个鼎最多一个炉次；其他已打开的菜单必须在开始时重新检查占用。原赤铜灌灵保持私有菜单行为。`/yuanxian workshop ding <x> <y> <z>` 仅读真实状态，用于证据采集。

`ForgingDingRenderer` 读同步的物品和进度，绘制缓慢转动的本体、较明显的青白立体灵气带与淡金旋转符纹，结束时收束、器物落定。`tools/forging/infusion_visuals.json` 持有所有表现调参；`tools/forging/infusion.py` 导出纹理、参数和从现有专用模型推导的逐器物居中／尺度，不重做剑枪和甲的模型。协议 52。实际证据见[鼎外炼灵验证](../testing/2026-10-27-infusion-world-vfx.md)。

# 0.99.1 锻器与炼灵界面分离

`WorkshopMenu/Screen` 只对应实体锻器台；`EquipmentInfusionMenu/Screen` 对应普通炼器鼎的私有装备炼灵槽。工位由注册菜单类型固定，客户端不依赖尚未同步的数据选屏。`WorkshopStationAccess` 在接收按钮和提交工序时限制工位：锻台不接受炼灵／专长，鼎不接受起坯／热处理／再锻／修补。赤铜灌灵返回装备炼灵页；退出时原私有槽继续准确退还。

炼灵页仅列对应器物允许的专长，每页六项两列，翻页按钮独立占行。锻台保留真实台面只读槽、原料与方向设置，文案改为“再锻”。`tools/forging/workshop.py` 生成新面板及 `forge_detail` 字体：原 book 字体跳过损坏的“回”，由已有 panel_body 字体文件独立加载补齐，不更换全局字体；避免引用 TTF provider 造成并行加载共享 FreeType face。

协议 51，版本 0.99.1；局部实机入口 `tools/forging_ui_evidence.py`，覆盖两种尺寸下的回火、再锻、装备炼灵及赤铜返回。旧采集器中混合界面坐标不适用于新版，不作为当前通过记录。实际结果见[界面拆分验证](../testing/2026-10-27-forging-ui-split.md)。

# 0.99.0 手持锻锤与真实台面库存

锻台面板不接受锻打，也不允许从锻台槽位拖入或取出器物。当前取放和持锤操作见本页开头。

`WorkshopStorage` 是锻台两槽和余温／选择的唯一保存状态；`WorkshopMenu` 在锻台借用同一容器，在普通炼器鼎仍使用私有临时槽。关闭锻台面板只释放短期操作占用，器物、完整组件和余温留台；保存按实际时间计算剩余热度，拆台掉落一次。旧仅含台面显示字段的方块实体载入为空台，不凭显示字段生成物品。

`ForgingAnvilBlockEntity` 接受主手实际转移及专用 `forging_hammer` 的右键。`WorkshopStrikeCycle` 对一次动作只发出一个接触时刻，未付动作不保存；`WorkshopStriking` 沿用成形次数、热度、历练、方向、累计上限和材料事务。接触前复查同一玩家、距离、无菜单、同一锻锤对象和同一器坯。换工具、死亡、离开或卸载取消；重复点击不能越过 `strike_ticks`。`WorkshopInspection` 新增只读 `/yuanxian workshop anvil <x> <y> <z>`。

锻锤本体复用 `tools/forging/anvil.py` 的已有几何和材质；`equipment/workshop/hammer.json` 持有握点和合成，`workshop.json` 持有耐久及接触消耗。锤击成功才消耗耐久，不作为战斗武器注册。本轮未实现等阶；用户已指定后续将制作手持锻锤等阶体系。

锻器台移除固定落锤支架，台面继续显示同源阶段模型。协议 50，版本 0.99.0。重型检查使用本会话用户明确指定并保留的 Colab；实际结果见 [手持锻锤与真实库存验证](../testing/2026-10-27-physical-forging.md)，不沿用旧菜单锤击证据作为新输入的通过记录。

以下为历史实现记录，冲突时以本节为准。

# 0.98.0 玄铁甲炼器

表现更新：十类工件从成品主体派生为实体模型；剑枪背包显示复用已有本体，四种工具采用实体铁头和木柄。护甲器坯使用原甲片，装配再加护肩／护臂、饰件和衬垫。`equipment/workshop/` 是 authored 输入，`tools/forging/models.py` 导出物品、台面和水槽共用来源的 OBJ/MTL；旧手绘器坯／工具图标由生成器退役。热处理改变材质，精磨恢复成品主体表面。数值、材料成本、服务器流程与协议 49 不变。

四件玄铁甲接入现有 `ForgingRules` / `WorkshopRules`。数据仍由 `data/yuanxian/forging/{rules,workshop}.json` authored 配置持有；`gen_forging_assets.py` 生成器谱、工件图标和台面／水槽模型，不接管装备本体模型。新增四类器型与二十件中间工件；`WorkshopItems.registerArmorPatterns` 从护甲 craft 注册器谱，保留既有显式 registry ID。

工坊器谱每页六项，十个配方不再越界覆盖状态区；协议升至 49，服务端和客户端必须一致。配方最多二十项，与两个菜单各自 recipe/trait 按钮区间互不重叠。护甲由服务器限制为韧性热处理、坚韧炼灵和耐用锻炼；`TemperRecord.strike` 同样拒绝护甲的精工／导灵投入。装柄／精磨显示为铆合衬垫／修整甲片。

0.98.0 当时只通过主动攻击发放护甲历练，未包含承伤；当前行为以上文“护甲承伤历练”为准。主动近战继续沿用目标持久化的 `yuanxian_workshop_paid_damage`，额度不超过目标最大生命，治疗不重置。护甲不进入采掘提速。`WorkshopEquipment.refresh` 只刷新护甲最大耐久，保留原版防御属性；不新增伤害减免事件。

成品注灵继续共用 `EquipmentInfusion.prepare`，支持旧无 TEMPER 成品；品质、名字、损伤、附魔与历练保留，已有品质不重抽。品质外框和提示涵盖 `EquipmentContent` 独立注册的护甲。使用与材料见 [玄铁甲炼器](../features/xuantie-armor-forging.md)，局部采集入口 `tools/armor_forging_evidence.py`；[固定源功能证据与未接受外观](../testing/2026-10-27-armor-forging.md)。

# 玄枢多方块炼器鼎

0.185.1 将玄枢阵枢、丹炉阵炉心、乾坤核心和空间阵枢迁入 `forging/ingots.json` 的构件炉方。四种核心保持原材料总量与一个产出，普通炼器鼎即可制作，成型的高阶炼器鼎也可使用；其余基础散件仍由各自生成器输出工作台配方。炉方界面的原「扩建件」分类改为「构件」。

0.174.0 增加凝火与镇星扩建。服务端按 `forging/array.json` 从底圈到外圈识别最高完整档位，使用该档外观和碰撞。五境炉方与四种扩建件都由 `forging/ingots.json` 定义，按阵体及操作者境界校验。装备炼灵按器谱品阶读取同一档位映射。升级、降档共用同一阵枢，火种、储存与已付材料归阵枢持有。

新增独立 `forging.array` 控制器设备，接入原成品一次性炼灵。结构/蓝图与时间取 `forging/array.json`；模型/粗碰撞同源 `tools/forging_array/formed_model.py`，资源入口 `gen_forging_array_assets.py`。开炉将精确材料从操作者背包/袋转入暂存，保存原输入、冻结成品、品质、操作者与进度；缺格/未加载/堵输出暂停，完成消耗一次，撤炉或拆枢退还实际材料。旧鼎和锻台不改变共享规则。

共同逻辑 `EquipmentInfusion.prepare` 不新增器谱或 TEMPER 门槛，品质沿用资质上限；`ForgingCosts.reserve` 复用原分配器，额外返回实际消耗项用于暂存。中文菜单 `ForgingArrayMenu/Screen` 使用原版按钮包，renderer 只读同步状态展示真正器物。玩法边界和命令见 [多方块炼器鼎](../features/multiblock-forging.md)，[0.83.0 云端交付证据](../testing/2026-10-23-forging-array.md)。

# 0.70.2 淬火水槽

新增 `yuanxian:quenching_trough`，以两铁锭、三木板、三圆石合成。放在锻器台或炼器鼎同一高度的四个正交邻格之一；水桶右键注入一桶水并返空桶，空桶右键可取回未使用的水。`filled` 方块状态保存水量；拆槽仅掉落空槽，不保存水或展示器坯。

锻台的“淬火”现在需要有水且空闲的相邻水槽。热成形坯仍由 `WorkshopMenu` 持有，`QuenchingTroughBlockEntity` 只短期占用和广播器型／开始时间。工序中禁止取水或另一菜单抢占；完成时服务器再次检查原槽及水量，耗水并推进器坯阶段。关闭、死亡、拆台或拆槽不会让展示物掉落另一份物品；中断保留尚未消耗的水。水槽可被相邻两座锻台轮流使用，但不能并行。

`tools/forging/trough.py` 生成模型、材质、合成、掉落；统一资源入口仍为 `gen_forging_assets.py`。槽内只读绘制复用六类器坯模型，砧面在淬火期间隐藏同一器坯。动画时间取 `workshop.json` 的 `operation_ticks.quench`；配置版本 2 移除旧背包水桶扣除与返桶字段，桶交换归实际注水交互。菜单增加相邻水槽可用状态，协议 38。

新增验证场景 `trough` 覆盖映射输入注水／取水、保存重启、缺槽／空槽拒绝、中断、拆槽和完成；`two_players` 录制旁观淬火。

交付记录：[淬火水槽证据](../testing/2026-10-20-quenching-trough.md)。

# 0.70.1 实体锻器台

`yuanxian:forging_anvil` 保留原物品、配方与放置方式，新增方块实体负责短期工位占用和台面表现。实体模型与六类、六阶段器物模型由 `tools/forging/anvil.py` 生成，统一入口仍为 `tools/gen_forging_assets.py`。冷／热炉口按菜单实际热量更新。

`WorkshopMenu` 继续持有真实物品与扣料事务；`ForgingAnvilBlockEntity` 只广播器型、阶段、冷热和落锤开始时刻，不持有 ItemStack、不存储展示物。`ForgingAnvilRenderer` 只在客户端根据服务器时间绘制，接触帧取 `workshop.json` 的 `contact_tick`。关闭菜单后器物返还玩家，砧面清空；重启不恢复占用或热量。

实体锻器台一次供一人操作，第二人收到中文占用提示。关闭、死亡或拆台释放，另一个玩家可继续使用。炼器鼎保留原私有菜单规则。原先 0.70.0 的“同台并行私有工位”结论只适用于旧锻器台。

新增验收使用 `workshop-runtime --cases two_players,lifecycle,ui`：双客户端先拒绝抢占，再以真实按键锻造并从旁观客户端录下实体工序，随后验证工位转交；生命周期覆盖阶段物品、重启、死亡和拆台。新增文字与画面以中文为准。下面保留 0.70.0 的实现记录；其旧英文采集不代表后续要求。

本次交付记录：[实体锻器台证据](../testing/2026-10-20-physical-forging-workshop.md)。

# Forging workshop (0.70.0)

## Current player loop

The placed `forging_anvil` (锻器台) and existing `forging_table` open the native
`WorkshopMenu`. The ordinary station is craftable from iron ingots, logs and
cobblestone. Basic pickaxe/axe/shovel/hoe patterns are available without awakening;
Qingfeng/Lingxiao still require their learned pattern. Original weapon IDs,
combat generators, moves and older equipment remain compatible.

1. Prepare a billet using the existing recipe's non-spirit ingredients.
2. Heat with coal/charcoal, then strike. The saved piece changes from rough to
   shaped at the configured milestone. A completed forming pass is finite.
3. Quench with a water bucket (the empty bucket is returned), selecting balanced,
   edge/work or toughness treatment. The treatment is fixed on quenching.
4. Fit the handle at the assembly table. Armor and gauntlets have no handle and
   finish on quenching. Each stage has its own registered item; `WorkpieceSteps`
   is the single source for the next step shown on items, screens and in JEI.
   Ids from the removed temper/grind stages alias to the last stage. The
   resulting mundane implement is usable before awakening.
5. Carry the finished implement to the existing forging ding and infuse it once, paying the original recipe's spirit portion
   and selected affinity additive. The new workshop deterministically produces
   the initiating player's current aptitude ceiling; there is no per-hit score
   or final quality reroll. Existing `forge_mark` quality never changes in repair
   or tempering. The old direct-forging menu implementation is retained for
   registry compatibility but is no longer opened by either placed station or
   the copper-infusion return button.

`data/yuanxian/forging/rules.json` owns recipe/affinity/repair costs and existing
quality effects. `forging/workshop.json` owns forming milestones, timing, heat,
operation costs, treatment effects, per-strike growth and progression bands.
Weapon material totals remain equal to the earlier base-plus-affinity cost;
the new loop partitions that payment between billet preparation and infusion.
Tools use iron-tier vanilla mechanics and retain that harvest tier as they grow.

## Workpieces and authority

- `Workpiece` / `yuanxian:workpiece`: recipe, completed stage, forming blows and
  treatment. `WorkpieceItem` identity and component must agree before acceptance.
  All five intermediate stages can be removed, dropped, traded, saved and resumed.
- `TemperRecord` / `yuanxian:temper`: bounded item experience plus separately
  accumulated edge, endurance and channeling strikes and the chosen treatment.
  The lifetime count is the sum of these investments; switching direction does
  not reset or reassign earlier work. Experience and growth follow the item.
- Each viewer has two private temporary slots. Closing, disconnecting, dying,
  walking away or removing the station uses ordinary container return/drop
  behavior; it leaves no shared invisible production inventory.
- Heat and unpaid animation belong to the active menu. Closing cancels an unpaid
  action and returns the piece cold, preserving completed work. There is no
  offline manufacture or offline gain.
- The server validates player/menu identity, life, spectator status, distance,
  station, input identity, stage, heat, experience, cap, output and full material
  transaction. Every strike has an authoritative contact tick and minimum cycle.
  Only contact commits the cost and benefit; client hold input submits bounded
  intents and cannot select a timestamp, cost, quality or resulting stack.
- A menu advances at most once per server tick even if inventory notifications
  or repeated button packets call `broadcastChanges` again. Work slot movement
  is locked during a pending operation. Work is revalidated at commitment.
- Protocol 37 includes the new menu and synchronized saved components. Old
  unmarked/marked equipment remains supported, without mass migration.

## Experience and benefits

`WorkshopProgress` awards experience on successful server tool callbacks, not on
mouse clicks or client animation. Pickaxes earn it from eligible ores, axes from
logs, shovels from shovel-mineable blocks, hoes from an actual new farmland
conversion. Mining tier and correct-tool conditions remain vanilla. Creative
and spectator work does not award experience.

`WorkshopHarvestLedger` saves claimed positions per dimension. Relevant player
or entity placement and piston movement mark positions ineligible; a completed
harvest/till claims a position once. There is no eviction or restart reset. This
conservative first version also denies repeat experience at regenerated trees
or replanted ground on the same position; forestry/farm renewal is not a claimed
implemented feature. Pre-install block provenance cannot be reconstructed.

Direct player attacks against hostile monsters award bounded effective-damage
experience to the held supported weapon. A target's persistent paid-damage
counter is limited by its maximum health, so healing that same target does not
mint unbounded experience. Air swings, friendly targets and indirect projectiles
do not award it in this version. Natural encounter pacing remains owner balance
work, not an automated acceptance claim.

Each growth strike consumes its current experience-band cost and the configured
material. Counts stop at the recipe's lifetime maximum. Weapon edge adds a unique
main-hand attack modifier; tool edge scales correct-tool breaking speed;
endurance derives max durability idempotently from the item base, treatment and
existing toughness affinity; channeling reduces eligible weapon Qi costs with a
positive-cost floor. Repair preserves components and only reduces damage.
Experience-only updates do not replay the equip animation.

## Presentation and resources

`tools/forging/workshop.py`, integrated through `gen_forging_assets.py`, owns the
station model, five-stage sprites, four tool icons, GUI sprites, recipes, bilingual
strings, fuel tag and its namespaced sound-event entries. Existing weapon models
remain under their dedicated generators. The UI reuses the bundled brush/book
fonts, with paper, ink, dark iron and restrained cinnabar rather than vanilla
stone buttons. It fits the normal minimum 320×240 GUI surface.

`WorkshopScreen` displays the actual workpiece model, hammer lift/contact/rebound,
heat, saved progress, per-item experience and remaining strikes. Hold the hammer
button for consecutive work; releasing stops future intents. Materials and
unavailable-action explanations are exposed as native hover hints. Sounds are
replaceable aliases to vanilla metal/forge, extinguishing, grinding and amethyst
events with distinct operation cues; no synthesized audio is represented as a
recorded smithy.

## Checks and evidence

Local selection: forging/workshop resource tests, affected Modal command planning,
`gen_forging_assets.py --check`, `validate_mod_items.py`. Cloud `workshop-build`
selects forging Java tests, weapon equip-animation and protocol checks plus a jar
with the required generated worldplan resources. `workshop-runtime` adds native
mapped interaction; `workshop-play --cases ...` supports focused reshoots.

Native scenarios: `stages,training,tools,combat,two_players,lifecycle,ui`.
`yuanxian workshop inspect <player>` is operator-only readback; it cannot forge,
award experience or edit a stack. Administrator inventory/terrain/enemy fixtures
are labelled. The collector records real clicks/holds, screenshots, exact item
components, lifecycle readback and a native audio/video sample through an isolated
PulseAudio sink. Each run preserves its selected/completed/unrun cases and failure.

Delivery evidence: [0.70.0 workshop](../testing/2026-10-20-forging-workshop.md).
Owner appearance, tactile feel, sound preference, balance, FPS, discovery pacing
and broad multiplayer remain `not_verified` until observed separately.

---

# Historical prototype and earlier deliveries

The following sections describe their named releases. The staged workshop above
supersedes the immediate production entry and the earlier no-timed-work boundary.

## Forging prototype (0.57.2)

0.65.0 增加下界材料路线：铜锭标签＋烈焰粉＋下品灵石标签可合成一块既有赤铜锭，继续由 `gen_forging_assets.py` 输出；鼎内灌灵仍是替代来源。探索产出与向导提示见 [KB60](60_vanilla_exploration.md)。

锻台、修复课题与 JEI 从受损成品反查修补用料。器谱主材取 `infusion_material`，仅工作台合成的兵器取 `repair.other_materials`；`material_count` 决定主材数量，`costs` 保留下品灵石费用。炼制和维修的灵石使用 `#c:spirit_stones/low_grade`，复用既有完整分配事务。标签结构与兼容边界见 [资源合同](../contracts/assets.md#灵石公共标签)。


The prototype closes learned patterns → material selection → one manually forged
weapon → actual equipment effects → repair. It uses the existing Qingfeng Sword
and Lingxiao Spear IDs, models, animations and combat registry. The table now uses the approved iron/copper open ding model; pattern books still use vanilla book visuals.

## Sources and boundaries

- `forging/ForgingRules` validates bundled `data/yuanxian/forging/rules.json`:
  recipes, combined material costs, supported traits, bounded quality weights,
  per-quality effects and repair. Rebuild/restart for rule changes. The prototype
  layout supports two recipes and four combined materials per selection.
- `ForgingKnowledge` owns the independent `learned_forge_patterns` attachment,
  using the same immutable bounded recipe-set codec as alchemy in a separate
  attachment. `copyOnDeath` owns death copying; learning does not change aptitudes.
- `ForgingTableBlock` opens a private `ForgingMenu` for each player, without a
  BlockEntity. Vanilla close cleanup returns/drops both temporary slots, including
  at disconnect/death. No automation/hopper inventory exists.
- Vanilla menu DataSlots carry per-viewer knowledge and quality cap; buttons carry
  bounded indices only. Every request checks the owning active menu, life,
  spectator status, block and distance. Both sides require protocol25.
- `ForgingCosts.plan` works on copies of the main inventory/hotbar. Only after all
  preconditions and result construction succeed are costs and output committed
  together on the server. An occupied output blocks further crafting/repair.
  RNG is consumed only for a successful immediate forge, with the saved aptitude
  cap. There is no persisted half-finished job or background production.
- `ForgeMark` persists/networks stable trait IDs and quality1..4 on each original
  weapon. Old weapons stay unchanged. `ForgedEquipment` adds a unique main-hand
  attack modifier for sharp, changes vanilla max durability for tough, and
  discounts the existing server-owned Sword Qi cost for channeling. The latter
  rounds down with a minimum positive cost of1 and grants no technique. Spears
  currently disallow channeling because there is no matching active skill.
- Repair copies the existing stack and only reduces damage, preserving all
  metadata. Both forged and old unmarked configured weapons are repairable.
  Tough improves both lifespan and the amount restored per repair purchase.
- `tools/gen_forging_assets.py` owns block/item models, loot, acquisition recipes,
  bilingual strings and its tag entry. Existing combat generators remain owners
  of weapon art; the alchemy generator still owns the H-page foundation sentence.

## Focused checks

Local: `python3 -m unittest tools.tests.test_forging
 tools.tests.test_validate_crafting_aptitudes tools.tests.test_modal_runner`,
`python3 tools/gen_forging_assets.py --check`, the affected alchemy generator check
and item/aptitude validators. Commands above are one-line invocations.

Modal `--preset forging-build` builds committed resources (`-x generateAllStructures`)
and runs forging metadata/cost/effect tests plus learned-knowledge, combat item,
protocol and sword-qi regression tests. `--preset forging-runtime` adds
`tools/forging_evidence.py`: real mapped learning, crafting, repair, cost checks,
two private player sessions and restart/death persistence. RCON is only fixture
setup and readback. `--preset forging-lifecycle` is a narrower diagnostic that
builds the jar and runs learning/forging/restart/death, explicitly waiting for
positive server health after respawn before reading knowledge. It omits combat
and multiplayer checks. Per-run results belong in the delivery evidence record.

Unobserved appearance, sound, feel, balance, owner FPS, broad multiplayer and
natural survival acquisition stay `not_verified`. No timed crafting, minigame,
reforging/ascension, profession XP, new ore generation or special boss materials
are included. These are follow-up design scope, not hidden completed features.

Current delivery evidence: [2026-10-16 forging prototype](../testing/2026-10-16-forging-prototype.md).


## Ding presentation (0.57.1)

The registry and recipe IDs remain `forging_table`; the displayed name is 炼器鼎 /
Forging Ding. `tools/forging/ding.py` owns the approved wide iron belly, three low
feet, two upright ears and open hearth. `tools/forging/ding.json` owns the palette
and bounded feedback settings. `gen_forging_assets.py` exports both cold/lit models,
the atlas, item transforms, eight facing/lit variants and `forging/ding.json`.
Collision is derived from the same authored geometry; minor straps/rivets do not
become separate collision pieces. Use `.venv-preview/bin/python
 tools/gen_forging_assets.py --preview` for actual-model offline views.

`ForgingDingVisuals` validates/loads the generated shape and feedback data and
rotates collision to each horizontal direction. Propertyless old block states
fall back to north/unlit. `ForgingTableBlock.completed` runs only after a successful
server inventory transaction, synchronizing a bounded LIT pulse, light, sparks
and sound to nearby clients. A vanilla scheduled block tick ends it; repeated
successes during an existing pulse emit feedback without extending it indefinitely.
Scheduled ticks survive ordinary world saving. The pulse owns no jobs, costs or
items. Cold blocks produce no ambient particles. No BlockEntity was added.

`--preset forging-ding` performs the generated-resource check, focused block /
forging / protocol Java tests and jar, then mapped placement/forging/repair visual
capture plus an actual saved lit pulse and restart. This is a presentation-focused
run, not a repeat of all forging/multiplayer acceptance. Owner appearance, sound,
feel and FPS remain `not_verified` until separately observed.

Ding delivery evidence: [2026-10-16 forging ding](../testing/2026-10-16-forging-ding.md).


## Material acquisition (0.58.1)

Three ordinary additive items retain their registry IDs and consumers in
All ingot items share the flat-ingot silhouette in `tools/ingot_shape.py`; the bar/cake/block shape studies are not production shapes.

`forging/rules.json`. `xuantie_ingot` now displays as 玄铁锭 / Dark Iron Ingot;
the mining product is `raw_xuantie` (粗玄铁 / Raw Dark Iron). Smelting or blasting
raw dark iron produces the ingot. Existing stacks and old forged weapons need no
migration.
The removed 0.57.2 workbench recipes/advancements remain explicit retired outputs;
`gen_forging_assets.py --check` rejects their reappearance.

### Copper infusion

The existing ding menu opens `CopperInfusionMenu` through a bounded button intent.
It retains the same placed-block validity, living owner, current-menu and spectator
checks. A batch accepts `c:ingots/copper` members, an input slot and a take-only
output slot. Start/resume requires awakening; each server pulse plans a complete
batch charge before calling `CultivationService.spendSpiritualPower`. There is no
client-side cost or item mutation. A successful pulse updates the ingots or converts
the whole batch; insufficient power pauses without a partial charge.

`yuanxian:copper_infusion` is bounded, persistent and network-synchronized **paid qi
per ingot**. Progress moves with the copper, so splitting cannot multiply investment,
and stacks with different paid progress do not merge. The rules plan only the
remaining cost, including a final shorter pulse. Closing, walking away, logout or
block removal returns both temporary slots through vanilla `clearContainer`; a full
inventory drops the items by vanilla rules. Normal death-drop/keepInventory behavior
applies. The paused progress survives item saves/restart; there is no offline job.
Using unfinished copper in another vanilla recipe can consume it normally and does
not refund its invested qi.

Each viewer owns their temporary slots. Another player using the same ding has a
separate batch. The ding's short shared light/particle pulse is cosmetic only. The
screen displays the input/output, remaining batch cost, available power and gradual
red runes. Any item with paid infusion metadata has a localized progress tooltip, even if a reload removes its copper tag membership. Compatibility
protocol 27 covers the new menu, component and block registries.

### Natural extraction

- `xuantie_ore` is a vanilla ore configured feature in Overworld stone/deepslate,
  restricted to the authored deep height range. Air exposure is retained. Iron-tier
  pickaxe drops `raw_xuantie`; Silk Touch yields the block and Fortune applies.
  Smelt or blast raw dark iron into `xuantie_ingot`.
- `edge_tempering_sand_deposit` is a stable compact sediment block, shovel-mineable.
  `EdgeSandFeature` examines real topography and replacement tags; it places bounded
  patches only beside water or in the authored shallow depth. Biome placement is
  limited by `has_edge_tempering_sand`, evaluated after surface-height placement. It never replaces deep floors or arbitrary
  inland ground. Silk Touch yields the block; ordinary extraction gives usable sand.

Both sources generate in new Overworld chunks only, are shared finite world blocks,
and have no local refill timer. Finding and clearing one deposit can supply several
weapons. Generation/harvest tuning is an initial balance candidate, not owner approval.

### Sources and focused checks

- `src/main/resources/data/yuanxian/forging/acquisition.json`: sole authored infusion,
  ore and sand tuning. `InfusionRules` consumes the infusion section at runtime.
- `tools/forging/materials.json` schema v4: IDs, material tags, names, descriptions and acquisition
  hints. `materials.py`: item sprites and models.
- `tools/forging/acquisition.py`: tuning validation, deposit textures/models/loot/tags,
  configured/placed features, biome modifiers and infusion screen sprites/strings.
- 玄铁矿和淬锋砂层贴图复用 `tools/ore_textures/textures.json` 与
  `tools/ore_textures/generate.py`；两者分别使用 1.21.1 深板岩和沙子衬底。
  当前自然矿材参数及砂层数量上限与搜索半径的关系见[矿物资源说明](../features/mineral-resources.md)。
- `gen_forging_assets.py`: integrates these outputs; `--materials-preview` renders
  actual item PNGs. Never hand-edit the generated assets.
- `CopperInfusionTest`: progress codec/wire bounds, costs, partial resumption, splitting,
  batch limits and insufficient-power refusal. Python tests check generator drift,
  retired outputs, worldgen/drop/tool resources and the chunk-palette evidence parser.
- Modal `--preset forging-acquisition`: focused build plus real natural-world deposit
  readback, mapped mining/tool gates, infusion/refusal, interrupted restart, two-client
  batches and forging with the acquired materials. Administrative teleports, tools,
  copper/power and safe access tunnels are fixtures; they do not prove discovery time,
  owner balance, appearance or feel. Those remain `not_verified`.

Historical workbench evidence applies only to 0.57.2:
[2026-10-17 forging materials](../testing/2026-10-17-forging-materials.md).

Current acquisition evidence: [2026-10-17 forging acquisition](../testing/2026-10-17-forging-acquisition.md).


## Tag compatibility and allocation

Default trait costs use `#yuanxian:forging_materials/{xuantie,chitong,edge_tempering_sand}`.
`materials.json` owns each tag ID and member identity; the generator emits item tags
and bilingual tag labels. `acquisition.py` additionally emits block/item
`c:ores/xuantie` -> `c:ores` and the independent sand-deposit classification.
Special materials are not members of ordinary copper/iron/sand tags.

`ForgingIngredients` resolves live item-tag membership. The cost map still accepts
concrete item IDs, including version-1 rules; current rules use schema version 2.
The client counts all matching stacks, displays an available member (or a defined
member when absent), and uses a localized tag name. Empty tags display a barrier
placeholder and cannot silently fall back to the original material.

`ForgingCosts` performs an integral flow allocation between inventory stacks and
requirements, then applies the result only to copies. Residual paths allow a broad
tag to release an item needed by a narrower requirement. A shared stack never pays
two costs with the same units; no feasible assignment means no consumption. Tests
compare 6,912 small overlap graphs against exhaustive assignments, in addition to
concrete-ID, empty-tag and mixed-stack cases.

Infusion slot insertion, shift-click and per-pulse eligibility all use the common
copper tag. Paid progress remains on the original input item, including external
copper ingots. Removal from the tag pauses eligibility without erasing the component;
restoring membership allows continuation. One batch is still one stack, so differing
item IDs or progress values are not merged. Tag recognition does not imply compatibility
with arbitrary custom behavior implemented by every third-party item.

Modal `--preset forging-tags` builds the jar and runs the focused tag collector.
It uses a disposable-world datapack with vanilla stand-ins to prove the actual
membership/reload path: common and special tags, alternative copper and restart,
alternative additives, overlap reallocation/refusal, and empty-tag refusal. It does
not repeat natural worldgen or claim a tested external modpack. The Java tests use
`--preset forging-build` separately.

Tag integration evidence: [2026-10-17 forging tags](../testing/2026-10-17-forging-tags.md).

## Quality presentation (0.58.2)

`item.QualityDisplay` owns the shared palette; `ForgingQualityDisplay` provides localized weapon quality labels:
unmarked weapons show white 凡品 / Mundane; qualities 1–4 show green, blue,
purple and gold. The display-only zero is never written into `ForgeMark`, whose
codec remains 1–4. Existing stacks need no migration and enchantment does not
promote forging quality.

`CombatWeaponItem` colors the name and quality tooltip, including ordinary anvil
names without mutating their saved components. `ForgingScreen` colors the ceiling
label from the same palette. Client-only `client.item.QualityFrames` registers an
`IItemDecorator` for registered `CombatWeaponItem`s and, since 0.58.3, `AlchemyPillItem`s,
plus a `RenderTooltipEvent.Color` listener.
This also keeps the non-forgeable basic gauntlet consistently white/Mundane,
without adding a gauntlet forging recipe.
The 1px icon frame lies outside the 16px icon, below count text, and follows the
normal item-decoration path in inventories, containers and the hotbar. Tooltip
borders use the same color; the background and layout remain vanilla.

Modal `--preset forging-quality-preview` checks generated resources, builds the
jar and runs presentation-only fixture captures. It selects all five qualities,
both weapons, hotbar/inventory/chest, renamed/enchanted/damaged items and saved
component non-mutation. This is not a crafting or broad compatibility rerun.

Delivery evidence: [2026-10-17 weapon quality colors and frames](../testing/2026-10-17-forging-quality.md).

## Quality picker (0.58.4)

`QualityPickerItem` is creative-tab/command acquisition only, with no recipe or
loot. `client.item.QualityPickerScreen` opens from mapped use input while the item
is held, including spectator mode; no game-mode or operator requirement is added.
The client searches registered `yuanxian` items locally and submits only item ID,
quality, trait index and one/full-stack intent through `QualityPickerPayload`.
Protocol 28 covers the added item/intent. The server requires a living holder,
reconstructs the result using `PillQuality.apply` or `ForgedEquipment.apply`, and
plans inventory insertion on copies. Unsupported quality/trait combinations and
full inventories produce no item. Ordinary items are available only unchanged.

`tools/gen_quality_picker_assets.py` owns the knowledge-book model alias and
bilingual picker strings. Modal `--preset quality-picker-build` only compiles and
packages committed resources. The user explicitly requested no tests or runtime
validation for this delivery; gameplay/UI/multiplayer acceptance is `not_verified`.


## 阵石与附魔

普通炼器鼎通过「炼制阵石」菜单消费当前修为和紫水晶，门槛与价格在 `enchanting/rules.json`。阵石装入附魔台下的托座，限制刻写等级。扩展台、篆纹阵和藏纹匣的玩法及两套多方块的摆放见[篆纹阵](../../guidebook/getting_started/seal_array.md)和[仙纹图书馆](../../guidebook/getting_started/cangwen_array.md)。

扩展附魔沿用原版附魔组件、适用标签和互斥关系。仙纹图书馆的收录等级和库存随藏纹匣保存，调配后的物品保留炼器组件。四把锻锤与六款柄材使用 `tools/forging/tool_components.py` 的放样，锻器台的炉膛、台围和砧角见 `tools/forging/anvil_profile.py`。


## 取物器快捷搭阵

创造玩家主手持品质取物器，在「快捷搭建」选择青铜丹炉阵、玄枢炼器鼎、篆纹阵或仙纹图书馆。服务器根据现有蓝图、点选地面和朝向确定区域，客户端绘制带实际方块材质的透明预览。确认包只回传本次预览票号，服务器重新校验位置、区块、区域状态和占位。搭建会清理整个预览区域，保留点选的地面；放置事件被拒绝时恢复原状态和方块实体。
## 五境套装护甲的炼器配方

`tools/forging/armor_sets.py` 读取正式套装目录、套装锭炉方境界和玄铁甲各部位工序，生成十五套护甲在 `forging/rules.json` 与 `workshop.json` 中的配方。`IngotRecipes` 在「器谱」页提供对应的卷轴，书和套装锭的用量由 `forging/ingots.json` 控制。起坯、自动制作、手工加工和装配走普通护甲工序。器谱用正式装备图标生成卷轴图案，工件模型按护甲部位复用既有工件网格。

## 五境套装兵器和工具

`equipment/immortal/implements.json` 持有境界基础值和各器型用料。`tools/immortal_implements/` 维护定稿网格，拳套使用三款原有露掌模型的佩戴基准。用 `python3 -m tools.gen_forged_arms` 同步战斗目录，再用 `python3 -m tools.gen_forging_assets` 导出器物、器谱和锻造工件。新器谱由鼎提供，境界与鼎阶随套装锭。低阶拳套手工装配时将柄材槽留空。拳套按兵器结算品质和历练。

`node tools/immortal_implements/export_motion.mjs` 导出材料动效时间轴，并从成品模型取出刃部、拳背和工具头的附着点。普通持握与佩戴拳套各自在实际绘制模型的局部坐标中播放循环动效。服务器确认命中或作业后，向追踪者同步操作者、手槽和物品 ID，该手槽正在绘制的器物短暂亮起。显示范围属于特效数据。
