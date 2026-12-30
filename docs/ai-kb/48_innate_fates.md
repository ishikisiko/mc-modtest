# Innate Fates (先天气运)

在 H → 修炼觉醒时自动学会《基础吐纳诀》。全部天命按花费分列，玩家在点数预算内自由搭配，未确认可在 H → 先天继续。确认空选也会生成开局技艺资质，未选择的词条不贡献加值。测灵碑仍可使用，玩家和 NPC 均可同时选取同类的不同词条。

当前 44 项先天天命均有正式玩法，见[天命目录](../innate-fates-design.json)。

## 太初剑骨与驭剑令

实际入口见[游戏手册](../../guidebook/getting_started/fates_and_skills.md#太初剑骨)。确认天命时发放认主剑。主手持其他剑时仍可协战，本剑形态加成只作用于本剑近战与剑灵。阶段、灵力、出剑、试剑及五剑同出的参数由 [rework.json](../../src/main/resources/data/yuanxian/fates/rework.json) 提供。

- `CompanionSwordRuntime` 校验天命、主人、剑和快捷栏，接收 `StatsRuntime` 的实扣生命回执。试剑要求主人用剑与剑灵各自造成伤害，目标死亡时按同一件剑和下一境核对。剑形、战绩和 `SwordBond` 经 `CultivationService` 存入 `FateExtras`；换招不刷新 `FateAbilityCooldowns` 中按剑与招式保存的冷却。
- `SwordSpirit` 选择交战目标，手动指派时留住当时的锁敌对象。每个 `SwordBlade` 独立推进飞行和攻击。剑灵使用 `CombatImpact.SpiritSword` 标明来向，伤害走共享结算，不能用自己的命中给自己回灵。
- `SwordLesson` 校验已学剑法及施展条件。`SwordSpell` 只使用剑的动作记录；五境绝技沿用 `RealmArtCast`，出招位移只移动剑。亲传剑阵按施放者、功法和是否来自剑灵区分。客户端通过 `SwordSpiritNetwork` 接收剑位、形态、施法与灵力，传法只上送格号与功法 ID。

## 枪拳天命和资质

玩家确认选择后，剑术、枪术、拳掌的专属传说／神级／大道词条依次加 10／20／30 点对应资质。亲金、亲木、亲水、亲火、亲土各加 5 点对应灵根，五种神级灵体各加 20 点，凤凰灵体加 30 点火灵根，厚土圣胎加 30 点土灵根。同系可叠加。缺失或为 0 的灵根从 0 点起算，如亲火和凤凰灵体合计可让火灵根从 0 提升至 35。新 NPC 在抽取后结算一次，命簿化身沿用命簿中的结果。加点从各词条的 `*_aptitude_points` 读取，独立于后天培养。玩家重置选择时，`FatePointGrant` 按原入账记录撤销，保留培养进度。

| 词条 | 触发与结算 |
|---|---|
| 透骨枪意 | 按普攻和武技各自的枪锋判定留下 3 秒枪痕。距离增加 2 格后追加 80% 物理攻击伤害，同一身体冷却 4 秒。 |
| 一夫当关 | 左右闪身时按实际行程画出 3 秒防线。越线者受到 140% 物理攻击伤害，最多顶退 2 格。每人一次，最多 3 人，首领改为额外削韧。冷却 8 秒。 |
| 将星入命 | 点将幡随长枪显示。炼气至化神每个大境界首次亲自持枪击败同境或更强的敌人，记录当时的枪和四件防具外观。点将持续 6 秒，接下来三次普攻的首个生效帧驱动齐刺。每影 60%，同一敌人每轮最多两次。 |
| 天生神力 | 拳套普攻收尾可轰飞 5 格，按实际行程撞伤最多两人。撞击伤害为 80%，被轰飞者最多承受一次。撞墙可以同时触发重手。对首领直接追加 100%，冷却 4 秒。 |
| 天生武胆 | 拳套普攻击中后 0.2 秒内可迎击同一敌人的正面近战。抵消护身上限内的伤害，免受击退，获得一层蓄劲。反震以实际抵消量和 150% 物理攻击中的较小者结算，冷却 6 秒。 |
| 万兽真形 | 随身兽纹和一双兽纹拳套。初通狼形，拳套命中雷角山君外露的雷角、背碑石猿落碑后的背部榫窝、回潮螭退潮时的鳃可分别领悟虎、猿、螭。使用首领本身的弱点判定。 |

两项大道天命只供玩家选择。H → 技能绑定《点将》或《真形拳》，H → 先天查看战影、切换已悟拳形。背包满时可在测灵碑补领兽纹拳套。装备记录、拳形和领取状态随 `FateExtras` 保存；战影只在客户端绘制，服务器按固定阵位独立判定遮挡与命中。施放参数见 `combat/fate_abilities.json`，动作参数见 `fates/martial.json`。四种拳形共用同一技能和冷却。

## 其他天命

0.150.0 上线十项新增或调整的天命。实际入口、概率、冷却和五境数值见[先天天命改版](../innate-fates-rework.md)。

0.123.1新增普通天命“乡野药识”：玩家有效破坏植物后，在正式 `BlockDropsEvent` 原掉落中以2%概率追加1件炼丹材料。草、所有生长阶段作物、花、树苗、水生植物和生长型藤蔓按植物基类识别；树木、仙人掌等由 `herbal_lore_plants` 方块标签补齐，其他模组可追加标签。材料池取 `AlchemyRules` 全部丹方的去重原料，当前14种均等概率，含凝元果和妖兽材料。成熟度、工具和时运不改变这次独立抽取。创造、旁观、自动破坏以及取消的破坏/掉落不产生额外药材。
0.123.2新增蓝色天命“流派悟性”，测灵碑最终确认前从服务器已注册且有功法归属的流派中选择一个；研读与熟练获取各提高40%，选择与熟练小数随玩家保存。详见[流派悟性](../features/school-insight.md)。

0.127.0新增蓝色炼丹奇才、炼器奇才（各3点）及普通土块（1点），分别固定对应开局资质60，以及使制作曲线均值−5、方差×4。三项可同时选择，详见[开局技艺天赋](../features/crafting-opening-talents.md)。定义新增 `npc_eligible`，默认true；这三项设为false，仅进入玩家池。NPC静态池、注册表池及生效入口共同过滤。网络协议75。

可选天命来自服务端同步的注册表。天命、一次性物资、伴生剑和奖励箱的判定进度均由服务器保存。见[修炼技术约束](../contracts/cultivation.md#h-面板与天命)。

四项元素亲和在0.122.1接入普通候选池，具体命中、叠加与冷却规则见[五行亲和](../features/elemental-affinity-fates.md)。

## NPC 出生词条（0.123.3）

所有新生成的命簿人物，以及普通召唤、蛋生 NPC，在确定天骄身份后抽取三个词条。
NPC 独立预算取 `data/yuanxian/fates/npc_rules.json` 的 `point_budget`，默认 9；玩家预算保持原配置。
普通 NPC 在低于上限且可实现的总花费中等概率选择，再从该花费下合法组合中等概率选择；天骄只选择恰好用满预算的组合。
抽取遵守当前定义的 enabled、cost 和灵根门槛，词条不重复。池中缺少可行组合时明确报错，不降低天骄的满额条件。

服务器从当前同步天赋 registry 直接构建纯抽取元数据；离线命簿从实际天赋 JSON 文件发现词条。
新增已启用且满足预算与灵根条件的词条自动参与新 NPC 的抽取，无 NPC 白名单。
命簿将结果存于 Person，死亡记录保留同一结果；化身只通过 WorldSim facade 读取。
普通实体在 `NpcCultivation` schema 2 保存相同记录；命簿 payload 为 16，不提供旧格式迁移。
词条 ID、出生预算和实际花费均保持原值，后续加词条、改预算、灵根成长、刷新和重启不重抽。
`stats info` 的 NPC 输出和 `NpcCultivationView.fates` 提供实际结果。

0.123.4 起，NPC 交谈页与命簿人物详情直接展示三个出生词条及出生时的实际花费/预算。
`FateCardRenderer` 与玩家觉醒选择页共用卡片绘制，`FatePresentation` 共用品级色和视口内完整悬停说明；窄视口由 `NpcFateLayout` 换行并随宿主正文滚动。
显示只读取服务器给出的出生记录和当前同步定义，不按查看者的灵根重新筛选 NPC 词条，也不提供重抽或选择操作。
`NpcDialoguePayload` 和 `WorldSimSnapshot.PersonDetail` 经 `NpcFateSync` 同步至多三个有界 ID 与预算，不下发 `fate_runtime`。
命簿仍先执行原有人物可见性过滤，再构建包含天赋的详情；已故人物展示其保存的出生词条。

`FateService` 按 `LivingEntity` 读取已确认词条，`FateActors` 提供服务器身体、命中许可和灵力适配。
生命、移速、减伤、击退、元素增伤、吸血、战骨、剑势与衍生剑气、火灵灼烧和焰爆使用共享效果入口。
金刚适应共用既有战斗暂态规则；长生道胎复用相同累计数值，只累计实际加载、可行动身体的 tick，成长记录随 NPC 保存。
经脉通达在命簿和实体端使用相同容量运算，扩容不回满。天资聪颖的修炼收益接入后台修炼。

NPC 的 `FateState` 和灵体扩展状态保存在命簿 `fate_runtime`，提交同时验证当前身体 epoch 和旧状态；普通实体自行保存同样的运行状态。
火灵与亲水的持久冷却使用人物身份，换化身不刷新。凤凰共用火种和凝聚运算，NPC 适配器保存凝聚时钟、来源与储备；真实死亡被取消后保持原人物，凝聚失败才进入普通死亡回写。
凝聚期间暂停生活和后台修炼，卸载不补算凝聚进度，重建身体继续剩余时钟。

本轮没有新增 NPC 的闪避、主动施法、服丹或秘籍研读 AI。先天剑心、踏风步和丹药护盾的共享效果入口可接收 NPC，实际触发仍要求相应行为发生。
乡野药识的实际破坏入口仍由玩家触发，NPC 药圃收益和流派悟性的 NPC 流派选择尚未扩展。玩家视觉、NPC 战术与动作手感保持 `not_verified`。

## 玩家选择与保存

- H → 修炼和测灵碑共用 `AwakeningScreen`。灵根和所有启用的天命同时显示，按 1～6 点分列。初次选择、空选和返回修改都在客户端暂存，最终确认时才提交。H → 先天可以重新进入未确认的选择，或查看已确认天命和实际资质加成。
- `CultivationServerConfig` 的 `[innate_fates] point_budget` 默认 8，范围 3～18。每个 ID 只能选一次，不限条数和同组组合。预算变动不撤销已经确认的结果。NPC 出生池独立。
- 服务端由 `SteleAwakeningSessions` 检查玩家状态、维度及会话。测灵碑入口还检查原碑和交互距离。关闭、离开有效范围、传送、退出、死亡、换维度、重置和服务端停止时会话失效。旧会话的关闭请求不会影响新页面。
- `FateSelection.transition` 按同步注册表 `data/yuanxian/yuanxian/innate_fate/*.json` 验证所选 ID、启用状态和总花费。`data/yuanxian/fates/rules.json` 只设置请求间隔。确认前还会检查流派悟性所选流派、薄有家资所选武器。客户端不上传费用或效果。
- `FateState` 只保存已选 ID、确认状态、修订号和战斗计时，通过 `CultivationService` 替换，死亡由 `copyOnDeath` 保留。未找到或停用的词条不再提供运行时效果。服务端在角色快照里同步选择结果、实际预算和资质。
- 炼丹、炼器的开局贡献逐条相加，最后统一限制到 `crafting/opening.json` 的范围。需要指定开局值的奇才仍覆盖对应一项。已初始化的技艺资质不重抽。

## 效果与边界

Health/speed use stable permanent attribute modifiers, composed with realm
modifiers; refresh does not heal and only clamps if a maximum falls. Knockback
and fall reduction use their server events. Direct outgoing bonuses add once
before vanilla mitigation. Low-health damage reduction multiplies at that same
incoming stage; typed resistance still uses its existing post-vanilla stage.
Bypass-invulnerability sources receive no fate damage adjustment.

Environmental fire reduction requires a fire-tagged source without an attacker
or direct entity. Fire affinity grants no fire attack: existing physical/fire
mappings remain as described in [47](47_realm_stats_wilderness.md).

Alchemist recovery triggers after positive nonlethal damage below its threshold.
It stores both remaining healing ticks and a cooldown deadline on the persistent
overworld clock; only online ticks heal, with no offline catch-up. Death cancels
residual healing and preserves the cooldown. Reset is an explicit operator tool,
and even it retains cooldown deadlines. Healing cannot revive a dead player.

Hunter damage/recovery recognizes hostile `Enemy` entities not allied to the
player. Kill recovery runs at accepted-death drops, requires the source player
itself (no pet/summon attribution), and uses CultivationService's bounded power
recovery. It does not reward assistants, neutral creatures or players.

Bright aptitude multiplies cultivation progress gain, not stability, and adds
its study bonus to the existing study bonus basis points. Existing integer
rounding, study gates and atomic profile/manual commit ordering remain intact.

## Purple batch (0.60.1)

`open_meridians` applies a definition-owned bonus to the realm qi cap. The effective
cap is shared by all player spend/recovery/commit paths and the owning H/HUD reads;
raising a cap never fills the extra capacity. A sword-qi cast freezes the actual
post-forging payment and refund fraction at release, then claims at most one
refund on a successful hit. No hit, zero payment, or derived attack grants a refund.

`pill_aegis` enhances only `yangyuan` (Vitality/养元丹) healing, composed once with
pill quality. Successful normal pill consumption grants an independent shield;
failed uses, Huiling and Ningshen pills do not grant it. The shield is applied after
armor/magic/typed resistance and before vanilla absorption. It neither overwrites
nor removes absorption from other sources, never blocks void/admin damage, and
retains its cooldown when it expires, breaks, or the player dies. Existing medicine
cooldowns and damage-interrupted healing still apply. Fully shielded hits do not
lose health and therefore retain the pre-existing no-health-damage healing rule.

`tempered_bones` accumulates actual health lost to direct enemy attacks; environment,
self, allied, reflected, and bonus retaliation damage do not charge it. Hostile mobs,
mobs actively attacking the player, and non-allied PvP opponents are recognized.
Ready resolve adds one base weapon-attribute damage contribution to the next
accepted melee hit, then releases an enemy-only knockback pulse. Vanilla melee and
authored sword/spear melee are supported; sword qi is explicitly excluded. A real
shield/absorption hit consumes ready resolve too, avoiding repeated free bonuses.
The enhanced hit uses one vanilla mitigation pass; its primary-damage proportion
alone can charge the defender's own resolve. Knockback composes with an authored
hit's delayed freeze reaction instead of being overwritten by it.

Both combat states are optional nested fields in the existing immutable `FateState`
codec. Old confirmed IDs keep their choices and gain the new effect definitions;
missing states decode empty. `CultivationService.replaceFates` remains the only
writer. Death discards shield and resolve while retaining cooldown deadlines;
operator reset also preserves cooldowns. Remaining resolve persists across ordinary
logout/restart. Network protocol is 29 for the expanded snapshot/effect contract.
No new selection/root gates, rarity weights, point budgets or exclusivity groups
are added. The two body traits can now be selected together.

Dedicated cloud presets are `fates-purple-build` (106 focused tests at initial
validation plus jar) and `fates-purple-runtime` (mapped confirmation, cast/pill/melee,
private two-client state and lifecycle probes). Runtime accepts `--cases` with
`meridians,pill_aegis,tempered_bones,lifecycle`; each prepares its own trait. Use
[the batch verification record](../testing/2026-10-17-purple-fates.md) for actual
run IDs, commits, failed attempts and owner-acceptance limits.

## Sword Obsession (0.60.2)

`sword_obsession` uses the authored `sword_stack_bonus`, `sword_max_stacks`, and
`sword_timeout_ticks` fields. Registered sword-family ordinary combo hits earn
one stack per move, after an accepted hurt call. All targets in a sweep receive
the same pre-hit stack bonus. At full stacks, an accepted last-move hit emits
one wave, including when that hit earns the final stack; the proc does not consume
stacks. Empty swings do not refresh the timer. Active sword qi and vanilla-mode
attacks do not earn stacks. Changing the exact held stack/slot, death, logout,
dimension, or eligibility clears the streak; restart never restores it. No
persistent attachment or owner snapshot fields were added. Operator `fate status`
adds `sword_stacks` as a read-only diagnostic.

The fate's `derived_skill` references the separately authored combat skill
`sword_obsession_wave`. `DerivedSwordWaves` owns flight and target ledgers separate
from `CombatSessionManager`'s active action. It shares the continuous collision,
wall/unloaded-chunk stopping, allied/PvP filters and single mitigation path.
A derivative consumes neither qi nor extra weapon durability, has no cast refund,
and cannot build sword stacks, trigger outgoing fates/enchantment post-effects,
or charge a defender's Tempered Bones. Defensive reductions still apply normally.
Server safety caps bound instances and target counts. Weapon changes/death/offline
or dimension changes cancel remaining flight.

Protocol 30 adds a derived-skill registry reference and three server-only passive
wave phases. `ClientSwordQi` routes those phases directly to instances keyed by
owner and wave ID; they do not mutate active charge/action revision or pose state.
The existing crescent mesh is reused, with dimensions from the derived skill.
Ordinary `jianqi_jue` data and its charge-scaled range are unchanged.

Focused presets: `sword-fate-build` and `sword-fate-runtime`. The latter uses real
mapped selection, five-move sword combos and active skill input in an isolated
world; see [the validation record](../testing/2026-10-17-sword-obsession.md).

## Advanced batch (0.61.0)

下文记录 0.61.0 当时的规则。0.217.0 起，每门闪身都能空闪，踏风步在成功空闪避开敌击时再追加一次。先天剑心使用统一的完美闪避判定，敌方攻击扫过起步处的判定影也能触发。修士 NPC 已使用相同的闪身和护身入口，详见 [KB42](42_movement_dodge.md)。

`innate_sword_heart` earns an opening only when the server's dodge window really
cancels a positive direct enemy attack inside `heart_window_ticks`. Merely pressing
the dodge key, environmental damage, damage-over-time, retaliation, derived hits,
self/allied damage and bypass sources cannot earn it. The opening and proc cooldown
use persistent overworld deadlines; the short opening is discarded on logout,
login, death, dimension change and reset, while cooldown survives. The next accepted
registered-sword melee hit gets one critical multiplier and launches the configured
piercing wave. A real shield contact consumes it too. Vanilla critical-event receipts
prevent applying the multiplier twice; a sweep spends the opening on its first
accepted target only. Active sword qi cannot spend it. Wave aim is the server yaw
at the empowered hit and uses the existing crescent presentation.

`wind_step` grants one air dodge per server-observed geometric landing and a short
post-dodge speed modifier. Existing ground dodges remain free; only air dodges pay
the selected movement technique's `qi_cost`. Ground and air dodges share the normal
cooldown, with a saved deadline preventing reconnect resets. The default saved air
charge is spent until a real landing is observed. Geometry ignores the network
onGround bit: thin valid edge support counts, side walls do not. An observed
fall-to-ground transition restores the charge immediately; fresh ground initialization
uses two observations. A conservative swept player volume checks collision, loaded
chunks and the world border before any payment or action cancellation. The committed
air step uses a server teleport, preserving vertical velocity/fall distance; it does
not probe with `Entity.move`, which would run fire/portal callbacks mid-transaction.
The instant air step's feel remains a player-acceptance surface. No movement input
packet was expanded and the original ground impulse is retained.

`fire_spirit_body` records each real primary hit's actual health loss, excluding
absorption, overkill and Tempered Bones' added contribution. Authored attacks report
one frozen receipt before enchantment post-effects; vanilla melee/projectiles use
an exact damage-container fallback. Per-hit burn budgets are distributed according
to `fire_burn_ticks` and `fire_burn_interval_ticks`, with the last installment paying
the exact remainder. Repeated direct hits on the same target queue one target-only
burst from weapon attack damage. Hits during cooldown can bank a bounded stack,
but a new real hit is needed after the deadline to trigger again. Cooldowns are
saved per attacker/target UUID pair; temporary burns and stacks stop on departure,
death or target unload. Completed empty ledgers are reclaimed; target/bucket counts
have explicit safety bounds and active cooldowns are never evicted for a new proc.

All fire derivatives use `CombatDamageService.hurtDerived`, which scopes them out
of offensive fates, casts/refunds, precision rewards and defender resolve charging.
The `fire_spirit` damage type has `is_fire` and `no_knockback` tags, passes vanilla
and typed mitigation once, and never uses vanilla ignition as a substitute for
attributed damage. Vanilla fire particles provide presentation; no new art assets
or terrain-changing explosion were introduced.

`FateState` has optional `sword_heart`, `wind_step`, and `fire_spirit` nested codecs.
All immutable writers preserve other states; death/reset discard benefits while
keeping cooldowns. The old constructors and absent-field defaults remain supported.
Protocol 31 covers the expanded synchronized fate state/definitions. Focused presets
are `advanced-fates-build` and `advanced-fates-runtime`; runtime accepts independent
`sword_heart,wind_step,fire_spirit` cases. See [verification and limitations](../testing/2026-10-17-advanced-fates.md).

## 乙木灵体与基础能力（0.85.0）

乙木灵体接入实际主伤害吸血和主动缠根；主动能力复用 H 技能绑定及原有六键，资格来自已确认天命，冷却跨死亡、重登和重启保留。控制、治疗修正、多来源护盾和持续领域可供其他玩法使用，但不会自动启用其他占位天命。数值与接口、生命周期和验收边界见[天命基础能力](../features/fate-foundations.md)。

## 命令和网络

`/yuanxian cultivation fate status` 输出 `FATES` 状态。个人 `confirm` 须通过会话校验。权限等级 2 的管理员可执行 `confirm <玩家> "robust,lightfoot,bright,herbal_lore"`，空选用 `none`。选了流派悟性时在 ID 列表后追加 `school <流派ID>`，选了薄有家资时在末尾加 `weapon <武器ID>`。`reset <玩家>` 清除选择、撤销天命实际加点并使会话失效，原有冷却保留。

协议 138 的 `FateIntentPayload` 仅发送修订号、所选 ID 列表、服务端会话标识、流派 ID 和武器索引。按每项至少 1 点和服务器预算上限，列表解码最多 18 个 ID，每个最长 128 字符。`AwakeningOpenPayload` 携带可选的测灵碑位置和会话标识，`AwakeningClosePayload` 只带会话标识。

定向检查见 `tools/validate_innate_fates.py`、`FateFoundationTest`、`AwakeningLayoutTest` 和 `CraftingOpeningRulesTest`。实机采集工具 `tools/innate_fates_evidence.py` 按渲染控件的注册名读取点击位置，区分管理员准备、实际鼠标操作和服务端结果。详见[修炼入门](29_cultivation_initiation_ritual.md)。

The 0.49.0 H-selection screenshots and runtime report are historical evidence.
They do not validate this revised entry, session lifecycle or awakening layout.
The current README ledger records those surfaces separately. The
[0.49.1 awakening report](../testing/2026-10-15-stele-awakening.md) records the
29-check mapped capture, bilingual layout review, full test/build results,
phase timing, retained failures and jar parity. Owner appearance/usability,
feel and multiplayer remain `not_verified`; the separate inheritance-stele
real-click regression was not observed in this capture.

See also: [cultivation-initiation-ritual](../contracts/cultivation.md#cultivation-initiation-ritual),
[cultivation-state-synchronization](../contracts/cultivation.md#cultivation-state-synchronization),
[cultivation-core-validation](../contracts/tooling.md#cultivation-core-validation).

0.52.2 focused build and owner-PC deployment: [verification record](../testing/2026-10-16-fate-choice-pool.md).

## 金刚灵体与凤凰灵体（0.120.0）

金刚常驻身体加值与分类受击适应、凤凰火种温养/自愈与可受攻击的余烬凝聚已接入。基础倍率只计算境界与根基身体属性；图腾顺序、正常死亡、断线余烬和停机续接见[灵体实现说明](../features/spirit-bodies.md)。运行验证与玩家接受范围须分别核对，不由资源或单元测试自动推定。

长生道胎：寿元上限与整数半点成长见[长生道胎](../features/everlasting-embryo.md)。独立累计附件依赖 copyOnDeath，唯一写入口为 CultivationService；不添加手工 Clone。
