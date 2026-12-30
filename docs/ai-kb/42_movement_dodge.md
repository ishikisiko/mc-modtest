# 闪身、护身与韧性（0.217.1）

玩家操作、各境界效果和黄阶秘籍配方见[游戏指南](../../guidebook/getting_started/movement.md)。[原设计页](../features/previews/movement-combat-20261222.html)保留 0.216.0 的推演，惊鸿步按加强版实现。判定与数值以下述代码和配置为准。

## 功法与输入

- 目录中六门闪身和十三门护身都属于 `movement`。`TechniqueEffects` 中 `movement` 与 `guard` 互斥。非五行身法和配方由 `tools/technique_catalogue/catalogue.json` 维护；五行护体由 `tools/elemental_arts/arts.json` 维护，保留原 ID 和前置常用技。五行遁术仍属主动绝技。专用小图从 `tools/advanced_arts/defense_icons.py` 经 `tools/gen_advanced_art_icons.py` 导出。
- `H → 技能` 由 `SkillBindingsPage` 分出技能、闪身、护身三个页签。`CombatPreference` 独立保存六键、掐诀、闪身、护身。两种身法可指定、自动或清空。自动闪身按品阶和 ID 排序；自动护身先筛选可用兵器，同品阶优先匹配兵器的招式。改绑不重置冷却。
- 协议 129。`CombatDodgeIntentPayload` 仅传方向；`DefenseInput` 传抬手、保持、松开和闪身长按状态。服务端校验学习、前置、境界、手持物、资源与窗口。`ClientDefense` 只在修行战斗模式下、护身与交换副手同键时接管交换输入。保持消息只延长已有输入，不能重复触发抬手。切换模式、退出和实体离开时清理姿态及移速修饰。
- `CombatHotbarPayload` 含六键、右键剑气、闪身、护身共九个状态位。`CombatDodgeStartPayload` 允许零距离。`DefenseState` 通知本人及跟踪者更新动作。`ClientCombatClock` 驱动客户端进度，服务端才决定何时打出原招。

## 韧性和伤害

`combat/poise.json` 按 `beast/index.json` 的实体 ID 为全部妖兽分档，玩家单独配置，修士使用 `cultivator` 档。主动技能表覆盖 `ArtDefinition.all()` 中的 166 门绝技和剑气诀。15 式普攻取各自 `reaction.hitstun_ticks` 乘 `basicFactor`，玩家的原版近战也乘这个系数。掐诀按 `hands` 的分段数值结算，段数与 `elemental_arts.json` 的 `combos` 对应。`CombatSession.HeartContact` 按本次施放和目标记录额度，后续阶段、投影和剑气沿用原记录。每次施放对同一目标最多计 `castHits` 段，总数不超过 `castLimit`。0.217.1 按同境界普攻的击杀次数重排敌人上限：只用普攻时，一般到临死前后才失衡一次。

1. `CombatEvents` 对同一次来伤先检查闪身，再检查护身。`CombatImpact` 区分直接攻击、周期伤害和穿透来源。减免后保留原有肉身防御、护甲和护盾流程。
2. `LivingDamageEvent.Post` 的实际正伤害触发削韧。`CombatDamageService` 以目标、伤害来源与容器深度匹配主击；护身用本次 `DamageContainer` 传递削韧倍率。闪掉攻击或完全抵消伤害不削韧。NeoForge 21.1.233 在来伤取消时会提前返回，`CancelledDamageMixin` 在所有监听器返回后仅弹出当前取消的伤害容器。
3. `CombatReactionService` 按 `growth` 表给韧性上限乘目标的境界系数，给削韧乘攻击者的境界系数，再处理霸体、慢招前摇和护身。系数按大境界和小阶段取值，每个大境界翻倍，没有境界记录的生物按凡人算，不读取生命和攻击。`PoiseMeter` 分别记录累计损失、恢复时限与起身保护。普通顿帧只暂停动作。失衡才打断招式、执行本次击退并进入硬直。首领有单独时长，已有专属破绽和霸体窗口保留。
4. [潜行观察](../features/observation.md)的境界文字与头顶条共用投影坐标；不用先命中目标。头顶两条由 `client/combat/EnemyBars` 管理，只跟踪本人打中过的 `Mob`。每次未在免削期内的削韧，服务器向跟踪者发一份 `PoiseState`，包含已削比例、失衡与免削时长、是否慢招。血量读原版同步值，兽类慢招由客户端按 `shownMove` 判断。`EnemyBar` 推进时间，`EnemyBarPainter` 按整像素绘制长刃血条和对锋韧性条，样式稿为[头顶血条与韧性条预览](../features/previews/poise-bar-20261222.html)。首领档只画韧性条，末影龙和凋灵不画。开关写入 `yuanxian-enemy-bars-client.toml`，配置界面可改。

## 伤害飘字与化神首领空战

协议 129 的 `DamageNumber` 仅向伤害来源玩家发送。服务器在 `StatsRuntime.afterDamage` 读取同一伤害容器前后的生命差；全额吸收和未损血的命中没有数字。客户端 `DamageNumbers` 使用和头顶条相同的投影，按目标、破绽、招式和持续伤害类型合并。开关为 `yuanxian-enemy-bars-client.toml` 的 `damage_numbers`。

邀战晏登真、烛九阴需要化神并学会《御空诀》。`ArenaScene` 在峰下用本场方块账簿布置落脚石阶。首领不再授予飞行权限。借力补充余量，闪身冷却独立计时。

