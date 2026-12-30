# Player Sect Entry (拜入宗门)

## 拜师、传承与托付（0.259.0）

玩家入口见[游戏手册](../../guidebook/getting_started/world_and_sects.md#拜师与传法)。`SectDialogue` 的拜师选项也转到 `NpcDialogue` 的师承页。确认时服务器验证化身、一次性会话和已发出的按钮，再查身份与传承方向。外门能查名册，内门和长老可拜本宗在宗的长老或掌门。每人同时只有一位师父。

- `data/yuanxian/world_sim/mentorship.json` 定义门谱、卷序、资助和托付的数值。`MentorSchools` 按同脉来源安排授课，在开档、补任及突破时更新 `Person.teachings`。另行求得的典籍限于允许兼授且已经学会的卷目。
- `WorldSim.mentorship()` 管理 `PlayerMember.mentorship`。`MentorState` 保存主修、领物月份、一次性破境资助、抄本、荐书、先师遗泽、托付和答谢。离师保留已发抄本，补领使旧序号失效。荐书只指向同脉下一卷。按日结比较归山、传授内容、托付及续学人选的变化，通知在线弟子。
- `MentorDuties` 和 `MentorTasks` 分别处理命簿条件与当面交付；两名弟子可以接下同一需求，后交者须重新核对伤情、目标、缺书或备药记录。疗伤同时更新近场化身与命簿，每次新伤有独立事件号。行迹页撤单只接受本人这一次接单的序号。
- `MentorLibrary` 负责卷目、学卷条件和抄本寄存。`MentorCopies` 按玩家、卷目、序号核对秘籍、丹方、器谱和符式。护身符式沿用制符案，开工时按制作者的所学确定本批运功次数。
- 资质授业和听讲期间的处理见[资质点数](../features/aptitude-points.md#师父授业)。`MentorTrial` 核对比试院、双方境界和时间，`ClientMentorTrial` 用独立投影演示，临时接管首个技能键的一次按下。退出时移除试招会话，实战的境界、功法栏和冷却保持原样。

## 宗门内饰

十八套宗门的房间摆位、家具盒体、织毯和形制配色归 `blueprints/sects/furnishings/`。施工和通路使用同一批成品方块。经架、琳琅柜、原有床铺、熔炉及工作台仍由原设施清单定位。陈设只随建筑施工，已生成的区块不会自动补放。导出、坐标和检查方法见[宗门蓝图说明](../../tools/sect_blueprints/README.md#宗门内饰)。

## 宗门建筑照明与自然刷怪

十八套宗门按[实装蓝图说明](../../tools/sect_blueprints/README.md)导出宫灯、木构和漆木梁顶。经架与琳琅柜所在房间单独布灯。照月湖心分宗的半沉静室可按本地坐标 `(102,43,164)` 找到经架旁的台灯。服务端 `TownMonsterSpawns` 拦截宗门院内的怪物出生，涵盖自然补刷、区块生成、巡逻队、援军和骑乘组合，不读取邻区块。院界外照常刷怪，没有额外的空白带，走进山门的怪物也不会被清除。

`SectRoutes.contains` 用建筑、比试院和弟子路线的凸包判定院界。通常在山门站位往外两格处截断。比试院建在山门前时，院界延伸到比试院外侧的步行区域，通往官道的接口仍在界外。弟子的庭院停留点按同一条边界筛选。纵向从最低一处通道下方十二格算起，更深的天然洞穴仍会刷怪。越过院界的建筑继续由 `WorldPlan.onSectBuilding` 按脚下的建筑分段判断。

## 宗门道路与弟子走动（0.234.0）

十八套布局按[宗门道路说明](../../tools/sect_blueprints/README.md#宗门道路与弟子路线)铺设。云阙主宗可沿两段山阶登殿，照月连岛分宗可步行过桥，原有升降台和泊位保留。`tools/sect_blueprints/routines.py` 按成品方块从山门寻路，把去处和逐格路线写进 `data/yuanxian/sect_routes/<布局>.json`。去处分比试院、经架、琳琅柜、住处、丹房和庭院。没有床或熔炉的布局不生成相应停留点。弟子活动路线独立于蓝图摘要，道路方块和比试院进院路线随形制一起导出。

`SectRoutineGoal` 负责走路。弟子每次停留约 35 到 90 秒，期间在附近踱步，随后按时辰挑下一处：白天多去比试院、经架和丹房，夜里多回住处。只挑正在运算的区块，靠近玩家的去处更容易选中。比试期间旁人不上台。执事在山门附近七格内巡走，玩家走到六格内就回到岗位。走进停止运算区块的化身会被撤回，下一轮在玩家附近重新出现。

0.253.1 起按外观宽度留站位。道袍宽约 1.4 格，斗笠宽约 1.6 格，碰撞箱只有 0.6 格，原版推挤分不开外观。规则集中在 `NpcSpacing`：

- 弟子离去处还有三格就算到达，随后在附近另找空位。两个落脚点至少隔一格，别人正要去站的格子也算占用，由 `NpcEntity.headedFor` 记录，只在内存里。
- 去处的抽签权重除以「已在那里和正要过去的人数加一」。歇着时与人相距不足 1.4 格，编号较大的一方提前挪开；周围没有空位就提早换地方。执事和正在交谈的人不挪。
- `NpcLifeNavigation` 寻路时给别人站着和即将经过的格子加代价，窄处仍可通过。途中每 5 刻看一次前面四个节点：同向就放慢跟随，有人站着就绕开，迎面相遇由编号较大的一方绕行，两次绕行至少隔 40 刻。店家在岗位旁踱步时不绕行，以免离岗。战斗走位不受影响。

## 玩家入门境界（0.162.1）

命簿用 `player.admission.minimum_by_tier` 检查玩家申请入门时的境界。守山执事的境界不足提示读取同一项配置。各档门槛与操作见[宗门分级说明](../features/sect-tiers-and-stipends.md#玩家拜入境界)。

## 三档修仙大陆的开档宗门（0.157.0）

- 三档新档的 20 座开档宗门共用 `OpeningSectPlanner` 产出的名次、山门与蓝图。六个建筑系列各有三级，至少两组按主宗、总舵、分宗关联。命簿保存直接上级和传承来源，借阅、授业、晋升与继任均以主宗的传承为准。
- `config/yuanxian-founding-sites.toml` 中的 `founding_sites.branch`、`founding_sites.headquarters` 和 `founding_sites.main` 各接受 `region` 与 `style`。州的等级和系列 ID 会在新世界选址时校验，已有存档读取自己的冻结选择。
- 三处创宗位在 `SectSite` 标为 `foundingOnly`。它们进入结构避让和独立的接路检查。地形塑形、山门施工、道路铺设和命簿开档均使用开档名单。规划大陆按 `world_sim/rules.json` 的每宗人数和每州散修数计算人口规模，固定店员另计。

当前0.125.0的宗务浮动奖励、贡献消费、六套琳琅阁与江湖任务见[宗门贡献与江湖声望](../features/sect-merit-jianghu-reputation.md)。命簿格式17、网络协议72；贡献与声望由原玩家记录保存，奖励在接取时冻结，实际库存提交成功后才结算。

当前0.123.0的等级、月供奉和长老考核见[宗门分级说明](../features/sect-tiers-and-stipends.md)。分宗、总舵、主宗分别使用不同任职境界；分宗玩家长老晋升额外要求真实战斗考核，年度复核不能跳过。供奉余额与月份、考核目标同属命簿格式15，客户端协议67。下面按版本记载的0.41–0.44流程保留历史语境。


## 宗门蓝图与支路的历史记录（0.111.0）

- `blueprints/sects/catalog.json` 是六套布局与共用选址规则的入口；三类骨架各有紧凑和较大规模。正式导出由 `tools/sect_blueprints/runtime.py` 负责，同源预览由 `gallery.py` 负责。
- 六套建筑形制由 `architecture_profiles.json` 决定体量、屋顶、层数与材料，经原有注册屋顶及室内 pass 生成。松崖、双岸采用连续折岭与坡脚，其余四套布局和地形保持原方案。正式导出同时检查床头尾、室内设施操作位置和各楼层的免跳跃通路。
- 每个 `SectSite` 冻结 `blueprintId` 和摘要，`SectPlanningRules.Layout` 保留实际尺寸、高度场、施工权重及山门出口。每地区八块预留地轮换覆盖六套布局，命簿仍只占用合法空地块。
- `SectTerrain` 同时供世界高度和分区施工消费；权重为零的区域保留自然地表与植被。结构避让仍使用完整用地加缓冲，不能把自然留白当作可重叠用地。NBT 只保存显式建筑、路径、设施和植被，地形场负责连续填实及表土。
- `SectRoadPlanner` 为全部预留地接三格支路，只开放山门外侧的有限入口走廊；其他方向和宗门内部保持禁止。支路与官道共享 `RoadNetworkGeometry` 的通行面锁高、土方限制与路口合并。任一预留地没有合法支路时拒绝整个道路布局，不返回部分成功的网络。
- `PlannedSectPlacement` 在 FEATURES 阶段只写当前区块，并保留同区块前一阶段已经生成的外部道路；发现道路进入宗门内部则报错。不会改动 FULL 区块。
- `SectCourtyard`、经架绑定、化身范围和送信范围读取实际布局；舆图继续按冻结山门定位并走现有确认传送。
- 本次验收边界：离线几何、资源和编译；没有启动 Minecraft，原生表现及玩家体验待用户检查。使用新修仙世界，不迁移历史布局。


0.41.0, slice 1 of player sect entry: the player gets a record in the world
ledger (命簿), joins a sect through its gate steward (守山执事) in a
server-authoritative dialogue, leaves it, rises by a yearly review, and
becomes a rogue when the sect is destroyed. Unbuilt gates near a player are
built in frames (P4-lite). 0.42.0, slice 2, adds the scripture hall (藏经阁):
shelves in the compound's pavilions lending the sect's manuals by rank
("Scripture hall" below). 0.43.0, slice 3, adds sect tasks for contribution
and apprenticeship with a master's guidance ("Sect tasks and
apprenticeship" below). 0.44.0, slice 4, the last, adds news of the
player's sect, hostile gates, and admin war and destruction ("World
response"), and assesses real P4 ("Real P4 (worldgen placement)
assessment"). The design is `docs/player-sect-entry-brief.md`
(slices 2 to 4: scripture hall, contribution and tasks, masters, the world's
response); the package breakdown with the defaults the owner may overturn is
`docs/sect-entry-slice1-tasks.md`. There is no standalone world-simulation
capability spec; this note, [40_world_sim.md](40_world_sim.md), and the code
are the reference. The compound furnishing lifecycle is covered in
[sect-compound-realization](../contracts/world.md#sect-compound-realization).

A player is never a ledger `Person`. The engine settles persons every day
(cultivation, travel, death, succession); a player must not be moved by it.
Players are kept apart, are not in `SimContext.members()` or `membersAt`, and
never count toward a sect's people, resources, prestige, recruitment, or
avatar selection.

## Where each fact lives

| Fact | Source of truth |
|---|---|
| Thresholds, standings, promotion bars, steward range, realize radius and clips per tick | `player` section of `data/yuanxian/world_sim/rules.json`, loaded as `sim/data/Rules.Player` |
| The record | `sim/model/PlayerMember`, in `WorldState.playerMembers`; saved by `sim/model/StateCodec` (`player_members`) |
| Admission order, join, leave, admin rank, yearly review, sect dissolved | `sim/engine/PlayerAffairs` |
| Facade (the only mutation path) | `sim/WorldSim`: `playerMember`, `playerMembers`, `stewardOf`, `admission`, `joinSect`, `leaveSect`, `promotePlayer`, `updatePlayerQualification` |
| Refusal reasons | `sim/Admission`; dialogue-only reasons `inactive`, `not_member` in `SectDialogueKeys` |
| Qualification from the cultivation profile, chat lines, `SECT_ENTRY` | `sim/runtime/player/WorldSimPlayers` |
| Server dialogue checks and pages | `sim/runtime/player/SectDialogue` |
| Scenes and options (pure) | `sim/runtime/player/SectDialogueScenes` |
| Dialogue text keys, variant and param counts | `sim/runtime/player/SectDialogueKeys`, both language files |
| Payloads | `sim/runtime/net/SectDialoguePayload`, `SectIntentPayload`, registered in `WorldSimPayloads.register` |
| Client screen | `client/sim/SectDialogueScreen`, `client/sim/ClientSectDialogue` |
| Steward selection, cell, name tag, roles on avatars | `sim/runtime/avatar/AvatarPlanner`, `WorldSimAvatars`; `NpcEntity.DATA_LEDGER_ROLE` |
| My-sect card and bearings | `sim/runtime/net/WorldSimSnapshot` (`MySect`, `SectSummary.bearing`), `WorldSimSnapshots`, `client/cultivation/panel/WorldPage` |
| Commands | `sim/runtime/WorldSimCommands` (`sect <id> join|leave <player>`, `player <player>`), `sim/runtime/avatar/GateRealizerCommands` (`gates`) |
| 宗门生成与归属 | `worldplan/WorldPlan`、`runtime/PlannedSectPlacement`、`sim/runtime/avatar/GateRealizer` |
| Headless evidence | `tools/world_sim_entry_evidence.py` |

Docs point at `rules.json` rather than copying its numbers.

## Ledger

**Record.** `PlayerMember`, keyed by the player's UUID string:
`playerId`, `playerName` (last known, for chronicle text), `sectId` (-1 when
in none), `rank` (`outer`, `inner`, `elder`), `joinedDay`, `masterId` (-1;
set by apprenticeship since 0.43.0), `contribution` (earned by sect tasks since 0.43.0),
`borrowed` (technique ids borrowed from the scripture hall, 0.42.0), `standings` (交情: sect id →
-100..100), `leftSectId` and `leftDay` (the last sect left), and a
qualification snapshot `realmId` (player realm registry path: `mortal`,
`qi_refining`, `foundation_establishment`, ...), `stageIndex` (0-based within
the realm), `awakened`, `rootPeakBp` (the highest single-element affinity;
the five always sum to 10000, so a total is meaningless). The record outlives
membership: standings and borrowed manuals carry over to a later join.

**Snapshot.** The pure core never reads Minecraft. `WorldSimPlayers` refreshes
the snapshot (and the name) on login, after every settled day for online
players, and on every join or leave; the yearly review reads only the
snapshot. `updatePlayerQualification` does nothing for a player without a
record.

**Save.** `StateCodec.VERSION` 3 (since 0.41.0): an optional top-level
`player_members` array, one object per record (`player`, `name`, `sect`,
`rank`, `joined_day`, `master`, `contribution`, `borrowed`, `standings` as
`{sect, value}` pairs, `left_sect`, `left_day`, `realm`, `stage`,
`awakened`, `root_peak_bp`), in player-id order. A version-2 payload loads
with no players; a player listed twice is a `SimFormatException`.
`WorldSimSavedData.FORMAT` is unchanged.

**Admission** (`PlayerAffairs.admission`, read-only), first refusal wins:

1. `sect_inactive`: no such sect, or not active.
2. `already_member` (in this sect) or `member_elsewhere` (in another).
3. `rejoin_cooldown`: this is the sect last left and fewer than
   `leave.rejoin_years × days_per_year` days have passed.
4. `standing_too_low`: the standing with this sect is below
   `leave.rejoin_standing_at_least` (any sect, not only the one left).
5. `not_awakened`: `admission.require_awakened_root` and no awakened root.
6. `realm_too_low`: below `admission.min_realm` / `min_stage`.
7. `selective`: the sect's prestige is at least
   `selective.prestige_at_least` and the player has neither
   `selective.root_peak_bp_at_least` nor `selective.or_min_realm` (stage 0).

Realm comparison: `mortal` ranks below every ledger realm, a realm id the
ledger's `RealmTable` does not know ranks as mortal, then the stage index
decides.

**Join** (`joinSect`): creates or reuses the record, sets `sectId`, rank
`outer`, `joinedDay`, no master, takes the snapshot, adds
`admission.join_standing` (clamped to -100..100), and records `player_join`.
It throws `IllegalArgumentException(reason)` when admission refuses. With
`force` (admin commands only) every rule but `sect_inactive` and
`already_member` is skipped, and a member of another sect is first released
from it quietly (no penalty, no event; `leftSectId`/`leftDay` still set).

**Leave** (`leaveSect`): `sectId` -1, rank `outer`, no master,
`leftSectId`/`leftDay` set, `leave.standing_penalty` added, `player_leave`
recorded; contribution and borrowed manuals stay. Throws `not_member` when
the player is in no sect.

**Admin rank** (`promotePlayer`): sets `outer`, `inner`, or `elder`; a rise
records `player_promotion`, an unchanged or lower rank returns empty. No
command calls it yet.

**Timing.** A player action happens between settled days: its event is
dated `WorldSim.day()`, is in the chronicle at once, and the open day is
closed (`Chronicle.endDay`) so the next `step` does not return it again.

**Yearly** (`PlayerAffairs.yearly`, run by `Engine.step` right after
`SectAffairs.yearly` on days where `day % days_per_year == 0`): for each
member, a sect that is gone releases the player (a destroyed one with the
`sect_gone` line); otherwise one step up (outer → inner → elder, never to
sect master) when the snapshot reaches `promotion.inner` or
`promotion.elder` (realm, stage, contribution), recorded as
`player_promotion`; a master who died or left the sect is dropped. Then
every negative standing of every record moves toward 0 by
`leave.standing_recovery_per_year`.

**Sect dissolved.** `SectPolitics.dissolve` calls
`PlayerAffairs.sectDissolved(ctx, sect, cause)`: its players become rogues
(no penalty, `leftSectId`/`leftDay` set) with a `player_leave` event whose
line is `world_sim.event.player.leave.sect_gone.*` and whose cause is the
event that ended the sect.

**Events.** Types `player_join`, `player_leave`, `player_promotion`, all
importance 2 (kept forever, in the chronicle, rumored to players in the
region), `sects` the sect, `region` its home region, no actors; the first
param is the player's name, the second the sect name. Families:
`world_sim.event.player.join.*`, `.leave.*`, `.leave.sect_gone.*`,
`.promote.inner.*`, `.promote.elder.*`, registered in `TextKeys`.

## Steward (守山执事)

- **Derived, never stored.** `WorldSim.stewardOf(sectId)`: of `membersAt`,
  the strongest inner disciple or elder (realm, then stage); without one the
  strongest outer disciple; the sect master only when alone. Equals go to the
  inner disciple, then the lowest person id. Empty when nobody is at the sect.
- **Selection.** `AvatarPlanner.select(atSect, realmOrder, max, stewardId)`
  puts the steward before everyone, then the usual master, elders, realm
  order; so the steward is shown whenever any avatar is.
- **Cell.** The steward cell declared by the layout (`SectCourtyard.stewardCell`).
  The steward patrols within seven blocks of it and returns when a player
  comes within six.
- **Name tag.** `entity.yuanxian.cultivator.avatar.steward`: the usual
  name · realm · sect plus a fixed fourth part 守山执事 (a name tag is one
  line). Elders' tags are unchanged.
- **Role on the entity.** `NpcEntity.DATA_LEDGER_ROLE` (`none`, `steward`,
  `elder`; synced, never saved) is set on spawn and on every reconcile:
  steward, `elder` for elders and the master, otherwise `none`. When the
  steward changes hands both avatars are withdrawn so the next pass
  respawns them on the right cells.

## Dialogue

Server-authoritative. `NpcEntity.mobInteract` on an avatar whose role is
not `none` calls `SectDialogue.open` on the server and returns `CONSUME`;
role `none` still `PASS`es.

Every open and every intent passes `SectDialogue.check`: the avatar is a
ledger avatar with a role and not removed; player and avatar in the
overworld, the same level; distance at most `steward.interact_range`; the
ledger active; the person alive and in an active sect; the person's role by
the ledger (`stewardOf`, or rank elder / sect master) not `none`. A failed
ledger check sends `message.yuanxian.world.sect.unavailable`; a failed
distance or level check sends nothing. An intent is further dropped when it
comes under 4 server ticks after the player's previous one, when the entity
is gone, when its `sectId` is not the avatar's sect, and, for an option the
current state does not offer (JOIN while a member here, LEAVE while not, or
anything at an elder), the current page is sent back instead. JOIN and
LEAVE go through `WorldSimPlayers.join(player, sect, false)` /
`leave(player)`, and the answer is a new page.

| Payload | Direction | Fields and bounds |
|---|---|---|
| `SectDialoguePayload` `yuanxian:sect_dialogue` | server → client | `entityId`, `sectId`, `sectName`, `role`, `avatarName`, `prestige` (int), `memberCount`, `masterName`, `regionName`, `myRank` ("" when not of this sect), `myStanding`, `admissible`, `reason`, `lines` (at most 8 translatable components, `ComponentSerialization.TRUSTED_STREAM_CODEC`), `options` (at most 4 ids, each 0..2). Names at most 64 chars, role and rank 16, reason 32; out of range is a `DecoderException` |
| `SectIntentPayload` `yuanxian:sect_intent` | client → server | `kind` (unsigned byte: 0 JOIN, 1 LEAVE, 2 FAREWELL; anything else rejected), `entityId`, `sectId`. No other field: the server decides everything |

`ModPayloads.PROTOCOL_VERSION` is `13` since 0.41.0 (was `12`).

Scenes (`SectDialogueScenes.decide`, pure; lines are scene bases
`world_sim.dialogue.<base>.<n>`):

| Speaker and state | Lines | Options |
|---|---|---|
| Steward, player admissible | `steward.greet`, `steward.intro`, `steward.invite` | JOIN, FAREWELL |
| Steward, player refused (incl. member of another sect) | `steward.greet`, `steward.intro`, `steward.refuse.<reason>` | FAREWELL |
| Steward, member of this sect | `steward.greet`, `steward.intro`, `steward.member`, `steward.leave_ask` | LEAVE, FAREWELL |
| After JOIN succeeded | `steward.welcome` | FAREWELL |
| After LEAVE succeeded | `steward.farewell_left` | FAREWELL |
| After JOIN or LEAVE refused | `steward.refuse.<reason>` | FAREWELL |
| Elder, not of this sect | `elder.greet`, `steward.intro` | FAREWELL |
| Elder, member of this sect | `elder.member` | FAREWELL |

`SectDialogueKeys` holds the variant and param counts per base (refusals: the
eight `Admission` reasons plus `inactive` and `not_member`; an unknown reason
reads as `inactive`); a variant is picked from the player's UUID hash plus
the sim day. There is no `dialogue.json`; `SectDialogueKeysTest` pins both
language files to the tables.

Client: `ClientSectDialogue` opens a `SectDialogueScreen`, or refreshes the
open one in place when the page is from the same avatar, and closes it when
the avatar is gone or more than 10 blocks away. The screen (vanilla `Screen`
and `Button`, `PanelTheme` colours, does not pause) draws the title
avatar · role · sect, a muted line with region and standing, the wrapped
lines, and one button per option; JOIN and LEAVE send the intent, FAREWELL
sends it and closes, Esc closes.

Log lines:

```text
SECT_DIALOGUE option=<JOIN|LEAVE|FAREWELL> x=<px> y=<px> w=<px> h=<px>   # client, per button per layout, GUI coords × GUI scale
SECT_ENTRY player=<name> intent=<JOIN|LEAVE> sect=<id> result=<ok|reason>   # server, every join/leave, dialogue or command
```

`WorldSimPlayers` also sends the chat lines `message.yuanxian.world.sect.joined`
/ `.left`, and after each settled day sends an online player every
`player_*` event whose first param is their name (yearly promotion, sect
gone).

## Panel and commands

- `WorldSimSnapshot.mine` (`MySect`: sect id and name, rank, joined day,
  master name, contribution, standing with that sect, borrowed count, sect
  active) is filled for `OVERVIEW` while the player is in a sect, and for
  `SECT` only when it is the player's own sect; null otherwise.
  `WorldSimSnapshots.build` takes the asking player's UUID string for it.
- `SectSummary.bearing`: one of `n ne e se s sw w nw`, filled only in `HERE`;
  `WorldSimSnapshots.bearing(dx, dz)` (+x east, +z south, clockwise from
  north, 45° sectors, a boundary goes clockwise) from the player to the gate
  column. Text `world_sim.bearing.*`.
- `WorldPage`: overview card 我的宗门 (or `mine_none`, a pointer to the
  steward; a destroyed sect is marked), a 我在此宗 row on the own sect's page
  (rank · joining date · standing), and `相距%1$s格（%2$s）` on each 此地 sect
  row. Still read-only: joining happens only in the world.
- Commands, permission 2, output `commands.yuanxian.world.player.*`,
  `.sect_join.*`, `.sect_leave.*`, `.gates.*`:

| Command | Does |
|---|---|
| `world sect <id> join <player>` | `WorldSimPlayers.join(target, id, true)` (forced join, see Ledger) |
| `world sect <id> leave <player>` | The target must be in that sect; `WorldSimPlayers.leave` with the usual penalty and cooldown |
| `world player <player>` | Sect and rank (or rogue), joining date, master, contribution, each standing, the last sect left with its date |
| `world gates` | 当前世界规划预留地块与已加载绑定宗门数量 |

## 宗门舆图传送（0.110.0）

入口为 H → 天下 → 舆图。青色山门标记来自 `AtlasSectTargets` 读取的当前命簿宗门与冻结地块，未探索也可选择；点击后复用城池的确认与取消窗口。`AtlasSectTravelPayload` 只带宗门 ID 和舆图摘要，服务器复用同一限流、加载预算、生命周期回收和安全落点检查。宗门覆灭或位置不再匹配就拒绝。细节见 [舆图传送](../atlas-city-travel.md)。本次按用户要求停止自动化测试，由用户测试地图与传送。

## 宗门世界生成（0.110.0）

`blueprints/sects/cloud_gate.json` 的 `worldgen` 是地块数量、选址预算、高度与缓冲配置的唯一来源。正式蓝图编译后，`compile_v11.py` 把尺寸、入口、高度场和清单摘要冻结进当前世界规则。

`WorldPlan` 在主城、出生点和聚落确定后、路网规划前，为每个允许宗门的核心地区预留完整地块。任一必需地块搜索耗尽就拒绝整个规划，不用任意坐标兜底。`RegionGeometry.sectSites` 同时提供给 `GatePlacement`；命簿初创及后续开宗只能选本地区未占用地块，不得临时迁到非预留坐标。未被命簿认领的地块也拥有同一蓝图，但没有宗门归属和人物。

`PlannedChunkGenerator` 在 FEATURES 阶段调用 `PlannedSectPlacement`，每次只写当前生成区块。地形高度、山体过渡、建筑、道路及经架来自同一编译蓝图；城市、聚落、原版结构、洞穴、装饰和世界道路遵守预留范围。区块访问顺序不能改变施工结果；已经生成的区块不因玩家靠近、重载或绑定而再次施工。

`GateRealizer` 现在每秒只读取已加载的 FULL 区块。山门区块已生成后记录命簿归属；藏经阁区块加载后，`ScriptureShelves.bindExisting` 仅设置现有完整经架的 sectId，不补块、不修复玩家损坏。化身仍逐站位检查真实地面、净空与加载状态。绑定不强制加载远处区块。

`world gates` 显示预留地块与绑定宗门数量。`world sect <id> build` 在修仙世界只请求加载预留地块，由正常区块生成完成施工；`here` 拒绝临时迁移。独立管理员 `/yuanxian sect` 调试营造不代表自然生成证据。旧的靠近后分帧施工、冲突重试及 `avatars.auto_realize_gates` 已移除。

楼梯必须以升高后那一格的底台阶承接，踏面朝向上坡方向；爬坡段采用直段与平平台。离线连通检查拒绝用整块或错向台阶跨越一格高差，并覆盖整宽道路。真实无跳跃通行需独立映射输入验证。

当前开发版仅支持对应新世界，不为旧世界补建宗门。

## Scripture hall (藏经阁, 0.42.0)

Slice 2: members borrow their sect's manuals by rank. Breakdown and defaults:
`docs/sect-entry-slice2-tasks.md`.

| Fact | Source of truth |
|---|---|
| Borrow cost per manual grade (all 0 now; read and shown, never charged) | `player.scripture_hall.borrow_cost_by_grade` in `rules.json` |
| Reach | `player.steward.interact_range` (shared with the steward) |
| Borrowable list, borrow record, `player_borrow` | `sim/engine/PlayerAffairs.borrowable` / `borrow`; facade `WorldSim.borrowable`, `hasBorrowed`, `recordBorrow`; `SectView.basicTechniqueId` |
| Block and owner | `block/ScriptureShelfBlock`, `block/entity/ScriptureShelfBlockEntity` (`Sect` tag), `block/ModBlockEntities` |
| Sites and placement | `sect/SectCourtyard.scriptureShelfSites`, `sim/runtime/avatar/ScriptureShelves`, `ScriptureShelfCommands` |
| Server service, refusal reasons, rows | `sim/runtime/player/ScriptureHall`, `ScriptureHallList` (pure) |
| Payloads | `sim/runtime/net/ScriptureHallPayload`, `ScriptureBorrowPayload` |
| Client | `client/sim/ScriptureHallScreen`, `ClientScriptureHall` |

**当前放置。** `scriptureShelfSites` 读取宗门蓝图中明确的经架根坐标；同一清单提供朝向与读者站位。`ScriptureShelves` 只检查该格下方的真实承托和两格空间，不向上搜索。已有同属根可修复上半部，其他方块、其他宗门根或孤立上半部均不被改造成新经架。命簿建造只有在全部经架成功绑定后才提交收据，修复命令还检查当前蓝图身份。

经架仍由上下两格组成，只有下半部保存 `Sect`，任一半均通过下根进入原有服务器借阅服务。借阅、权限、距离、成员身份和原物品产出规则保持原服务权威；普通手放经架不会获得宗门身份。具体几何来源见[当前宗门蓝图](40_world_sim.md#当前宗门蓝图)。

```mcfunction
/yuanxian world sects
/yuanxian world sect <id> shelves
/yuanxian world sect <id> shelves place
/give @s yuanxian:scripture_shelf
```

The survey reports lower-root coordinates. A hand-placed stand has no sect
owner and cannot lend manuals. The repair command requires a built ledger
compound and touches only that compound's planned shelf columns; a hand-placed
stand elsewhere cannot acquire a sect owner through this command.

**List** (`PlayerAffairs.borrowable`; empty without a living sect): a
heritage sect lends its chain (`heritages.json`), outer the first technique,
inner the first two, elder all; a sect without a heritage lends
`basicTechniqueId` to outer and basic plus `signatureTechniqueId` to inner
and elder. Empty ids and `basic_breathing` (mortal grade, no manual) are
dropped; duplicates removed, chain order kept. The screen shows a hint that
mortal-grade methods come from the inheritance stele.

**Borrow.** `ScriptureHall.handleBorrow`, server thread, in this order (first
failure wins, each logs `result=<reason>`, sends a chat line, and resends the
hall when there is one):

1. Throttle: under 4 ticks since the player's last handled borrow → dropped
   silently.
2. The shelf: the overworld and the player's level (`inactive`), within
   reach (`too_far`), a loaded shelf block entity with an owner
   (`unowned`), an active ledger and an active owning sect (`inactive`).
3. Membership: no record or no sect (`not_member`), another sect
   (`member_elsewhere`).
4. The technique id in `borrowable` (`not_borrowable`).
5. A manual exists (`TechniqueManualItem.manualFor` not empty; `no_manual`).
6. `WorldSim.recordBorrow`: `not_member`, `not_borrowable`,
   `already_borrowed` in that order; adds the id to `borrowed` and records
   `player_borrow` (importance 2, player, sect, technique name; the chronicle
   refuses an importance-1 event without a person subject, and a player is
   never one), closing the open day like a join.
7. Save dirty, the manual into the inventory (dropped at the feet when full),
   `message.yuanxian.world.scripture.borrowed`, `SCRIPTURE_HALL ... result=ok`,
   the refreshed hall.

`ScriptureHall.open` makes the same shelf checks (failure: one chat line, no
screen); a non-member or member elsewhere gets the hall with `member=false`,
the reason, and no entries. Logs:

```text
SCRIPTURE_SHELF sect=<id> placed=<n>/<m> at=<x y z;...>
SCRIPTURE_HALL player=<name> intent=OPEN sect=<id> member=<true|false> entries=<n>
SCRIPTURE_HALL player=<name> intent=BORROW sect=<id> technique=<id> result=<ok|reason>
SCRIPTURE_HALL_UI technique=<id> borrowed=<true|false> x=<px> y=<px> w=<px> h=<px>   # client, per borrow button per layout
```

| Payload | Direction | Fields and bounds |
|---|---|---|
| `ScriptureHallPayload` `yuanxian:scripture_hall` | server → client | shelf `pos`, `sectId`, `sectName` (64), `myRank` (16), `member`, `reason` (32), at most 16 `Entry(techniqueId (64), name component, grade 0..4, category (16), borrowed, cost ≥ 0)` |
| `ScriptureBorrowPayload` `yuanxian:scripture_borrow` | client → server | shelf `pos`, `techniqueId` (64); nothing else |

`ModPayloads.PROTOCOL_VERSION` is `14` since 0.42.0. The screen refreshes in
place when a new hall for the same shelf arrives and closes 10 blocks from
the shelf; a borrowed row's button is disabled and reads 已借.

**Exclusive heritages.** This slice only makes the scripture hall the
player's single in-game source of sect manuals: an exclusive heritage's
chain reaches a player through their sect's hall (an elder of the sect that
holds it can borrow the whole chain, `WorldSimScriptureTest`). The creative
tab, `/yuanxian cultivation manual`, and `/give` are unchanged (admin and
development), and `HeritageDefinition.exclusive` still has no runtime
reader; `StudyStart` does not look at where a manual came from.

**Commands.** `world sect <id> rank <player> <outer|inner|elder>` calls
`WorldSim.promotePlayer` (target must be a member of that sect; a rise
records `player_promotion` and tells the player; a lowered rank changes the
record without an event; output `commands.yuanxian.world.sect_rank.*`).
`world sect <id> shelves [place]` as above (`commands.yuanxian.world.shelves.*`).

**Evidence.** `python3 tools/world_sim_scripture_evidence.py [--sect ID]
[--distance 140] [--realize-timeout 600] [--shelf-distance 3.0] [--ui-scale 1]`
(holds the heavy-work lock itself): a heritage sect's gate built by walking
near it (both shelves placed), admin join, the hall as an outer disciple, a
borrow and the manual's `yuanxian:technique` component in the inventory,
the button disabled on reopening, `rank inner` and the second entry, `leave`
and `member=false`. Output `out/preview/world_sim/scripture/`. The
2026-10-07 run (script `23d8ecb`, 0.42.0 tree) passed 19 of 19: 明心宗
(heritage 太白剑脉) built itself near the player (started → done 3.3 s, 135
clips, 9.7 ms per tick) and got both shelves, at (553, -35, -805) and
(581, -35, -805); the outer disciple's hall listed one entry,
`gengjin_yinqi_fa`, borrowed into a `manual_core_huang` with that technique;
on reopening the button read `borrowed=true` and the inventory held one
copy; after `rank inner` the hall listed two and `gengjin_jianjue` was
borrowed (`manual_active_xuan`); after `leave` the hall answered
`member=false entries=0`. Screenshots `hall_outer.png`, `hall_borrowed.png`,
`hall_inner.png`, `hall_refused.png`. Not captured: `shelves place`, the
chat and chronicle lines, an `already_borrowed` refusal (the disabled
button is not clicked). Slice 1's script passed 20/20 again on the same code.

**Tests.** `WorldSimScriptureTest`, `SectCourtyardScriptureTest`,
`SectCourtyardTest` (sites), `ScriptureHallPayloadTest`,
`ScriptureHallListTest`, `CombatPayloadTest` (protocol `14`),
`tools/tests/test_world_sim_scripture_evidence.py`.

**Open (owner).** The borrow cost (free now); the new 0.46.2 stand's in-game
appearance, interaction with either half, break/repair and reload behavior;
whether one copy per technique is enough (a lost manual can only be replaced
by an admin). Direction approval and an offline preview do not constitute
physical-client acceptance; these surfaces remain `not_verified`.

## Sect tasks and apprenticeship (0.43.0)

Slice 3: one sect task a year for contribution, and a master whose guidance
speeds meditation. Breakdown and defaults: `docs/sect-entry-slice3-tasks.md`.

| Fact | Source of truth |
|---|---|
| Task rows (id, kind, count, contribution) | `data/yuanxian/world_sim/sect_tasks.json`, loaded as `sim/data/ContentTables.SectTask` (`SimData.sectTasks`, `sectTask`); checked by `tools/validate_world_sim.py` `check_sect_tasks` |
| Task names and briefs | `world_sim.task.<id>.name` / `.brief`, registered by `TextKeys.taskKeys` |
| Guidance factor | `cultivation.master_guidance` in `rules.json` (the ledger's own mentoring value) |
| Offer, accept, progress, turn-in, apprenticeship, master loss | `sim/engine/PlayerAffairs` (`offerTask`, `acceptTask`, `advanceTask`, `completeTask`, `apprentice`, `daily`); facade `WorldSim.task`, `offerTask`, `acceptTask`, `advanceTask`, `completeTask`, `apprentice`; view `sim/TaskView` |
| World hooks, tribute stones, guidance math | `sim/runtime/player/SectTasks`; `WorldSimPlayers.masterGuidanceBasisPoints` |
| Dialogue scenes and keys | `SectDialogueScenes` (`Affairs`, `memberScene`, `canApprentice`, `taskReady`), `SectDialogueKeys` (`steward.task.*`, `elder.apprentice.*`) |
| Meditation | `cultivation/meditation/MeditationManager.progressFactorBasisPoints` |
| Panel | `WorldSimSnapshot.MySect.taskName/taskProgress/taskCount`, `WorldPage` |

**Record.** `PlayerMember` gains `taskId` ("" for none), `taskProgress`,
`taskTargetSectId` (courier destination, -1), `taskYear` (the year of the
last task taken, -1). Saved as `task`, `task_progress`, `task_target`,
`task_year`, always written and read as optional; the payload stays version
3 and an older one reads with no task.

**Offer** (`offerTask`, never stored). Empty for a player in no sect, with an
open task, or whose `taskYear` is this year. The year is
`floorDiv(day, days_per_year)` (between settled days, the year of the next
day to settle). One rng, `SimRng.at(seed, year × days_per_year,
playerId.hashCode(), Purpose.PLAYER_TASK (405), salt year)`, draws a row of
`sect_tasks.json` uniformly in file order, so the offer is the same all year;
a courier then draws its destination from the other active sects in id
order with the same rng, and with no other active sect the rng draws again
among the non-courier rows.

**Accept** (`acceptTask`): `not_member`, `task_active`, `task_done_this_year`,
`no_task`, first wins; records the offer with progress 0 and `taskYear`,
and a `player_task_accept` event.

**Progress** (`advanceTask(playerId, kind, amount)`, no event; false when
there is no open task of that kind; capped at the count), pushed by
`SectTasks`:

- patrol: `LivingDeathEvent` of a `BeastEntity` whose source entity is the
  player, while `RegionRuntimeService.currentRegion(player)` is the sect's
  home region, +1;
- courier: every 20 server ticks, an overworld player with a pending courier
  standing inside `SectCourtyard.footprint` of the destination's gate gets
  the full count;
- tribute: no progress; at turn-in `SectTasks.turnIn` counts the
  `low_grade_spirit_stone`s in the inventory (`tribute_short` if too few),
  asks the ledger to complete, then takes them slot by slot on the same tick.

Each patrol or courier step sends `message.yuanxian.world.sect.task_progress`
and logs `SECT_TASK player=<name> kind=<kind> progress=<p>/<n>`.

**Turn-in** (`completeTask`): `not_member`, `no_task`, `not_ready` (a
non-tribute below its count), first wins; contribution += the row's
`contribution`, the task cleared, `taskYear` kept (no second task this
year), `player_task_done` event.

**Apprenticeship** (`apprentice(playerId, name, masterId)`): `not_member`,
`rank_too_low` (outer), `has_master`, `master_not_here` (the person is not a
living elder or sect master of the player's sect with status `at_sect`),
first wins; records `masterId` and `player_apprentice` with the master as
actor. In the dialogue the master is the elder avatar spoken to.

**Master loss** (`PlayerAffairs.daily`, run by `Engine.step` after the
people act, before successions): a member whose master is no longer a living
person of the player's sect loses the master that day, with
`player_master_lost` (the master as actor when the name is known). The
yearly review's silent clearing stays as a backstop. Since every `player_*`
event naming an online player is sent to them after the settled day, the
player reads it in chat.

**Guidance.** `masterGuidanceBasisPoints(player)` = `round((1 +
master_guidance) × 10000)` while the player is in a sect and the master is
alive and of the same sect, else 10000; `MeditationManager` settles with
`core technique factor × guidance / 10000` (unchanged when 10000).

**Dialogue.** For a member of the steward's sect the page is greeting,
introduction, `steward.member`, a task line, `steward.leave_ask`:

| State | Task line | Options |
|---|---|---|
| No open task, an offer | `steward.task.offer` (name, brief) | TASK_ACCEPT, LEAVE, FAREWELL |
| Open task, not ready | `steward.task.progress` (name, progress, count) | LEAVE, FAREWELL |
| Open task ready (tribute: stones in the inventory) | `steward.task.ready` | TASK_TURN_IN, LEAVE, FAREWELL |
| No open task, no offer, a task taken before | `steward.task.none_this_year` | LEAVE, FAREWELL |
| Never had a task and no offer | none (the 0.41.0 member page) | LEAVE, FAREWELL |

An elder (or the master) at the sect speaking to an inner disciple or elder
of the sect without a master shows `elder.apprentice.offer` (APPRENTICE,
FAREWELL); otherwise the elder pages are as before. Answers:
`steward.task.accepted`, `steward.task.done` (with the contribution
gained), `elder.apprentice.done`, or the refusal scene
(`steward.task.refuse.<reason>`, `elder.apprentice.refuse.<reason>`).
`handleIntent` accepts TASK_ACCEPT and TASK_TURN_IN only at a steward for a
member of its sect, APPRENTICE only at an elder for a member; anything else
gets the current page back. Option ids 3 `APPRENTICE`, 4 `TASK_ACCEPT`,
5 `TASK_TURN_IN`; `SectIntentPayload` kinds 0..5 and
`SectDialoguePayload.MAX_OPTION_ID` 5; protocol `15` since 0.43.0. Every
action logs `SECT_ENTRY player=<name> intent=TASK_ACCEPT|TASK_TURN_IN|APPRENTICE sect=<id> result=ok|<reason>`.

**Panel.** `MySect.taskName` carries the task id (the client shows
`world_sim.task.<id>.name`), `taskProgress` (0 for a tribute) and
`taskCount`; the 我的宗门 card has a 事务 row.

**Evidence.** `python3 tools/world_sim_tasks_evidence.py [--sect ID]
[--courier-tries 6] [--courier-timeout 15] [--skip-meditation]
[--meditation-seconds 10]`: admin join and `rank inner`, TASK_ACCEPT at the
steward, the task done by whichever kind was drawn (wolves summoned and
killed by the player, stones given, or a walk to other sects' gates), the
turn-in and contribution, no second offer, APPRENTICE at an elder, optional
meditation samples without and with the master, the panel. Output
`out/preview/world_sim/tasks/`. The 2026-10-07 run (script `6806fe7`)
passed 21 of 21 with 明心宗 (6 days a year): gate built in 3.8 s (135 clips,
6.3 ms per tick); admin join, `rank inner`; the steward offered TASK_ACCEPT
(`task_offer.png`) and the year's draw was `tribute_stones` (chronicle
"takes a sect task from 明心宗: Spirit Stone Tribute"); 5 stones given, the
page offered TASK_TURN_IN (`task_ready.png`), the turn-in took them (5 → 0)
and contribution went 0 → 10; reopened, the steward offered only LEAVE and
FAREWELL; the elder 侯南枝 offered APPRENTICE (`apprentice_offer.png`),
`world player` then named the master and the chronicle had the line; the
我的宗门 card with the task row is in `panel_task.png` (not machine-checked).
Not captured: patrol and courier (not drawn this run), `player_master_lost`,
and the guidance factor (both meditation samples gained 0, so the ratio
says nothing). These rest on `WorldSimTasksTest`, `PlayerAffairsTest`, and
`SectTasksTest`.

**Tests.** `WorldSimTasksTest`, `PlayerAffairsTest`, `SectDialogueScenesTest`,
`SectTasksTest`, `WorldSimSnapshotsTest`, `SimDataLoaderTest`,
`SectDialoguePayloadTest`, `WorldSimPayloadCodecTest`, `CombatPayloadTest`
(protocol `15`), `tools/tests/test_validate_world_sim.py`,
`tools/tests/test_world_sim_tasks_evidence.py`.

**Open (owner).**

1. Task counts and rewards (`sect_tasks.json`).
2. One task a year: enough? An unfinished task does not expire at the new
   year; it blocks the next offer until it is turned in.
3. Apprenticeship does not ask the master to be of a higher realm than the
   player.
4. The contribution bars for promotion are still 0 (`rules.json`
   `player.promotion`), so contribution buys nothing yet.
5. A player does not take one of the master's `disciplesPerMaster` places.

## World response (0.44.0)

Slice 4: news of the player's sect, hostile gates, and two admin acts.
Breakdown: `docs/sect-entry-slice4-tasks.md`.

| Fact | Source of truth |
|---|---|
| Which events are news | `sim/runtime/player/SectNews.relevant` (pure) |
| Sending news and `player_*` lines | `WorldSimPlayers.announce` (settled days and admin acts) |
| Hostile bar | `player.admission.hostile_standing_below` in `rules.json` (`Rules.PlayerAdmission.hostileStandingBelow`) |
| Turning visitors away | `SectDialogueScenes.turnedAway`, `Affairs.visitor` / `hostile()`; `SectDialogue.visitor` computes war and standing |
| Admin war and destruction | `sim/engine/AdminActs`, facade `WorldSim.declareWar` / `destroySect`; `SectPolitics.declare` / `dissolve`; commands in `WorldSimCommands` |

**News.** `SectNews.relevant(event, member)`: importance at least 2; not a
`player_*` event (those go only to the player whose name is `params[0]`);
for a member, `event.sects()` holds their sect; for a player in no sect,
`event.sects()` holds `leftSectId` and the type starts with `sect` (so a
rogue hears the destruction of the sect they just lost, but not its wars).
Region plays no part, unlike rumors. `WorldSimPlayers.announce(server, sim,
events)` walks the online players and the events in order, sends each
`player_*` line to its player and each relevant event as
`message.yuanxian.world.sect.news` ("【宗门】%1$s" around the event line),
and logs `SECT_NEWS player=<name> event=<id> type=<type> sects=<[ids]>`. It
runs for every settled day (from `onDaySettled`) and after each admin act,
whose events a settled day never returns. Offline players are not told
later. A news line and a rumor of the same event can both arrive.

**Hostile gates.** `SectDialogue` computes, for a player who is not of the
speaker's sect, `atWar` (the player is in a sect whose relation to the
speaker's sect has state `war`; never for a rogue) and the standing with the
speaker's sect, and passes the hostile bar from the rules
(`Integer.MIN_VALUE`, never hostile, without rules).
`SectDialogueScenes.turnedAway`, checked by `decide` before every other
scene, gives `steward|elder.refuse.at_war` for a war, else
`steward|elder.refuse.hostile` for a standing below the bar, each with
FAREWELL only and said without the greeting and introduction. A member of
the speaker's sect is never turned away. `handleIntent` does not count JOIN
as offered while the visitor is turned away, so a forged JOIN gets the
refusal page back and the ledger is not asked.

**Admin acts** (between settled days, the open day closed like a player
action):

- `declareWar(a, b)`: refusals `no_sect`, `same_sect`, `sect_inactive`,
  `already_at_war`, first wins; then `SectPolitics.declare(ctx, a, b, -1)`,
  the same path as a war of the yearly politics (the declarer's master
  speaks the `world_sim.event.war.declare` line, both relations at war from
  today). The war then runs its yearly course.
- `destroySect(id)`: `no_sect`, `sect_inactive`; then a `sect_destroyed`
  event (importance 3, the master as subject, the ruin line
  `TextKeys.SECT_RUIN`) and `SectPolitics.dissolve(ctx, sect, false, id)`:
  members become rogues, players are released with the `sect_gone` line
  (`PlayerAffairs.sectDissolved`), a held heritage goes to the lost pool,
  all caused by the destruction event.
- Commands `world sect <a> war <b>` and `world sect <id> destroy`
  (`commands.yuanxian.world.sect_war.*`, `.sect_destroy.*`) mark the save
  dirty and call `WorldSimPlayers.announce` with the act's events (for a
  destruction, every kept event from the destruction on). A destroyed
  sect's avatars are withdrawn by the next avatar pass, which drops gates
  the ledger no longer agrees with.

**Evidence.** `python3 tools/world_sim_news_evidence.py [--sect-a ID]
[--sect-b ID] [--news-timeout 10] [--withdraw-timeout 10]` (S4-E): admin join
of sect A; at sect B's gate, far from A, `world sect A war B` and the news
line in the client's chat (`【宗门】`, `[Sect]` in en_us; again after
`world advance 1` if needed); B's steward offering only FAREWELL
(`SECT_DIALOGUE` lines, the server's `steward.refuse.at_war`); back at A,
`world sect A destroy`, `world player` a rogue, the chronicle and chat line,
and A's avatars counted down to 0. The elder's refusal is not in the
script.
Output `out/preview/world_sim/news/`. The 2026-10-07 run (script `c1d8af3`) passed 15 of 15 with A =
玄黄阁 (sect 3) and B = 明心宗 (sect 1): A's gate built in 4.3 s, B's in
3.4 s; `war_declared`; `sect_news_delivered` (one line at once, the player
4534 blocks from A's gate: "[Sect] 金萝 (sect master 玄黄阁) declares war on
明心宗." on the en_us client; the server logged `SECT_NEWS` for `war`, then
a `battle` and later `sect_destroyed`); `hostile_steward_refuses` and
`hostile_reason_at_war` (steward 郑湘灵, FAREWELL only,
`steward.refuse.at_war`); `sect_destroyed`, `player_now_rogue`,
`chronicle_sect_gone` ("玄黄阁 in 灵岳, last held by 金萝, falls apart."),
`destroy_news_delivered` (the news line and the `sect_gone` line at once),
`avatars_withdrawn_after_destroy` (12 → 0 in 5.9 s). Shots `news_chat.png`,
`news_chat_open.png`, `hostile_refused.png`, `destroy_chat_open.png`,
`destroyed_court.png` in `out/preview/world_sim/news/`. Not captured: an
elder's refusal (unit-tested) and the standing bar (unreachable with the
shipped numbers, Open 2).

**Tests.** `WorldSimAdminActsTest` (war line and both relations, refusals,
destruction making members and players rogues), `SectNewsTest` (own sect,
minor and other sects and `player_*` excluded, a rogue's last sect, the
line), `SectDialogueScenesTest` (at war, hostile before any invitation,
rogues and own members).

**Open (owner).**

1. Should news be kept for offline players and told at login?
2. The hostile bar. With the shipped `player` numbers no play path reaches
   it: a join gives +20 and a leave -40, so one cycle bottoms out at -20,
   standings recover by 10 a year, and a sect only takes a player back at a
   standing of at least 0 after the cooldown. Only a war turns a player away
   today.
3. Real P4 (next section).

## Real P4 (worldgen placement) assessment

Not built. P4-lite (`GateRealizer`) builds a ledger sect's compound when a
player comes near, on terrain that already exists. Real P4 would have world
generation place the compound at the ledger gate, so a new world has every
gate standing from the start. What it would take:

- **Gate coordinates before chunks generate.** A structure is decided per
  chunk by its `StructurePlacement`. The ledger's gates (`GatePlacement`,
  one chunk-centred point per sect) would have to reach a custom
  `StructurePlacement` type (registered `StructurePlacementType`) that
  answers "is this a gate chunk" from an immutable snapshot of the gate
  chunks, readable from the worldgen threads, and a structure set using it.
- **Genesis comes too late.** The ledger is created on `ServerStartedEvent`
  (`WorldSimRuntime.onServerStarted`), after the region runtime, which also
  binds on `ServerStartedEvent`; the spawn area's chunks are generated
  before that event. Genesis (and the region graph it needs) would have to
  move to `ServerAboutToStartEvent`, using the seed from the world's
  generation options, or be written into SavedData when the world is
  created, before any chunk exists.
- **The random `yuanxian:sect` structure.** `worldgen/structure_set/sect.json`
  scatters anonymous, empty compounds by `random_spread`. With real P4 they
  would compete with ledger compounds for the same look. Suggested: turn the
  random ones into abandoned gates (废弃山门: ruined, no avatars, maybe loot),
  or remove the structure set.
- **Old worlds.** Chunks already generated are never generated again, so a
  gate in explored land would get no compound from worldgen. P4-lite stays
  as the fallback for old worlds, for gates in chunks generated before the
  ledger existed, and for sects founded later (founding happens in play,
  long after their region was generated).
- **Reuse.** `SectStructurePiece` already builds a compound chunk by chunk
  with clips (the same slicing `GateRealizer` uses), so the piece can stay;
  what is new is the placement and the timing of genesis.
- **Risks.** `WorldSim.moveGate` (`world sect <id> build here`) moves a gate
  after its compound may already exist in generated chunks, leaving a
  compound the ledger no longer points to; a destroyed sect's compound
  stays in the world; `GateRealizations` would also have to learn of
  compounds worldgen built (today it is written only by the two build
  paths), or avatars and shelves would not find them. The scripture shelves
  (`ScriptureShelves.place`) run after a build and would need a worldgen
  equivalent (a post-processing step on the piece, or placement when the
  gate is first visited).

Decision for the owner: keep P4-lite only, or build real P4 for new worlds
with P4-lite as the fallback.

## Evidence (slice 1)

```bash
python3 tools/world_sim_entry_evidence.py [--sect ID] [--distance 140] [--realize-timeout 600] [--skip-promotion] [--dialogue-scale 1]
```

One headless session (fresh superflat world, creative, noon, settlement
paused; holds the heavy-work lock itself, so never wrap it in `flock`). The
player gets an awakened root (peak 4000 bp) and the stage `mortal_qi_sensed`.
Steps: auto realization 140 blocks from the most-populated unbuilt gate
(`GATE_REALIZE ... done` within 600 s, `tick query` while building; on a
timeout the check fails and `world sect <id> build` is the recorded
fallback); the steward found by its `avatar.steward` name and photographed;
right click, JOIN clicked at the logged `SECT_DIALOGUE` coordinates,
`SECT_ENTRY ... result=ok`, `world player`, `world chronicle 5`; the 天下 tab
and the 我的宗门 card (screenshot only); `world advance 24` below the bar, then
`cultivation setrealm` to qi_refining_5 and another year
(`player.promote.inner`); LEAVE, then JOIN refused `rejoin_cooldown`; admin
join past the cooldown and admin leave. Output
`out/preview/world_sim/entry/`: `index.html`, `evidence.json`,
`commands.txt`, `server_log.txt`, `client_log.txt`, screenshots. Pure helpers
are tested in `tools/tests/test_world_sim_entry_evidence.py`.

Run of 2026-10-07 (capture script of `225c5b3`; developer evidence, not
owner acceptance): 20 of 20 checks passed. Files in
`out/preview/world_sim/entry/`.

| Check | Result |
|---|---|
| `world_ledger_active`, `player_qualified_setup` | ledger active; root and realm set for the player |
| `gate_realized_automatically` | player 140 blocks from the gate of 玄黄阁 (sect 3); `GATE_REALIZE` started → done 3.9 s by the log, 135 chunk clips, all preloaded; `gate_far.png` |
| `server_responsive_while_building` | `tick query` during the build: 7.1 ms per tick |
| `gate_realized_in_ledger` | `world sect` shows the gate (built) |
| `steward_present`, `player_faces_steward` | an avatar whose name tag has the 守山执事 part; `steward_nameplate.png` |
| `dialogue_opens_with_join` | options JOIN, FAREWELL; `dialogue_open.png` |
| `join_ok`, `player_record_outer`, `chronicle_has_join` | `SECT_ENTRY ... intent=JOIN ... result=ok`; `world player`: outer disciple of 玄黄阁, standing +20; the join in `world chronicle`; `dialogue_welcome.png` |
| (no check) | `panel_after_join.png`: the 我的宗门 card with 玄黄阁 / 外门弟子 |
| `no_promotion_below_threshold` | a year at `mortal_qi_sensed`: still outer |
| `promoted_inner_at_threshold` | realm set to 炼气五层, one day advanced (the snapshot refreshes after a settled day), then a year: `player.promote.inner`, `world player` shows inner |
| `steward_present_after_advance`, `dialogue_offers_leave` | the steward re-found after the advances; options LEAVE, FAREWELL; `dialogue_member.png` |
| `leave_ok` | `intent=LEAVE result=ok`; `dialogue_left.png` |
| `rejoin_refused_cooldown` | within the cooldown the dialogue offers only FAREWELL, so there is no JOIN to press and no `result=rejoin_cooldown` line; the refusal line is in `dialogue_rejoin_refused.png` |
| `admin_join_forced`, `admin_join_record`, `admin_leave` | `world sect 3 join` past the cooldown (`result=ok`, outer, standing 0); `world sect 3 leave` (`result=ok`) |

The capture world runs 6 days a year. Not captured: bearings on 此地 (unit
test only), `world gates [retry]`, promotion to elder, a destroyed sect
turning the player rogue (unit test only), and how any of it looks or feels
on a physical client.

## Tests

- Java: `sim/WorldSimPlayerMembersTest` (every admission reason, join,
  leave and standing, the rejoin cooldown, forced join, admin promotion, the
  steward rule, the snapshot, players not counted as people, codec v3 round
  trip, a version-2 payload read with no players, a malformed record),
  `sim/engine/PlayerAffairsTest` (one rank a year by snapshot, the
  contribution bar, standing recovery, a dropped master, a destroyed or
  dissolved sect, mortal below every ledger realm), `sim/runtime/avatar/AvatarPlannerTest`
  (steward first, steward cell), `GateRealizePlanTest` (pick, radius, clips
  cover the area once), `sim/runtime/net/SectDialoguePayloadTest`,
  `BearingTest`, `WorldSimSnapshotsTest` and `WorldSimPayloadCodecTest`
  (`mine`, `bearing`), `sim/runtime/player/SectDialogueScenesTest`,
  `SectDialogueKeysTest`, `combat/network/CombatPayloadTest` (protocol `13`).
  `WorldSimDeterminismTest` and the health bands are unchanged (players are
  not persons).
- Python: `tools/tests/test_world_sim_entry_evidence.py`.

## Verified and not verified

Gradle tests and the headless capture above (20 of 20 checks on
2026-10-07) are developer evidence. The owner's PC was not available for 0.41.0, so every surface in the README
ledger "Player sect entry (0.41.0)" is `not_verified`: auto realization and
whether it stutters, the steward's tag and place, the dialogue screen, join,
leave, the rejoin cooldown, the admin commands, the 我的宗门 card, bearings,
yearly promotion, a destroyed sect turning the player rogue, multiplayer,
and the Chinese text on a real client.

## Open decisions (owner)

1. The numbers in `rules.json` `player` (admission bars, standings,
   cooldown, promotion bars).
2. How the steward is marked: the fourth name-tag part, or a second line
   above the head (needs a custom renderer).
3. The realize radius and clips per tick (stutter can only be judged on a
   real machine).
4. The dialogue screen's style (plain vanilla buttons now).
5. Snapshot timing: the qualification snapshot is refreshed after each
   settled day (and on login, join, leave), and the yearly review reads it at
   the start of the year, so a player who breaks through on the last day
   before the new year is reviewed only a year later. Refreshing all online
   players' snapshots right before the review would close the gap.
6. A refused rejoin shows no JOIN button (the refusal line explains), so the
   `SECT_ENTRY ... result=rejoin_cooldown` line is only seen when JOIN is
   pressed on a stale page.
7. The player-build guard's thresholds: more than 3600 inhabited ticks (three
   minutes of a player nearby) or a single non-worldgen vanilla block entity
   keeps the automatic build away; whether that is too strict or too loose
   is untested in real worlds.
8. A half-built compound left by a failed automatic build is not cleaned up;
   only a manual `world sect <id> build` replaces it.
9. Borrowed manuals stay on the record across sects (one copy of a
   technique per player for life, whichever sect lends it), and the rejoin
   cooldown applies only to the sect left, not to joining another one.

Not built yet: becoming sect master, news kept for offline players, and
real P4 (compounds placed at ledger gates by worldgen; assessed above).

## See also

- [40_world_sim.md](40_world_sim.md) (the ledger, avatars, compounds, the 天下 page), [39_humanoid_npcs.md](39_humanoid_npcs.md) (the cultivator body, `DATA_LEDGER_ROLE`, looks), [37_cultivation_panel.md](37_cultivation_panel.md) (the H panel), [28_cultivation_core.md](28_cultivation_core.md) (profile, realms, spiritual root)
- Briefs: `docs/player-sect-entry-brief.md`, `docs/sect-entry-slice1-tasks.md`, `docs/sect-entry-slice2-tasks.md`, `docs/sect-entry-slice3-tasks.md`, `docs/sect-entry-slice4-tasks.md`
- Manuals and study: [41_technique_system.md](41_technique_system.md) ("Manuals and study")
- [humanoid-npc-runtime](../contracts/combat-entities.md#humanoid-npc-runtime), [sect-compound-realization](../contracts/world.md#sect-compound-realization), [sect-worldgen-structure](../contracts/world.md#sect-worldgen-structure)
- Furnishing resources and acceptance: [resource-export](../contracts/assets.md#resource-export), [validation](../contracts/tooling.md#validation)
- Knowledge-base index: [INDEX.md](INDEX.md)
