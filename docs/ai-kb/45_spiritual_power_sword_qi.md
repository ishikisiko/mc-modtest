# 灵力与剑气诀

The first active-technique runtime connects a bounded spiritual-power pool to
one learned sword-family skill. Melee and movement dodge remain free. The
broader ranged-combat brief is background; this slice does not implement its
bleed, additional skills, spell projectiles, or flying-sword control.

## Sources of truth

| Fact | Owner |
|---|---|
| Stage capacity | `data/yuanxian/yuanxian/realm/*.json`, stage `spiritual_power_cap` |
| Recovery schedule and factors | `data/yuanxian/qi/rules.json` |
| Technique, learning requirements, base cost | `tools/technique_catalogue/catalogue.json`, generated `technique/jianqi_jue.json` |
| Charge, travel, geometry, damage and feedback | `data/yuanxian/combat/skill/jianqi_jue.json`, indexed by `combat/index.json` |
| Starter scripture availability | `world_sim/rules.json` `player.scripture_hall.public_techniques`, consumed by the existing scripture offering rules |
| Persistent balance | Existing profile v4 `currentSpiritualPower`; mutations only through `CultivationService` |

The new technique uses the existing grade/category manual item and its
technique component. It creates no item per technique. It is public, grade one,
has no elemental prerequisite, and requires Qi Refining I for normal study.
The generated catalogue now has 132 techniques; Basic Breathing remains the
separate hand-written registry entry. Other active techniques and body effects
remain data without an executable runtime.

## Power lifecycle

`cultivation/qi/SpiritualPower`, `QiRules`, `QiRegeneration` and
`SpiritualPowerRuntime` separate pure arithmetic from server lifecycle work.
Spending is atomic; insufficient or invalid costs leave the profile unchanged.
Recovery uses the running core-technique factor, accumulates fractional gain,
and discards gain at capacity rather than banking it. The meditation multiplier
applies only during actual meditation, not study, preparation or advancement.
The legacy reserve and cultivation gain remain separate.

A successful spend delays the next recovery; a rejected spend does not.
Login, respawn and dimension changes restart the full recovery delay. Logout
and death clear transient clocks. There is no offline gain or free refill.
Legacy values above the stage cap and stage reductions are clamped through the
service; explicit out-of-cap administration is rejected. The profile codec is
unchanged. Invalid startup power rules fail loading; invalid reloads retain the
last valid rules, and valid reloads clamp and restart the delay.

`QiBarLayer` reads only the existing profile snapshot and synchronized realm
registry. Since 0.46.2 it shows a jade seal, current/capacity and power bar in
the upper-left corner in cultivation combat mode or briefly after a balance
change, with a gold charge indicator and refusal flash.
`QiBarLayout` contains the separately tested screen arithmetic.

## 剑气诀的施放与独立飞行

[技能配置](../../src/main/resources/data/yuanxian/combat/skill/jianqi_jue.json)决定蓄力、弹道、倍率、命中人数和动作；功法定义给出基础耗灵，熟练度和升炼按既有成长规则修正。入门时按住右键或已绑定的技能键，20 刻蓄满后自动出剑，也可提前松手。入门基础射程为 30 格，蓄满后为 45 格；全宽从 6 格增至 9 格，全高从 1.3 格增至 1.95 格，最多命中 6 个目标。伤害倍率从 0.9 增至 1.35，按出剑时的攻击面板和本次招式加成结算。中间档按服务器蓄力字节插值。

服务器只接受蓄力、释放、取消或绑定槽位意图。蓄力期间禁止疾跑，移速是正常步行的 40%，仍可转向和闪避取消。松手、自动释放、取消、中断或支付失败均解除本招减速，药水和道路效果独立保留。打开界面或失焦时客户端发送取消意图，右键要松开再按才能重新起手。普通经书和 NPC 交互仍走各自入口。