## 空中身法与瞄准

三册秘籍由功法目录生成，学会后在修行战斗模式自动生效。`AirMovementRules` 读取 `combat/air_movement.json`；`AirReserve` 分开记录踏步数、停招、余量和借力次数。研读前置与熟练度沿用原功法系统，前册圆满可传承，三册不参与升炼。服务器按实际命中或避开攻击结算每次腾空的一次修习。

`AirMovement` 处理按键、飞行和失衡，`AirStride` 逐段检查闪身、追击与冲刺的身体扫掠，`AirStrike` 让俯冲途中和落地共用一份命中记录。`ClientAirMovement` 显示余量并混合 PAL 动作，素材由 `tools/air_movement_poses.py` 经 `tools/gen_sword_pal_anims.py` 生成。玩家操作见[身法指南](../../guidebook/getting_started/movement.md)。

`RealmArtTargeting` 起手保存目标和射线，`AirArtAim` 处理倾斜轴、布阵、分头落点和中空阵带，`AirArtPath` 处理前冲、后撤与砸落。出手时的坐标变换同时用于预警、演出和伤害。九曜坠天、定军三桩和百木争生按独立落点拆分演出轨迹，招式阶段、逐目标上限和伤害仍由原时间轴管理。判定和网格由 `tools/realm_arts_runtime` 烘焙。

## 闪身时序

`CombatSessionManager.dodgeTiming` 区分空闲、等待命中段结束、暂停续招、收招保留下一式和取消。`CombatDodgeService` 在提交位移前复核冷却和灵力。命中段只记录一次输入，沿用原动作版本，动作中断时清除。`CombatSession.pauseOneTick` 延后动作起点和连段期限。剑气蓄力期间松键会排队，保护结束后从保留的进度出剑。第二次闪身或正在位移的遁术会取消原招。`RECOVERY_DODGE` 保留下一式，掐诀也保留后续段。

`CombatStepService` 对地面路径逐段检查支撑，空中检查完整扫掠体、区块与世界边界。`WindStepState` 保存空闪次数、追加机会和共用冷却截止时间。落地由脚下碰撞几何确认。学会凌虚步前，每次腾空可空闪一次，踏风步成功闪开敌击后最多追加一次。学会后空闪受飞行余量约束，仍按装备的闪身结算耗灵、保护和冷却。

`combat/defense.json` 维护完美时间、出招中位移、护身上限和各特殊效果间隔。闪身开始时记录身体原包围盒。前四刻内，敌方直接攻击被本体闪掉，或实际攻击几何与判定影相交且视线、敌我等条件成立，都可触发一次完美闪避。判定影不生成实体，不挡箭，不耗命中名额。先天剑心共用这次触发。流云步缩短普通冷却并放行出招；游龙身强化所续的原招；惊鸿步补闪清除普通冷却，独立间隔仍保留；照影身只记录触发者；太虚身长按到保护结束进入虚化，期间限制攻击和用药。

## 护身和修士

`CombatGuardService` 先检查姿态、来向及兵器，用实际挡下的伤害结算灵力。重击超出上限时，超出的部分不减免，按全额削韧。截锋式和抱山式使用原本的剑意、蓄劲池；拦门式按目标碰撞箱和枪锋有效距离推退。五行积蓄提高防护上限，挡下后可留下供心法转换的护体余势。余势不提供第二层减伤。不坏身单独按启动成本、持续时间和最大生命比例限制来伤。金蝉身区分未按键时的自动防护与主动正面护身。

`npc_combat/rules.json` 配置各境界基础身法。`NpcSkillRuntime` 先看已学与自动施放优先级，测试单位沿用显式配置。`NpcCombatGoal` 检查敌人的出招时机、来袭飞行物、生命和当前动作，再调用共用的闪身与护身入口。命簿化身不把基础招式写入购买记录。

## 核对入口

- `CombatDefenseTest`：实际运行目录覆盖、荒林尸失衡、恢复保护、多段上限、空闪追加和挡伤结算。`CombatDodgeCancelTest` 覆盖收招续段。网络与布局分别看 `SkillBindingsPayloadTest`、`CombatHotbarPayloadTest`、`ArtHotbarLayoutTest`。
- `python3 tools/gen_technique_catalogue.py --check`、`python3 tools/gen_elemental_arts.py --check`、`python3 tools/gen_advanced_art_icons.py --check` 与 `python3 -m tools.combat_targeting.generate --check` 可分别核对所属资源。
- `/yuanxian combat dodge status [玩家]` 查看当前闪身、剩余冷却和保护；`DODGE_DEBUG` 记录请求、实际距离和取消伤害。`/yuanxian cultivation manual <玩家> <功法 ID>` 给予秘籍。指令结果和逻辑检查不能说明实际按键手感、联机延迟或动画观感。

相关说明：[功法目录](41_technique_system.md)、[战斗数据](34_combat_data_and_capture.md)、[妖兽运行时](38_hostile_beasts.md)、[先天天命](48_innate_fates.md)、[战斗技术约束](../contracts/combat-entities.md)。

0.40.0 的魔狼采集使用 `python3 -m tools.combat_capture dodge`，当时的数据与录像索引保留在 [README 的历史记录](../../README.md#movement-dodge-0400)。原脚本中的距离、旧前置和仅收招取消等预期仅适用于当时版本。
