# Realm Statistics and Wilderness

当前修炼属性已改为[逐阶段加值与肉身防御](../features/additive-cultivation-stats.md)。
`data/yuanxian/stats/progression.json` 是凡人至金丹的生命、攻击、肉身防御、灵力和品质奖励的唯一数表。
玩家保存筑基来源与金丹品质，profile v5 / protocol59；装备贡献不会再被境界整体放大。

## 成长和权威

`CultivationService` 仍是玩家档案的唯一替换入口。数值根据阶段、筑基来源、金丹品质重新计算，使用稳定 ADD_VALUE 修饰替换；
刷新、补基、重登不重复奖励，扩容不自动补满生命或灵力。copyOnDeath 不额外叠加 Clone 复制。
物理 NPC 和原版怪物叠加默认下品的境界贡献。妖兽、精怪、地域亡灵和野生动物改用 `data/yuanxian/stats/monster_growth.json` 的种族曲线，说明见[怪物成长曲线](../features/additive-cultivation-stats.md#怪物成长曲线)。各自的原生属性、出生记录与地区身份都保留。
未设计的 NPC 元婴数据仍沿既有配置；当前玩家链止于金丹后期。离线命簿斗法不在本轮范围内。

## 伤害

独立 `body_defense` 和 `defense_penetration` 在同一伤害容器里只结算一次。低防线性、高防平滑趋近保底，参数来自同一数表。
自定义伤害保存攻击和招式收据，原版近战读取攻击属性，将攻防对抗置于招式/暴击倍率之前；投射物使用自身伤害基准。
以已减免主击为基数的火灵衍生伤害不递归扣防。环境伤害与管理性绕过伤害保持各自边界。

原版护甲、韧性、附魔、药水与吸收各执行一次。`CombatRulesMixin` 只调整第一次 clamp。
护甲超过 30 时，这一步使用装备数表的溢出曲线及对应上下界。物理穿甲仍在护甲步骤生效。
套装的最终防护接在吸收之后，先处理架守和暂缓，再处理玄极的常驻减伤。
六种分类抗性及其独立抗性穿透在原版减免后、吸收前结算。
`stats info` 展示基础数表、有效属性、两项品质及修饰来源；`stats trace` 区分攻防、护甲、抗性和实际失血。

## 验证边界

H → 内视已接入天道筑基和三档金丹正式雷劫；承受指定次数有效命中并存活后结算。详细条件和命令见[突破雷劫](../features/tribulation.md)。
原生 fixture 不构成玩家映射输入、手感、多人或 FPS 验收；正式入口的映射输入和实际结果需单独记录。

## Regions and wildlife

### 普通怪物的生成权重与境界下限（0.112.2）

`VanillaMonsterSpawnModifier` 在 NeoForge 的 `MODIFY` 阶段修改群系敌对生成表。
`data/yuanxian/neoforge/biome_modifier/scale_vanilla_monsters.json` 中的 `multiplier`
是原版怪物的权重系数，只作用于 `minecraft` 命名空间的 `MONSTER` 条目。
整数权重四舍五入，正值至少保留 1，原有 0 继续为 0。新增怪物、动物、群体数量、
生成成本和敌对生物容量不跟随改变；刷怪笼、袭击等独立生成入口不走群系权重。
该系数改变刷怪池中的相对概率，不承诺实测数量或占比同比下降。

0.254.0 起，同一文件的 `undead_variant_share` 决定亡灵变体在僵尸、骷髅名额里占几成，当前为 0.75。
`multiplier` 先生效，然后按「权重 × 平均组数」计算名额：僵尸、村民僵尸、尸壳的名额分给行尸，
骷髅、流浪者、沼骸的名额分给骸弓。两者合计的出现数量不变，苦力怕、蜘蛛等不受影响。
没有登记变体的群系不做分配。要让变体更常见或更少见，改这个数；要增减某一款所在的群系，改
`tools/undead_roster/catalogue.json` 后重新生成。

0.144.1 起，主世界普通原版怪物、妖兽和地域亡灵使用各州的 `beast` 范围均匀抽取境界。东荒的 `mortal_vanilla` 启用原版怪物专用的凡人下限，取值来自 `vanilla_monsters.json`。下界和末地按探索地点的范围抽取。

地区配置的 `encounter_max` 用于群落和江湖榜远征首领。灾厄试炼使用高于日常上限的境界，其中有多档时最高一档留给首领。中州因此在灾厄试炼出现化神初、中期，并在新接远征中出现化神后期首领。怪物在出生时保存抽到的境界，之后跨州移动或重载继续使用该境界。

`data/yuanxian/wilderness/rules.json` maps region IDs to inclusive beast and
rogue realm-stage ranges. Region IDs, generated region tiers and realm indices
are separate concepts. The existing region runtime is read-only; wilderness
consumes its position queries. Outside its supported area or outside the
overworld, no region is invented.

Natural wolves have biome spawn resources and a registered placement rule.
Their realm is sampled once at birth and saved. Moving across a region boundary
or reloading never rerolls it. Legacy command/egg wolves retain their baseline;
diagnostic assigned wolves are explicitly distinguished from natural spawns.
The existing empty loot table and combat presentation remain unchanged.

### Ordinary vanilla monsters (0.63.1)

**0.65.0:** [KB60](60_vanilla_exploration.md) extends new births with structure/scenario floors and explicit Nether ranges. The paragraphs below describe the original regional integration. Spawn eligibility, saved-birth compatibility and the shared damage path remain in force; the older other-dimension baseline statement no longer describes configured Nether births. End mobs and the four excluded special bosses remain unchanged in V1.

`VanillaMonsterRealms` consumes the same region `beast` ranges. Its separate
`wilderness/vanilla_monsters.json` declares eligible spawn reasons, excluded
special monsters and non-attribute damage types. Only `minecraft` entities in
the `MONSTER` category are eligible. Natural/chunk births, spawners (including
trial spawners), structures, patrols, events, reinforcements and other declared
gameplay births are covered; command/egg births and previously saved unassigned
entities retain baseline. Wither, dragon, warden and elder guardian are excluded.
No region assignment is invented outside the supported overworld area.

The finalize-spawn event records a pending birth before vanilla initialization;
the entity-join event applies permanent health/attack modifiers after native
size and attribute initialization, then fills health once. The saved
`yuanxian:vanilla_monster_birth` records realm/stage, profile, actual region,
birth coordinates and reason. Later joins do not heal or reroll. Native slime
splits and hostile conversions inherit that record. Outer worldplan births
retain their actual outer region ID while consuming their profile's range;
actual region `tier` does not change that range.

Native bases such as ravager health can exceed the authored player/beast base
envelope. `RealmStats.vanillaDerived` preserves those bases and caps derived
values at the configured effective limits; it does not loosen authored-data
validation. The realm assignment still supplies the common growth factor for
armor pressure and non-attribute damage.

Melee and slime contact already consume the attack attribute. Declared arrow,
trident, projectile, magic, explosion and thorns sources from assigned vanilla
monsters instead apply one growth factor at `LivingIncomingDamageEvent` before
defense. This also covers explicitly assigned ruin monsters. Environmental
damage and unassigned attackers are unchanged. Potion duration, ongoing poison
without an attributable owner, explosion radius and block destruction are not
scaled. Existing armor/typed-resistance stages still execute once.

Bounded validation: `.venv-modal/bin/python -m tools.modal_runner run --preset vanilla-monster-realms --ref <commit>`.
The preset runs stats/wilderness unit tests, builds the deliverable jar, and
boots an isolated dedicated server twice for native spawn/damage/convert/split
fixtures and real save/restart. `src/realmEvidence/java` is opt-in through
`-PvanillaRealmEvidence`; packaging with that flag is forbidden. These are
developer fixtures, not stochastic spawn-density or mapped-player evidence.
See [the measured 0.63.1 report](../testing/2026-10-18-vanilla-monster-realms.md).

Rogue encounters select existing living, eligible unsected ledger people in
the local region. `WorldSimAvatars` is still the sole avatar spawner, and its
global identity map prevents a person appearing twice for two players. Wild
projections share global caps with sect projections and use bounded attempts
in already loaded chunks. If a region has no eligible person, no fictional
person is added to the ledger. Changed eligibility or distance withdraws the
projection. These avatars keep the existing invulnerability and disposition;
this change does not make them combatants.

Both numerical and wilderness rules are bundled startup data. Rebuild/restart
after changing them; `/reload` is not a numerical hot-reload promise.

## Validation

Run `tools/validate_realm_stats.py`, its mutation tests and the Java `stats.*`
and `wilderness.*` tests, alongside the gameplay/entity/cultivation/world-sim
gates required by `AGENTS.md`. The custom-entity validator checks declared
natural spawning resources instead of blanket-forbidding natural wolves.
The jar must contain both rule files and the wolf biome resources.
`wilderness info` reports the actual biome spawn table, difficulty, lighting and
a fixed-seed placement probe only for an already loaded FULL chunk; queries
neither load chunks nor consume the world's RNG.

`tools/realm_stats_evidence.py` collects bounded developer evidence using the
isolated physical-client capture session, server diagnostics and mapped input.
Retain failure attempts and distinguish setup, server, client, test and restart
times. The README command manual and acceptance ledger are the user-facing
entry point. Automated evidence does not establish owner combat feel, encounter
density or multiplayer acceptance.
See [the measured verification report](../testing/2026-10-14-realm-stats.md).


0.61.0 adds `yuanxian:fire_spirit`, tagged as fire damage, for attributed fate burns
and bursts. It uses the existing fire-resistance channel without changing physical
hits or granting the other elemental attack routes. Derivative amounts enter the
ordinary mitigation path once, with explicit no-proc attribution; see [48](48_innate_fates.md).

## 玩家生命显示（0.80.1）

`client/hud/HealthBarLayer` 替换原版玩家爱心图层，读取已同步的 `getHealth`、`getMaxHealth`、`getAbsorptionAmount`，不改属性、治疗或伤害。朱砂条以真实生命上限为分母，吸收生命独立金条和 `+数值`。0.80.1-fix1 去掉生命、吸收和状态名称文字，保留血量数值、中毒／凋零／冰冻配色及低血量边框。`HealthBarLayout` 固定宽度和占用高度，不随生命值增加行数。

护甲和辟谷前的饥饿由原版绘制在共同基线，随后更新 NeoForge 的左右 HUD 高度预算，让气泡、坐骑生命、物品名与动作提示避开状态条。底部状态条遵循生存类 HUD 的可见条件。

从 0.171.3 起，辟谷时把快捷栏上方的 182 个 GUI 像素分为两条各 88 像素的状态条，中间留 6 像素。左侧显示生命，右侧常驻显示同步的灵力当前值和上限，原有左上角灵力面板同时撤下。0.203.6 起只要有灵力上限（练气起）就用这套双条布局；辟谷前的饥饿图标仍由原版画在双条下方的基线，辟谷后才隐藏。左上角灵力面板只剩在不画生命条的视角（如创造模式）里出现。剑气蓄力进度显示在右条上方，灵力不足被拒绝时右条闪出金色边框。药效图标和额外吸收生命跟随左条。定向布局检查为 `HealthBarLayoutTest`。

[0.80.1 生命条实机与构建记录](../testing/2026-10-22-player-health-bar.md)。

## NPC 天骄与共享数值（0.119.0）

NPC 使用自身保存的筑基、金丹品质，元婴使用 `progression.json` 的最低档加法成长；玩家上限仍为金丹。`NpcCultivation` 负责首次身份、成功突破的独立品质和纯灵力运算，`NpcCultivationRuntime` 将命簿身份投影至实体并复用玩家恢复计时。`NpcCombatProfile` 不再保存独立 spirit 占位值。

普通实体的身份只抽取一次并写入实体 NBT；命簿人物只写 Person，不从化身诊断 NBT 读取结果。属性使用相同 ADD_VALUE 修饰，装备保持独立。界面 `NpcProdigyLabel` 读取实体同步身份，在姓名下以现有书法字体显示“天骄”。命簿格式 13、网络协议 61；当前开发版本拒绝旧命簿格式。规则和边界见[修炼属性加值](../features/additive-cultivation-stats.md)。
