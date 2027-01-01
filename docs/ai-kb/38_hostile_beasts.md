# Hostile Beasts

## 妖兽变招与特殊战场

0.242.0 起，招式可选填 `maneuver`。类型由 `BeastManeuver.Kind` 注册，分接敌、起手前、招内和有效段结束后四个时机。`BeastTactics` 保存下一次须用原式的招式和换位间隔，`BeastRoutes` 检查介质、地形与实走路线。起手前换位结束要重查原招；受阻不补发。收势可以延续到原动画之后，原招仍在原时点开始冷却。删除对应作者输入中的变招即可停用该动作。

野外、传承、亡灵、地域敌人与人形首领分别由 `tools/{wilderness_roster,legacy_encounters,undead_roster}/catalogue.json`、`blueprints/beasts/provincial_enemies/catalogue.json` 和 `blueprints/beasts/human_bosses/roster.json` 导出。手写招式仍由原实体文件维护。附加姿态在 `tools/beastgen/mobility.py`，通过原模型生成器生成。客户端跟随服务器的阶段时间，顿帧时暂停。

雷角山君侧跳不触发撞柱。回潮螭用 `TideBreach` 读取本轮实际铺出的水面，第 12 刻固定浪线并用掉机会，开闸立即停伤；只有实走的头部扫掠可伤人。背碑石猿留在本岸。三名人形首领的招内步法由 `HumanBossFootwork` 执行，发出的剑、莲种和烟幕保持原锚点。伏莲兽、晏登真和烛九阴继续使用自己的战斗脚本。

古迹预备时点归 [encounters.json](../../blueprints/wilderness/dungeons/encounters.json) 和 `DungeonSkills`。镇塔剑灵沿实走路线退回，镇陵尸王和寨主的提前换位不能延后原定招式。秘境、群落、兽潮与宗门比试分别约束活动范围。各场景只接管移动和出招，不改奖励归属。