- 人物挥剑占用 5 刻，期间可以正常走动；挥完即可接其他动作。个人冷却从释放起按「剩余出剑准备 + 按本次射程和速度算出的飞行刻数 + 10 刻」计时。入门瞬发 30 刻、蓄满 35 刻。提前撞墙不刷新。
- `CombatSkillActions.tickWaves` 独立推进已付费的剑气。蓄力时最多预播 3 刻动作，出剑后再等 2 至 5 刻开始飞行，每刻前进 2 格，末段截到剩余射程。释放时冻结实际朝向，不自动抬高；准星下压 5° 时，离平地 1.2 格发出的剑气约在水平方向 13.72 格处触地。
- 弹道携带本次出剑的武器、攻击属性、命中记录和心法结算标记。出剑后换手、受击或接普攻不会收回已发出的剑气。普通命中只给原剑计一次耐久，熟练度和回灵分别按本次施放领取一次。死亡、断线、换维度和退出战斗模式清理弹道。
- `CombatWaveResolver` 按中心线段寻找最早的方块碰撞面。对实体仍用原宽高和整段扫掠，按接触时间和实体编号排序，墙与目标同时接触时墙优先。侧面掩体不会截停弹道，宽度内的敌人仍可能被扫中。天命剑气、逐条导引弹道、掐诀飞弹与圆满追加波使用相同规则，具体见[招式清单](../features/block-relief-and-qol-plan.md#剑气基础法术和圆满派生)。
- `RELEASED` 提供起点，`WAVE` 提供服务器的实际推进位置。客户端只在相邻位置间插值。挥剑结束清除动作记录，飞行画面仍按后续位置更新；`reaction_move` 单独决定受击反应。表现参数在 `assets/yuanxian/combat/sword_qi_wave.json`。

## Commands and evidence

All four cultivation/xiulian and qi/lingli route combinations are equivalent:

```mcfunction
/yuanxian cultivation qi [target]
/yuanxian cultivation qi set <target> <amount>
/yuanxian cultivation qi fill <target>
/yuanxian xiulian lingli shezhi <target> <amount>
/yuanxian xiulian lingli buman <target>
/yuanxian cultivation manual @s yuanxian:jianqi_jue
```

The manual command is an administrator fixture. Normal play borrows the public
manual from the sect scripture shelf, studies it to completion, equips a
sword-family weapon, enters cultivation combat mode, then holds and releases
use (default right mouse). Holding to full charge releases automatically.
Grade-one study now takes about 10 seconds including preparation at default
affinity and 20 TPS; see [Study numbers](41_technique_system.md#study-numbers).

```bash
python3 -m tools.combat_capture sword-qi --journey --language en_us --out out/preview/sword_qi_journey
python3 -m tools.combat_capture sword-qi --hud --language en_us --out out/preview/sword_qi
python3 -m tools.combat_capture sword-qi --hud --reuse-world --language zh_cn --out out/preview/sword_qi_zh
```

This capture uses real mapped mouse input, RCON fixtures/readback, server
`SWORD_QI` logs and MP4 recordings, without DevBridge. Its manifest distinguishes
admin-prepared boundary trials from the acquisition loop. `--journey` uses
real dialogue, borrowing and study after preparing an eligible prospect,
without admin join, manual grant or learn commands. Run it before boundary
fixtures. `--hud` captures idle/charge at three window sizes; session language
defaults to `en_us`, with explicit `--language zh_cn`. `--reuse-world` preserves
only the isolated capture world between sessions, enabling restart checks,
and fails early when it is absent. Capture and stage-1 preparation share
`run-acceptance`: clean stage-1 must run before the save/restart sequence.
Its default cleanup removes the whole profile, including the capture world;
`--no-clean` preserves state but does not prove a clean startup baseline. A pose probe
or server-ready line is not evidence of a successful cast.

The persistent [test-environment and timing report](../testing/2026-10-14-spiritual-power.md)
summarizes measurements, failures, reruns and memory-sampling limits.
The run's measured command ledger is `reports/qi-sword-wave-tests/timings.jsonl`.
It records UTC boundaries, command, wall time, status, cache context, CPU time
and peak RSS where measurable, keeping failures and reruns. Session and trial
manifests separately retain readiness and action durations. RSS scope and warm
caches must accompany any machine comparison; the measurements are observations
of this host, not a hardware capacity guarantee.

Observed developer evidence includes the acquired-skill loop, 11 boundary
trials, final menu cancellation, exact-zero melee/dodge, 12 bilingual HUD PNGs,
resource reload, two-client release/wave presentation and same-world restart.
The restart uses a separate labelled admin lifecycle fixture because clean
acceptance preparation deleted the original capture world; it is not a
continuous restart of the natural-acquisition journey. See the timing report
for that failed attempt, rerun and the distinction between command and phase
times. Observer charge-particle clarity remains unverified because target
cleanup particles contaminated the image.

The README acceptance ledger is the user-facing result. Owner look, sound,
feel, FPS and unobserved multiplayer/lifecycle behavior remain `not_verified`.
The older developer observations above describe 0.46.0. The 0.46.2 furnishing,
HUD and crescent polish requires a separate owner review; building the jar
does not establish their in-game appearance. No game is launched as part of
the owner's build-only request.

## See also

- [41_technique_system.md](41_technique_system.md), [42_movement_dodge.md](42_movement_dodge.md), [43_player_sect_entry.md](43_player_sect_entry.md), [34_combat_data_and_capture.md](34_combat_data_and_capture.md)
- [spiritual-power-pool](../contracts/cultivation.md#spiritual-power-pool), [sword-qi-technique](../contracts/cultivation.md#sword-qi-technique), [cultivation-player-profile](../contracts/cultivation.md#cultivation-player-profile), [combat-capture-tooling](../contracts/tooling.md#combat-capture-tooling), [validation](../contracts/tooling.md#validation)
- [INDEX.md](INDEX.md)

Area-fix developer evidence: [0.56.0-fix1 record](../testing/2026-10-16-sword-qi-area.md).

Horizontal thin-blade follow-up: [0.56.0-fix2 evidence](../testing/2026-10-16-sword-qi-horizontal-blade.md).

## Charging stance (0.56.0-fix3)

Optional `charge_pose_ticks` selects the preparation prefix of the skill's feedback
animation; it defaults to zero for old skill files. Sword qi uses the horizontal
cut's left-waist coil at tick 3, before the first-person strike begins at 3.3.
Since 0.56.0-fix4 the grip sits at waist height and the blade points nearly
horizontally backward. First person keeps the hilt low-left within view; the
blade tip is behind the camera. This is the shared horizontal-cut preparation,
so ordinary combo move 2 also uses the new coil.
Accepted CHARGING drives the first-person shared item/arm sampler and the remote
PAL layer through that prefix and holds it. No probe or separate client hit authority
is used. The partial tick is pinned when PAL reaches the held key.

On release, the existing charge byte reconstructs the completed prefix. With a
positive charge pose, charge duration is bounded to 255 ticks so integer server
charge ages reconstruct exactly. `CombatSkillSession.waveActive` uses `release_ticks - completed_prefix`. The animation/trail
starts at that prefix, so total visual contact remains at tick 5, with two ticks
remaining after a fully prepared coil. Quick taps use their partial preparation.
GUI/weapon/damage cancellation and lifecycle removal clear the held pose; the local
hand captures its last displayed pose for the normal blend-out. No pose data enters
server damage, cost or target selection.

`--preset sword-qi-charge` checks timing arithmetic, schema compatibility, client
animation/input regressions, then mapped casts/cancellations and a second client's
normal-speed charging/release observation. Actual evidence is recorded separately.

Charging stance evidence: [0.56.0-fix3](../testing/2026-10-16-sword-qi-charge-stance.md).

Waist-draw visual and parity evidence: [0.56.0-fix4](../testing/2026-10-16-sword-qi-waist-charge.md).

Charged travel range evidence: [0.56.0-fix5](../testing/2026-10-16-sword-qi-range.md).