0.33.0 adds a framework for hostile beasts with their own model, keyframe
clips, AI, and data-driven attack moves, and its first beast,
`yuanxian:demon_wolf` (妖狼). Unlike the simple fox of
[26_custom_entities.md](26_custom_entities.md), nothing is inherited from a
vanilla animal: the beast runs its own attack state machine on `Monster`,
renders through vanilla `ModelPart` and `AnimationDefinition` built from JSON
files, and needs no new dependency (no GeckoLib). The normative rules are in
[hostile-beast-runtime](../contracts/combat-entities.md#hostile-beast-runtime);
the Entity Contract is `genops/contracts/entities/demon_wolf.yaml`.

Since 0.47.0 the wolf has regional natural spawning with a saved birth realm;
`/summon` and `yuanxian:demon_wolf_spawn_egg` retain the unscaled baseline.
The loot table remains empty. See [47_realm_stats_wilderness.md](47_realm_stats_wilderness.md)
for the numerical rules, spawn contract and evidence commands.

## 九尾妖狐

[邀战和攻防](../../README.md#九尾妖狐02650)。灵岳青丘月泽的九尾照壁接入地图首领邀战，要求化神境界，可步行迎战。九尾妖狐使用 `MultipartBossEntity` 的真实部位和化神首领成长。八招与显化登记在妖兽招式表；法相三招独立选敌，不占真身的招式槽。外观和动作由[九尾生成器](../../tools/beastgen/nine_tails/)维护，招式数值取自[战斗参数](../../blueprints/beasts/nine_tailed_fox.json)。运行 `python3 -m tools.beastgen build nine_tailed_fox` 同步，追加 `--check` 逐字节核对。仅调整战斗参数时可运行 `python3 -m tools.beastgen.nine_tails --data-only`。

`FoxRig` 从 `motion.bin` 读取双端共用矩阵和挂点，`FoxPose` 将原稿的 −X 前向转换到世界坐标。服务端在 `FoxCombat`、`FoxGrip`、`FoxOrbs`、`FoxAvatar` 中结算目标、位移和伤害。`FoxFrame` 只向跟踪者同步当前快照；`NineTailedFoxRenderer` 在客户端读取 `skin.bin`，从最近的快照重建姿势、火尾和巨尾光幕。存档沿用妖兽的境界、生命和剩余冷却；缠绕、幻身、法相和离体火焰随战斗中断清除。

## 晏登真与烛九阴

昼夜冰渊的冰盖由 [场地生成器](../../tools/dungeons/arenas/ice.py) 铺设，使用[古迹构件](../../tools/dungeons/components.py)的半透明澄冰。整格澄冰与浮冰有相同的滑度，不会因光照融化。邀战时由 `ArenaScene` 破开沟心，结束时只复原本次实际移除且仍为空的冰块。

[召唤和御空操作](../../README.md#化神首领02400)。[化神首领参数](../../blueprints/beasts/sky_battle.json)给出属性、阶段、路径、锁定点、伤害段和破绽；数值增长仍按 `stats/monster_growth.json` 的三条曲线分别取值。执行 `python3 -m tools.beastgen.sky_battle` 同步数据、图集、表面、动画、语言和刷怪蛋。两套原稿在 `art/entities/yan_dengzhen` 和 `art/entities/zhu_jiuyin`，姿势沿用[空战预览](https://assets.ishiki333hhh.win/previews/final-bosses-20261226/)的骨骼局部角度。

`FinalBossEntity` 复用妖兽时钟和实际伤害回执，保存当前生命、二阶段与各部位耐久。重载不续放上一招。`SkyFlight` 锁定每招的局部坐标和各段预警，`DragonSpine` 按飞过的弧长布置身段。服务器的部位与 `FinalBossRenderer` 共用锚点；冰峰只在本次遭遇中提供遮挡和借力，不落永久方块。

## Where each fact lives

| Fact | File | Owner |
|---|---|---|
| Move timing and tuning, attributes, chase, stagger clip | `data/yuanxian/beast/<name>.json`, listed in `data/yuanxian/beast/index.json` | hand-edited data |
| Beast id, sounds, experience reward | `entity/beast/DemonWolfEntity.java` (a `BeastEntity` subclass) | Java |
| Hitbox, eye height, mob category, tracking range | `entity/ModEntities.java` | Java |
| 骨架、表面、动作和贴图 | `assets/yuanxian/beast/<name>_{model,surface,animations}.json`，`textures/entity/<name>/<name>.png`、`<name>_eyes.png` | 由 `tools/beastgen` 生成；只有声明 `surface_mesh` 的模型读取表面文件 |
| Identity, intent, what is verified | `genops/contracts/entities/<name>.yaml` | contract (names fields, repeats no tuned value) |

All tuned numbers are in the data file. Docs and the contract point at it
rather than copying values.

## Server data (schema 1)

`BeastDataLoader` reads the index and one file per listed entity id from the
mod's own resources, on both sides, when attributes are registered. A missing
file, an unknown or missing field, or a broken invariant throws a
`BeastDataException` naming the file and field and stops startup; there is no
partial result. A datapack cannot override the files and `/reload` does not
re-read them.

Per move: `id`, `animation` (clip name), `total_ticks`, `windup_ticks`,
`turn_lock_tick`, `active_ticks` `[first, last]`, `immune_ticks`
`[first, last]`, `damage_multiplier`, `maximum_targets`, `use_range`
`[min, max]`, `cooldown_ticks`, `weight`, `lunge` (`tick`, `forward_min`,
`forward_max`, `up`), `hit` (`forward` `[near, far]`, `half_width`, `height`
`[low, high]`), `knockback` (`strength`, `lift`). Top level: `attributes`
(seven registered attributes), `chase` (`speed_modifier`, `move_gap_ticks`,
`cancelled_cooldown_ticks`), `stagger.animation`. Ticks are server ticks from 0
at move start. The invariants: `0 <= turn_lock_tick <= windup_ticks <=
active first <= active last < total_ticks`, `immune_ticks` inside the move,
`turn_lock_tick <= lunge.tick <= active last`, `near < far`, `low < high`,
`0 <= min <= max` for the use range, unique move ids across beasts, and clip
names that are neither `idle`/`walk`/`run` nor shared.

## Runtime

`BeastEntity extends Monster implements StaggerResistant`. Goals: float,
`BeastAttackGoal` (chase at `chase.speed_modifier`, start moves), random
stroll, look at player, look around; targets: hurt-by, nearest player in
sight. It does not despawn by distance (`removeWhenFarAway` is false); as a
`Monster` it is removed in Peaceful difficulty.

A move starts when the beast is on the ground, not stunned, sees the target,
and `BeastMoveSelector` finds a candidate: target distance (horizontal,
centre to centre) inside `use_range`, cooldown over, at least
`move_gap_ticks` since the last move ended; candidates are picked by `weight`.
The move then runs in the beast's own AI step, one move tick per step, so a
hit-stop freeze (which skips the entity's tick) pauses it. Phases
(`BeastMovePhase`): `WINDUP` before `windup_ticks`, `RELEASE` up to the first
active tick, `ACTIVE`, `RECOVERY`, `FINISHED`. Each tick it:

1. stops navigation and holds position;
2. before `turn_lock_tick`, turns toward the target (at most 30 degrees per
   tick); at `turn_lock_tick` locks the yaw and the aim point (the target's
   position then, or straight ahead at the middle of `use_range` without a
   target) and holds that yaw to the end;
3. at `lunge.tick`, applies one impulse along the locked yaw: the forward
   speed that brings the beast to rest with the aim point in the middle of the
   hit box's reach under vanilla ground and air drag (`BeastMotion`), clamped
   to `[forward_min, forward_max]`, with `up` as vertical speed;
4. on active ticks, tests the hit box: an oriented box in the locked frame
   from the feet (`BeastGeometry.hitOverlaps`, separating axes), hitting the
   target, any attackable player, or a mob targeting the beast, each once, up
   to `maximum_targets`. Damage is a mob attack of `attack_damage` times
   `damage_multiplier` (armour, shields, and enchantments apply), and the
   move's knockback along the locked yaw replaces vanilla's, scaled by the
   victim's knockback resistance;
5. ends at `total_ticks` and starts the move's cooldown.

`BeastBodyRotationControl` keeps body and head on the beast's yaw while a move
shows. Move state is transient; nothing is saved beyond vanilla `Mob` state.

## Stagger and poise (韧性)

`combat/runtime/StaggerResistant` is the only hook in the combat package; no
file under `combat/**` or `client/combat/**` names a beast.
`CombatReactionService` asks it when a combat hit lands. A target that
resists still takes the damage and the hit-stop freeze but gets no stun and no
knockback impulse. A beast resists while a move runs and its last executed
tick is inside `immune_ticks`; for the same window it carries the transient
knockback-resistance modifier `yuanxian:beast_poise` (+1.0), so vanilla
knockback does not push it out of the move either. Outside the window it is
stunned like any mob: it cancels the move (cooldown
`chase.cancelled_cooldown_ticks`), shows the `stagger` clip, and may start a
move again on the first tick after the stun ends.

## Client

0.116.2 起，模型可声明同 namespace 下的 `surface_mesh` 资源。该资源经
`BeastSurfaceMesh` 严格解析，包含唯一骨骼名和骨骼局部三角形；总量最多 8192 个，
顶点必须有限、UV 必须在 `[0,1]`，拒绝未知骨骼和退化面。
`BeastModel` 用同一骨骼链绘制表面并保留顶点法线、光照、受伤叠色和发光层。
有表面时，模型文件中的盒体只参与绑定边界与步态计算，不再重复绘制；
未声明表面的现有妖物和 NPC 保持原路径。石灵的作者入口与实机检查见
[四组遗迹传承](../features/legacy-encounters.md)。

Synced entity data: the running move (index plus one, 0 for none), a
staggered flag, and the move tick the server last ran. One vanilla
`AnimationState` per clip name (`idle`, each move clip, the stagger clip)
follows them. Clip time counts the entity's own client ticks, so a hit-stop
pauses the clips with the body.

While a move shows, the body follows the server's path tick by tick:
`BeastEntity.lerpTo` applies each position packet in one step instead of
vanilla's three. With vanilla smoothing the drawn body trailed the server by
about two ticks of travel and the pounce's landing pose hung about 0.6 blocks
in the air (seen in game; the before stills are in
`out/preview/demon_wolf/ingame_lerp_before/`). The move clip trails the newest
synced move tick by `MOVE_CLIP_DELAY_TICKS` (2), so it shows the tick whose
position is being drawn, and is re-anchored once it drifts
`CLIP_RESYNC_TICKS` (2) from that (a hit-stop the client did not see, a late
packet). Under `/tick freeze` a pending position step is finished and the clip
shows the server's move tick exactly, so a stepped still is the pose of that
tick. The accepted cost: uneven packet arrival shows as per-tick judder during
a move; outside moves (walking, chasing) vanilla smoothing applies. No unit
test covers this path (it needs a client level); the in-game stills and the
slowed videos are its evidence. Keep the one-step lerp and the clip delay
together: changing one alone puts the pose and the drawn position out of step.

Clips are presentation only; their keys sit on the server ticks because the
generator reads them from the data file, and each move clip's length must be
`total_ticks / 20` (checked when the renderer loads and by the validator).

`BeastRenderer` serves any beast: from the id `ns:name` it reads the four
files, checks the clips against the model and the server data
(`BeastAnimationFile.check`), and draws the glow layer with
`RenderType.eyes`. The layer definition reads the model file through the
resource manager and renderers are rebuilt on every resource reload, so `F3+T`
is meant to pick up regenerated files. `BeastModel` resets the pose, turns the
model's `look.bone`, plays every started state, and drives `walk` (not
aggressive) or `run` (aggressive) through `animateWalk` unless a move or the
stagger shows; `BeastGait` derives the walk and run rates that keep planted
feet from sliding. `YuanxianClient` (client dist only) registers the renderer
and the layer; no file under `entity/**` imports client code.

## Art generator

`tools/beastgen` 负责外形和动作。四足兽在 [wild_forms](../../tools/beastgen/wild_forms/__init__.py) 下分物种绘制近远景表面，骨架和动作保留在各自原有的定义里。生成表面需要 NumPy，预览另需 Pillow。生成文件不手改，见 [生成器说明](../../tools/beastgen/README.md)。

```bash
python3 -m tools.beastgen build demon_wolf
python3 -m tools.beastgen build demon_wolf --check    # fail when they differ (a release-gate step)
python3 -m tools.beastgen preview demon_wolf          # out/preview/demon_wolf/
```

Move clips read their key ticks from the data file at build time, so a retune
of the ticks or of `lunge.up` needs a rebuild and nothing else. For a lunge
that leaves the ground, `quadruped.py` ports the server's `BeastMotion`
(`lunge_flight`, `move_flight`) and keys the landing pose on the touch-down
tick it computes from the data. Clips carry posture only: the server's lunge
moves the entity, so a clip adds no height or forward travel of its own. The
previews move the beast along the server's path, and a move with a jump also
gets `clip_<move>_arc.png` and `clip_<move>_landing.png`.

## Debug commands and capture

`/yuanxian beast` (permission 2): `move <targets> <move_id>` starts a move on
the next AI step, ignoring range, cooldown, and gap; `status <targets>` prints
the move state (move, tick, phase, resisting, aim, cooldowns, target
distance); `debug on|off` logs move starts, ends, staggers, hits given, and
hits taken as `BEAST_DEBUG` lines in the server log. With `/tick freeze` and
`/tick step` they give single-tick stills.

`python3 -m tools.combat_capture beast` collects headless in-game evidence
into `out/preview/<name>/ingame/`, in six parts (`--parts` re-runs a subset;
details in `tools/combat_capture/README.md`):

| Part | What it records |
|---|---|
| `idle` | stills from four sides and a scale still beside the player |
| `moves` | exact-tick stills of every move (start, aim lock, lunge, first and last active, mid recovery); for a lunge that leaves the ground also the first grounded tick and two ticks later |
| `locomotion` | walk and run videos |
| `fight` | a 60 s fight (survival player, Qingfeng sword, no armour or effects, natural regeneration off, deaths by scoreboard) with the `BEAST_DEBUG` log and a per-beast table: moves started, completed, and cancelled; hits and damage on the player; player hits inside and outside immune windows and the staggers they caused; ticks from first in range to the first landed hit |
| `dodge` | slowed trials: standing still against strafing for the close-range move, and one early swing against every move |
| `slowmo` | every move at a slowed tick rate, with the server's move tick, ground flag, and position polled against video time |

It is developer evidence, never an owner verdict.

## Adding a second beast

1. A `BeastEntity` subclass in `entity/beast/` returning its id from
   `beastId()` (sounds and experience as needed).
2. Its data file `data/yuanxian/beast/<name>.json` and its id in
   `index.json`.
3. Registration: `EntityType` in `ModEntities`, attributes from
   `BeastEntity.createAttributes(...)` in `ModEntityEvents`, a spawn egg in
   `ModItems` with its item model, `entity.` and `item.` names in both
   languages, a loot table, and `BeastRenderer.register` plus
   `registerLayer` in `YuanxianClient`.
4. `tools/beastgen/defs/<name>.py` plus its name in `build.DEFINITIONS`, then
   `python3 -m tools.beastgen build <name>`, and a `beastgen_check("<name>")`
   step in `tools/release_gate.py`.
5. `genops/contracts/entities/<name>.yaml` in the wolf contract's shape.
6. `python3 tools/validate_custom_entities.py`, which picks up every indexed
   beast.

Natural spawning is not part of the framework yet; the validator rejects a
beast contract that asks for it until both are extended.

## Validation

```bash
python3 tools/validate_custom_entities.py
python3 -m tools.beastgen build demon_wolf --check
/usr/bin/python3 -m unittest tools.tests.test_validate_custom_entities tools.tests.test_beastgen tools.tests.test_beast_capture
./gradlew test    # BeastDataLoaderTest, BeastMoveLogicTest, BeastGeometryTest, BeastMotionTest, BeastAssetFilesTest, CombatReactionEligibilityTest
./gradlew build
```

The validator checks, for every beast in the index: the data invariants above;
the model (bones parents first, look bone, UVs inside the texture) and clips
(channels on real bones, `idle`/`walk`/`run` looping, the stagger and every
move clip present, not looping, and `total_ticks / 20` long); texture and
glow sizes equal the model's atlas and the glow layer is partly transparent;
the generator definition exists; names in both languages; spawn-egg model and
colours; loot table; Java registration against the contract (size, eye
height, tracking range, category); renderer registration in the client class;
no client import under `entity/**`; no beast name in the combat packages; and
no spawn placement, biome modifier, or spawn biome tag.

## Verified and not verified

Automated checks and headless capture are implementation evidence. With the
shipped data the bite resists stagger from its first tick through its last
active tick, so its recovery is the punish window; the pounce can be
interrupted early in its wind-up and resists from mid wind-up through its last
active tick. The headless 60 s fight (`out/preview/demon_wolf/ingame/`,
developer evidence) showed:

- player hits inside an immune window: 35, staggers 0; outside: 36, staggers
  20, of which 17 cancelled a move (bites were cancelled in recovery);
- a player who stands still and trades is hit by the pounce and two bites per
  wolf before killing it, about 14 of 20 health on Normal, no deaths;
- in the dodge trial, strafing during the bite wind-up, from move tick 0 or
  from the turn lock, avoided the bite;
- the pounce's measured landing tick and apex agree with the generator's
  flight model; the `moves` landing stills and the `slowmo` video show the
  landing with the one-step lerp (the hanging pose before it is kept in
  `out/preview/demon_wolf/ingame_lerp_before/`).

Stepping away from a pounce after its lock was not measured. Nothing about the
wolf has been observed by the owner on a physical client: its look, how the
fight feels, sound (the build host has no audio device), `F3+T` reload of the
model files, and multiplayer sync are `not_verified`. The README ledger "Demon
Wolf (0.33.0)" records each surface. Offline previews are in
`out/preview/demon_wolf/`.

## See Also

- Runtime spec: [`hostile-beast-runtime`](../contracts/combat-entities.md#hostile-beast-runtime)
- Custom entities and the fox route: [26_custom_entities.md](26_custom_entities.md), [`custom-entity-runtime`](../contracts/combat-entities.md#custom-entity-runtime)
- Humanoid NPCs, which share the model and animation schemas and add the model's optional `scale`: [39_humanoid_npcs.md](39_humanoid_npcs.md), [`humanoid-npc-runtime`](../contracts/combat-entities.md#humanoid-npc-runtime)
- Combat reactions and capture: [34_combat_data_and_capture.md](34_combat_data_and_capture.md), [`combat-style-data`](../contracts/combat-entities.md#combat-style-data), [`combat-capture-tooling`](../contracts/tooling.md#combat-capture-tooling)
- Knowledge-base index: [INDEX.md](INDEX.md)
