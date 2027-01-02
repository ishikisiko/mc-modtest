# Knowledge Base Map

Start with [the development workflow](../WORKFLOW.md), then the relevant module below.
[Technical contracts](../contracts/README.md) hold shared invariants; this knowledge
base explains implementation. Historical acceptance checklists do not override the
impact-based checks in the workflow.

## Learning chain (`docs/ai-kb/`)

| # | Doc | Purpose |
|---|-----|---------|
| 00 | [Project Brief](00_project_brief.md) | Long-term target: multi-category town generation, not a simple village generator. |
| 01 | [Versions](01_versions.md) | Target Minecraft / NeoForge versions. |
| 02 | [Blueprint Schema](02_blueprint_schema.md) | JSON blueprint format for structures and town pieces. |
| 03 | [Block Palette](03_block_palette.md) | Namespaced block id conventions. |
| 04 | [Blockstate Rules](04_blockstate_rules.md) | How blockstates are represented and oriented. |
| 05 | [Vanilla Structure NBT](05_vanilla_structure_nbt.md) | `.nbt` structure-block format. |
| 06 | [Sponge Schematic](06_sponge_schem.md) | `.schem` external-editor format. |
| 07 | [NeoForge Worldgen](07_neoforge_worldgen.md) | Worldgen data layout for NeoForge data packs. |
| 08 | [Converter API](08_converter_api.md) | Shared converter tool flow. |
| 09 | [Validation Checklist](09_validation_checklist.md) | Pre-acceptance validation + preview/acceptance command checklist. |
| 10 | [Civic Family Vocabulary](10_civic_family.md) | Civic structure family (`tavern`, `lord_manor`). |
| 11 | [Town Shape Irregularity](11_town_shape_irregularity.md) | Design note: de-square the town via wall deformation (A) and/or district de-gridding (B). |
| 12 | [Town Shape Vocabulary](12_town_shape_vocabulary.md) | Implemented wall families, seed-driven grid jitter, and clip-to-shape districts; see-also `town-plan`, `town-districts`, and note 11. |
| 13 | [Region Topology](13_region_topology.md) | 洲/域 layer: offline-first region-profile catalog + constrained-random topology generator (连/隔 edges, tier-step, walled 魔域), plus the runtime-binding companion that places the graph into the world (中州 at origin), binds spawn to the lowest-tier eligible region, and exposes the `region_at` / `current_rung` / `next_rung_regions` query API; OTG WorldConfig/FromImage mapping; see-also `07_neoforge_worldgen.md` and the `region-profile` / `region-topology` / `region-runtime-binding` specs. |
| 14 | [Deferred Roadmap](14_deferred_roadmap.md) | Living index of design/vision statements in archived changes that are not yet realized in shipped code/resources (region downstream consumers, 隔 edge terrain, town worldgen + macro-engine modularity + sect↔town link, 魔修 sub-flavor, multi-courtyard compounds, tooling small-deferrals, unchecked staged-acceptance tasks, confirmed Non-Goals); each entry cites its source proposal/design/tasks; see-also spans the specs each deferred item would extend. |
| 15 | [假山 Form Diagnosis](15_rockery_form_diagnosis.md) | Why shipped 假山 reads as "尖刺阵列" not a mountain (2D heightfield emits one rockery_block/cell, never stacks vertically), and the agreed rebuild direction (3D voxel-fill body + climbable summit + 孔洞 + rockery_block as accent); see-also the `garden-rockery` change spec. |
| 16 | [Path Surface Zoning](16_path_surface_zoning.md) | The two-axis surface model — material follows the zone (six zones → six style slots), shape follows the route (formal/service straight via BFS, tour winding via waypoint routing), the 月洞门 material boundary, and the slab-bridge waterside crossing; see-also `courtyard-ground-layer`, `courtyard-path-network`, and the `path-surface-zoning` spec. |
| 17 | [Chunky Acceptance Automation](17_chunky_acceptance.md) | Staged Chunky/RCON acceptance workflow plus visual-review handoff; see-also the `chunky-acceptance-automation` change spec. |
| 18 | [Chunky Path-Traced Rendering](18_chunky_path_traced_render.md) | The *other* Chunky — the headless path-tracing renderer (`ChunkyLauncher.jar -render/-snapshot`), distinct from the block-pregen mod in note 17; verified scene JSON `world: {path, dimension}`, persistent `sceneDirectory`, per-view chunk coverage, upright `roll=π` camera output, multi-view PNG manifests, and default contact sheets; see-also [17_chunky_acceptance.md](17_chunky_acceptance.md). |
| 19 | [GenOps Orchestration](19_genops.md) | Repo-local artifact-first manager for generator pipelines, task contracts, patch guards, front-door provenance, gates, visual evidence, aesthetic rubrics, and human verdict handoff; see-also the `genops` and `craft-frontdoor-governance` specs. |
| 20 | [Visual Reference Structure Pipeline](20_visual_reference_structure_pipeline.md) | The middle layer between "this looks useful" and "edit the generator": a Reference Breakdown Contract that decomposes a visual reference into `direct_component`, `atomic_component`, `generative_grammar`, and `calibration_only` buckets with explicit downstream routes, source-fact preservation, and pending human verdict; see-also the `visual-reference-structure-pipeline` and `genops` specs. |
| 21 | [Hui-Style Reference Slice](21_huipai_reference_slice.md) | First implemented external-reference-driven generated output: `candidate_003` Hui-style grammar becomes original `chinese_huipai_mansion_001..002` resources with closed facade, stepped 马头墙, 天井 sequence, no garden drift, and pending visual verdict; see-also `huipai-tianjing-mansion`, `settlement-group`, `form-registry`, and `validation`. |
| 22 | [Mod Item Creation](22_mod_item_creation.md) | CRAFT route for `yuanxian:` item work: skill-backed Item Contract, item-kind classification, atomic GenOps roles for Java registration, assets/data resources, validation, docs, regression, and human verdict state; see-also change spec `mod-item-pipeline` and `genops`. |
| 23 | [Ganlan Stilted-House Reference Slice](23_ganlan_reference_slice.md) | Second implemented external-reference-driven generated output: `candidate_005` Ganlan / 干栏式 grammar becomes original `ganlan_stilted_house_001..002` resources with raised living floor, support posts, open underside, veranda entry, deep-eave gable roof, wet-ground context, and an owner-accepted narrow visual slice; see-also change spec `add-ganlan-stilted-house`, `settlement-group`, `form-registry`, `resource-export`, and `validation`. |
| 24 | [Pagoda Landmark Rebuild](24_pagoda_landmark_rebuild.md) | Rebuilt `pagoda_001..003` as deterministic five/five/seven-storey cultivation landmarks with independent storey eaves, stepped taper, bounded ground colonnades, pyramidal crowns, taller finials, expanded footprint mirrors, and pending owner visual verdict; see-also `vertical-landmark`, `cultivation-massing-grammar`, and `validation`. |
| 26 | [Custom Entities](26_custom_entities.md) | First complete custom-entity slice: vanilla-route `yuanxian:simple_fox`, Entity Contract, side-safe renderer, spawn egg/data resources, paired natural spawning, deterministic 48x32 UV evidence, validators, and manual visual handoff; see-also change `add-simple-fox-entity`. |
| 27 | [Rideable Flying Sword](27_rideable_flying_sword.md) | 四档飞剑、升档、祭炼、唤剑判定与服务器权威的单人载具：输入、归属、碰撞飞行、物品暂存归还和模型归属。 |
| 28 | [Cultivation Core Foundation](28_cultivation_core.md) | Historical v1 foundation and current shared invariants: synced definition registries, immutable player profiles, Data Attachment persistence, owning-client snapshots, administrator commands, validation, and explicit manual lifecycle handoff; profile v3 and playable-loop behavior are in note 30, profile v4, the school and heritage registries, the core-technique command, and (0.38.0) the technique `study` field and `manual`/`miji` command in note 41. |
| 29 | [Cultivation Initiation Ritual](29_cultivation_initiation_ritual.md) | Implemented two-step initiation: deterministic datapack-weighted spiritual-root awakening followed by definition-gated `basic_breathing` inheritance, exposed through two independent steles and eight English/pinyin command routes, with root-first awakening/fate UI on testing-stele use (note 48); see-also `cultivation-initiation-ritual` and the affected cultivation baseline specs. |
| 30 | [Cultivation Playable Loop](30_cultivation_playable_loop.md) | 0.100.1 人物盘坐调息、旁观者 epoch 同步、连续膝肘与装备变形。 First playable loop: spirit-stone ore, profile v3 affinity/lifespan, shared calendar, server-authoritative key and H-tab controls, ten-tick progress followed by affinity-paced stability consolidation, direct stone costs, and deterministic half-retention advancement through Golden Core late (0.48.0; full chain, data-driven terminal and statistics aliases), plus (0.38.0) the STUDY meditation mode for technique manuals; see-also the five foundation changes and `revise-cultivation-affinity-meditation-ui`. |
| 31 | [游戏内指南与 JEI](31_guideme_cultivation_guide.md) | 中文页面树、动态按键、物品与生成配方引用校验；JEI 装备成器和七类工位配方读取实际规则，物品信息指路到采集、凝晶和常见交易。 |
| 32 | [PAL Sword Combat Integration](32_pal_combat_integration.md) | Audited PAL 1.1.4 local-jar identity/API/license/resource/side contract and the staged Qingfeng Sword combat architecture: separate preference attachment, input-only networking, five server-owned moves, swept hit volumes, explicit damage hooks, and Gate A/B/C evidence boundaries, plus the 0.27.1 first-person arm (fist, wrist, lag) and generated 3D sword model with its geometry contract; see-also `player-animation-integration`, `sword-combat-foundation`, `resource-export`, and `validation` in change `add-sword-combat-foundation`. |
| 33 | [Combat Framework Comparison (Combat Lab)](33_combat_framework_comparison.md) | Record of the 2026-09-29 to 2026-10-01 out-of-repository comparison of self-developed Qingfeng combat, Better Combat, and Epic Fight: the owner's direction and verdict quotes, per-framework findings, coexistence conflicts, licences, capture biases, lab tooling, scale-up estimates, and where the local copy of the lab material lives; see-also [32_pal_combat_integration.md](32_pal_combat_integration.md) and `sword-combat-foundation` in change `add-sword-combat-foundation`. |
| 34 | [Combat Data and Capture Tooling](34_combat_data_and_capture.md) | 0.171.0 五境 132 招的动作、特效资产生成与服务端分段判定。0.28.0 combat infrastructure: bundled style and weapon data under `data/yuanxian/combat/`, the style registry keyed by held item, the data-checking validator and shared `tools/combat_data.py` reader, the third-person freeze probe, and the in-repository `tools/combat_capture/` workflow; see-also [32_pal_combat_integration.md](32_pal_combat_integration.md), [33_combat_framework_comparison.md](33_combat_framework_comparison.md), and the `combat-style-data`, `combat-data-validation`, and `combat-capture-tooling` specs. |
| 35 | [Lingxiao Spear](35_lingxiao_spear.md) | 0.29.0 second combat weapon `yuanxian:lingxiao_spear` (style `basic_spear`) as the validation of the 0.28.0 data infrastructure: where each spear fact lives, two-handed third-person poses and the first-person off-hand arm (`rig.off_hand`), the contract's `off_hand_grip_center` and `trail`, the hit-sample rules (tick order, per-tick counts, cut reach), the client combat clock, one stop per action, the durability-only re-equip rule, regeneration and offline preview tools, the final capture evidence, and the findings (held, extended, latent defects fixed for the sword too or left as is, remaining limits, next steps); see-also [34_combat_data_and_capture.md](34_combat_data_and_capture.md), [32_pal_combat_integration.md](32_pal_combat_integration.md), and change `add-lingxiao-spear` (`lingxiao-spear-weapon` plus deltas to the three combat specs). |
| 36 | [New Combat Weapon Playbook](36_new_combat_weapon.md) | 0.30.0 procedure for a third or later combat weapon in 22 numbered steps (choose, scaffold, item contract and registration, tag, model generator and geometry contract, weapon and style data, names, hit samples, third-person poses, first-person rig, parity golden, validator pins, tests, release-gate step, README, offline preview, candidate sheets, capture, owner review, release), the step ids `tools/new_combat_weapon.py` `scaffold` and `progress` use, and the 2026-10-03 rehearsal; see-also [34_combat_data_and_capture.md](34_combat_data_and_capture.md) and [35_lingxiao_spear.md](35_lingxiao_spear.md). |
| 37 | [Cultivation Panel](37_cultivation_panel.md) | 0.257.0 六页新面板与两套皮肤；以下为旧面板记录：0.139.3 H 城镇地图与建筑追踪；0.100.2 行迹；0.79.0 水墨主题与清晰字体、四大类功法图标格、六个绝技原画／其余大类共用图标、品阶颜色及固定六键分配；修炼内景／流转继续由服务器状态驱动。 |
| 38 | [Hostile Beasts](38_hostile_beasts.md) | 0.33.0 beast framework and first beast `yuanxian:demon_wolf` (妖狼): where each fact lives (data file, subclass, registration, generated art, contract), the schema-1 move data and its invariants, the server move runtime (selection, aim lock, lunge, oriented hit box), stagger immunity through `StaggerResistant`, synced move tick and client clips, the generic renderer and model loaders, `tools/beastgen` ownership of the four art files, debug commands and capture, how to add a second beast, validation, and what is not verified; see-also `hostile-beast-runtime`, `custom-entity-runtime`, `combat-style-data`, `combat-capture-tooling`. |
| 39 | [Humanoid NPCs](39_humanoid_npcs.md) | 0.91.5 所有自动出生入口统一保留组合、命簿全境界稳定选款；0.91.4-fix1 裤型加宽；男修五脸五发型四衣装、100 组合；女修 72 组合、稳定人物选择、旧 Look/Colours 兼容与局部云端入口；0.34.0 NPC framework and first NPC `yuanxian:cultivator` (修仙者), a body without a disposition: where each fact lives, how the layered look is built (half-size units through the model's optional `scale`, a cube per garment layer, cut-out shells, per-texel shading with baked cast shadows), `NpcEntity` and the generic renderer and model, the planted-foot walk rate, `tools/npcgen` ownership of the three art files, the `npc` capture, how to add a second NPC or a recolour, the 0.41.0 looks (`DATA_LOOK`, per-look files and layers, `tools/npcgen/humanoid.py`, the two female looks, avatar look by gender and realm, `npc --look`, the comparison page), what a friend or foe design builds on, validation, and what is not verified; see-also `humanoid-npc-runtime`, `hostile-beast-runtime`, `custom-entity-runtime`, `combat-capture-tooling`. |
| 40 | [World Simulation](40_world_sim.md) | 0.35.0 world ledger (世界模拟 / 命簿) of sects and named cultivators, the only authority, with avatars (化身) and sect compounds (山门) as its projections: the pure core and its facade, the data files under `data/yuanxian/world_sim/` (eight since 0.43.0), 启元 dating and per-year rates, the daily settlement (mechanic → class → `rules.json` section), hash-derived randomness and the canonical save payload, the runtime (genesis once per world, one settled day per calendar day, catch-up cap, pause without catch-up, fixed tier), `/yuanxian world` commands and config, rumors (江湖传闻), the offline CLI and chronicle report, the validator, the tests and pinned health bands, the headless evidence script, building a sect's compound at its ledger gate (`/yuanxian world sect <id> build [here]`), the open courtyard ground, cultivator avatars (never saved, invulnerable, projected while a player is near), their evidence, the 0.36.0 in-game panel (天下: query kinds and snapshot sections, caps, client and server throttles, protocol 8), the 0.37.0 sect heritages (传承: genesis, lost pool, rekindling, the `lost_heritage` fortune, save format 2), the 0.41.0 player records and framed gate realization (save format 3, `sim.runtime.player`, details in [43](43_player_sect_entry.md)), and known limits; see-also `region-runtime-binding`, `cultivation-lifespan-calendar`, `humanoid-npc-runtime`, `sect-compound-realization`. |
| 41 | [Technique System](41_technique_system.md) | 0.37.0 功法/流派/传承, first phase: the catalogue source tables and `tools/gen_technique_catalogue.py` (what it owns, `--check` gate step), the 129 generated techniques, four schools and three heritages, the `yuanxian:school` and `yuanxian:heritage` registries and the extended technique JSON (`school`, `lineage.previous`, category-matched `effects`), profile v4 with the running core technique, `CultivationService.switchCoreTechnique` and its 散功 rule, the meditation progress factor read from `world_sim/rules.json`, the switch payload (protocol 10) and `core`/`xinfa` command, the grouped 功法 page and `MeridianRoute`, ledger heritages (genesis, lost pool, rekindling, the `lost_heritage` fortune, save format 2), the 0.38.0 technique manuals (秘籍: 16 items with technique and comprehension components, validity, tooltip, creative variants, generated art, `manual`/`miji` command) and studying them (研读: start checks, settlement, gates, stop reasons, study status, protocol 11), validation, and what is not implemented yet (movement runtime since 0.40.0: [42](42_movement_dodge.md)); see-also `cultivation-definition-registries`, `cultivation-player-profile`, `cultivation-state-synchronization`, `cultivation-debug-commands`, `cultivation-meditation`, `cultivation-core-validation`. |
| 42 | [闪身、护身与韧性](42_movement_dodge.md) | 0.217.0：韧性分档与逐招削韧、失衡、闪身暂停与续招、完美闪避判定影、空闪和踏风步、独立护身栏、五行护体与修士防守。 |
| 43 | [Player Sect Entry](43_player_sect_entry.md) | 0.125.0[宗门贡献、琳琅阁和江湖任务](../features/sect-merit-jianghu-reputation.md)； 0.123.0[三级宗门、月供奉和长老考核](../features/sect-tiers-and-stipends.md)； 0.156.0：六类三级十八套宗门、分段地貌、山门支路及同源设施坐标； 0.41.0 拜入宗门, slice 1: the player's ledger record (`PlayerMember`, never a person, save format 3 with `player_members`), the `player` section of `rules.json`, the admission order and its refusal reasons, join, leave, standings (交情) and the rejoin cooldown, the forced admin join, the yearly review (outer → inner → elder) and a destroyed sect turning the player rogue, the `player_*` events, the derived gate steward (守山执事: selection, cell, name tag, `DATA_LEDGER_ROLE`), the server-authoritative dialogue (two payloads, protocol 13, checks, scenes, `SectDialogueKeys`, `SECT_DIALOGUE`/`SECT_ENTRY` lines), the 我的宗门 card and gate bearings, the `world sect <id> join|leave`, `world player` and `world gates` commands, framed gate realization near a player (P4-lite `GateRealizer`: candidates, chunk tickets, clips, `GATE_REALIZE` lines, failure and rollback), the headless evidence script, the 0.42.0 scripture hall (经架 block and placement, borrowable list by rank, borrow checks and `player_borrow`, payloads and protocol 14, `SCRIPTURE_*` lines, `rank` and `shelves` commands, exclusive heritages), the 0.43.0 sect tasks and apprenticeship (`sect_tasks.json`, the yearly offer and its rng, accept/progress/turn-in order, patrol/tribute/courier hooks, `SECT_TASK` lines, apprenticeship and master loss, the meditation guidance factor, protocol 15), the 0.44.0 world response (sect news to members anywhere, `SECT_NEWS`, hostile gates at war or below the standing bar, admin `war` and `destroy`) and a real P4 (worldgen placement) assessment, tests, and open owner decisions; no spec; see-also `humanoid-npc-runtime`, `sect-compound-realization`. |
| 44 | [Portraits](44_portraits.md) | 0.45.0 命簿人物像素头像: 64×64 anime busts composed from hand-drawn part maps (`tools/portraitgen`: roles grid, per-module parts, person → `Choice`, palette, export of 172 role maps + manifest, the replay that is the Java spec, goldens and parity vectors), the Java side (`PortraitSpec` 13-byte wire form, `PortraitAssign`, `PortraitPalette`, `PortraitMaps`, `PortraitComposer`, client `PortraitTextures` cache), the spec on `PersonSummary` and in `SectDialoguePayload`, the dialogue and 天下 placements, the preview page and Artifact, and the rules that are not obvious (context-keyed stamps, `clears_face`, the approved sample as regression anchor); no spec; see-also `docs/portrait-java-contract.md`, [39](39_humanoid_npcs.md), [40](40_world_sim.md). |
| 45 | [Spiritual Power and Sword Qi](45_spiritual_power_sword_qi.md) | 0.46.0 bounded power and the first active sword skill, service-owned recovery and spending, empty charge/release intents, public sect manual learning, mapped-input capture without DevBridge, measured test timings, and separate owner acceptance; see-also `spiritual-power-pool`, `sword-qi-technique`, `combat-capture-tooling`, and `validation`. |
| 46 | [Modal Test Runner](46_modal_test_runner.md) | One-Sandbox release/runtime and independent diagnostic cases (0.52.1); Optional on-demand fixed-commit cloud tests, explicit dependency/bootstrap hashes, bounded lifecycle and cleanup, dependency-only cache, phase timings and separate local/cloud/owner verdicts; see-also `modal-test-runner`. |
| 48 | [Innate Fates](48_innate_fates.md) | 开局技艺三天赋、玩家自由选配与 NPC 出生抽取、当前天命目录、测灵碑选择、独立持久状态、服务器效果、流派选择与研读和熟练奖励、H 觉醒、续选与确认结果。 |
| 47 | [Realm Statistics and Wilderness](47_realm_stats_wilderness.md) | 0.112.2 原版敌对生成权重系数与无境界下限、新怪最低炼气一层；玩家生命比例条与固定 HUD 布局、境界属性、护甲减伤和地区出生范围。 |
| 49 | [炼丹](49_alchemy.md) | 永久丹方、逐颗正态成败与四品、难度等级、三药槽和四格出丹；筑基／补基丹多版本、冻结批次与完整扣料。 |
| 50 | [技艺资质](50_crafting_aptitudes.md) | 三项可培养资质、确认天赋后的固定贡献生成、奇才与土块、只读技艺页；炼丹／炼器共用正态品质，制符保留原规则。 |
| 51 | [Spirit Farming](51_spirit_farming.md) | Permanent spirit-only soil, six existing herbs as planting/harvest items, three growth stages and authored 3D models/loot. |
| 52 | [Danxia Ruins](52_danxia_ruins.md) | Natural ruined monastery, herb garden and underground archive, shared persistent array choice, structure guardians, generated resources and focused cloud evidence. |
| 53 | [Combat Ruins and Demon Lure Pearl](53_combat_ruins.md) | Native garrison route and sunken sanctuary waves, bound guardian death receipts, sealed shared caches and focused cloud evidence. |
| 54 | [锻器工坊](54_forging.md) | 八州铁匠铺、工位取放与持锤操作；点数成形、分级锤与熟练度、普通鼎自动制作、加热窑、六柄组装与辅助火；精确材料暂存与续炼；实体锻台真实库存、淬火水槽、工位互斥与双人旁观；阶段保存、器物历练、有限锻炼、工具／玄铁甲与炼灵、独立工位界面与字形、鼎外炼灵动效与真实炉次、云端证据。 |
| 55 | [修仙大陆生成](55_seeded_worldplan.md) | 六档并列州序与东荒按月恢复群落、分档千机阁署区、中州城内总舵与组合动效、连续州官道及魔域两处关隘；当前 V11/v4 默认七府城市、作者布局、原尺寸构件、地块院落门路；八省城官道随区块生成、路网缓存、正式关隘与共享路口；25 处传送亭台和可选 Waystones 石碑。 |
| 56 | [NPC Semi-autonomy](56_npc_semi_autonomy.md) | 0.60.0 first town-life slice: every-player social identity, persistent resident plans and supplies, Yunshan place adapters, one avatar authority, observed/cold execution, save v4 and owner test handoff. |
| 57 | [NPC Sword Combat](57_npc_sword_combat.md) | 0.63.0 shared basic sword executor, neutral self-defence and retreat, common avatar leases, persistent losses and attributed deaths, life suspension, retargeted NPC animations and late-observer snapshots; scoped Modal evidence. |
| 58 | [药铺交易与城镇商业](58_yunshan_living_city.md) | 0.125.0[江湖声望解锁](../features/sect-merit-jianghu-reputation.md)； 0.112.1 基础丹药按品质收购转售、六味药材有限售卖与七日补货；V8 八城独立登记、库存及资金隔离，原云山商业说明和历史证据。 |
| 59 | [Spirit Stone Bag](59_spirit_stone_bag.md) | 无上限 BigInteger 账本、旧袋迁移、下中上三品级、主动百倍兑换与拆分、原子支付、饰品来源接口及 Waystones 灵石支付、大境界与路程计费。 |
| 60 | [Vanilla Exploration and Town Guide](60_vanilla_exploration.md) | Unified location advice, regional/Nether encounters, finite vanilla exploration rewards, Nether crafting alternative, per-player town-guide progression and saved guide identity. |
| 61 | [Thunderhorn Tiger](61_thunder_tiger.md) | Grey-white multipart lair boss, fixed encounter realm, server-owned moves and persistent horn break, native single-boss lairs, generated support resources, and explicit pending runtime/player acceptance. |
| 62 | [三档聚灵阵](62_spirit_gathering_array.md) | 四方阵、四座莲台、四门四灯；分级燃料与持久余能、逐人加成、旧阵补齐、同源分层蓝图及定向云端验证。 |
| 63 | [阡镇故事地点蓝图](63_qianzhen_blueprints.md) | 《灯尽之前》六处独立 authored 地点、剧情锚点、步行动线、NBT / SCHEM 双路回读、离线剖切预览与尚未接入的运行时范围。 |
| 64 | [阡镇第一章与剧情人物](64_qianzhen_story.md) | 旧调查链兼容、学徒任务优化、命簿剧情角色、对话授权与目标追踪。 |
| 65 | [湾口台地集](65_bay_terraces.md) | 围场坡巷聚落、普通世界自然结构、修仙大陆 V5 统一选址与避让、区块归属及冻结资源。 |
| 66 | [第一章阡镇聚落](66_qianzhen_region.md) | 第一章六处建筑与原路接入 V6 西漠规划、切片生成、空间避让、旧档冻结及剧情未绑定边界。 |
| 67 | [第一章个人秘境](67_qianzhen_personal_realm.md) | UUID 独立维度、个人场景与命簿人物、出入恢复、权限边界和 V7 主世界兼容。 |
| 68 | [NPC 药业职业](68_npc_herbal_professions.md) | 药童、灵植师、炼丹师的独立技艺、分类原料、近场真实耕作与有限生产；药铺伙计只交易，旧档迁移与显式岗位登记。 |
| 69 | [功法成长样例](69_technique_growth_sample.md) | 四门真实功法的五阶段修习、互斥参悟、青帝木脉承接、旧法学习帮助、轻量活卷 UI 与固定源 Colab 检查。 |
| 70 | [装备制作基础与玄铁甲](70_equipment_authoring.md) | 五境十五套衣甲与锭的模型接入、同源三角网格／透明动效与创造栏试穿；旧玄铁甲 authored 目录、宽／细臂、UV／OBJ、实体工具与同源器坯。 |
| 71 | [州城居民与首城入门](71_capital_opening.md) | 八座州城各自的向导、客栈、药铺和铁匠，出生城的试种和吐纳教学。[普通镇民计划](../features/previews/capital-townsfolk-plan.html)尚未实装。 |
| 72 | [储物袋](../features/storage-bags.md) | 材料、通用和秘籍三类五档，合法掉落自动入袋、材料标签增补、按箱子已有材料卸货和炼器扩容。 |
| 73 | [增量构建与云端作业](73_incremental_build.md) | 完整 JAR、分端安装包、独立分包测试、[整合包调整](../features/yuanxian-content-packs.md)、分城缓存、固定源回执与断线恢复。 |

[八州十六组群系、原版竞争权重与代表生物](../features/provincial-biomes.md)。

三汊潮滩与赤砾风槽的[群系、选址和首领遭遇](../features/biome-encounters.md)。

Test evidence: [Historical Modal runner verification](../testing/2026-10-14-modal-test-runner.md); [2026-10-14 spiritual power and sword qi environment/timings](../testing/2026-10-14-spiritual-power.md).

Topic notes: [Plaque Frame Brief](plaque-frame-brief.md), [Plaque Inscription Style](plaque-inscription-style.md). Reference material under [`references/`](references/), [`style_guides/`](style_guides/), [`examples/`](examples/).

修行进度与 FTB 任务书：[进度条件、任务书源文件和安装方法](../features/journey-and-quest-book.md)。

洲域与城镇入场报幕：[居中洲名、竖排城名、进入确认与重复冷却](../features/region-entry.md)。


宗门师承（0.259.0）：[拜师、同境试招、传法与托付](43_player_sect_entry.md)，[H 面板与人物详情](37_cultivation_panel.md)。

资质点数与六类培养：[五行、兵器、技艺、NPC 数值与使用入口](../features/aptitude-points.md)。

共享语言资源：[反复出现的键顺序漂移、保序合并和构建校验](../features/language-resource-generation.md)。

运行时资源瘦身：[建筑共享几何、宗门柱剖面、省城切片横排、炼器 OBJ 分量和标准资源包读取](../features/runtime-resource-packing.md)。

[源仙 0.209.0 的 JAR 外置与整合包拆分调查](../features/yuanxian-content-split-20261220.md)：[交互报告](https://assets.ishiki333hhh.win/previews/yuanxian-content-split-20261220/index.html)可查文件归属和九次更新的变动范围。0.210.0 提供完整 JAR 和分包版，详见[安装及覆盖目录](../features/yuanxian-content-packs.md)和[局部构建与测试](73_incremental_build.md)。

灵膳与厨房：[十道灵膳、切配与砖灶接料](../../guidebook/getting_started/kitchen.md)。数值与配方由厨房规则供运行时和资源生成器共用。

本地物流：[传输管与物流接口](../../guidebook/getting_started/logistics.md)。动态管形、外壳及插件资源由 `tools/logistics` 生成。服务端沿已加载的相邻管网查询设备面的物品能力，过滤插件使接口上的规则生效，暂未交付的堆叠保存在抽取的接口中。

机关傀儡：[玩家操作](../../guidebook/getting_started/logistics.md#机关傀儡)。工单由 `golem/WorkshopGolem` 排程，投入和待交付物由两类炉阵的 `GolemFurnace` 保存。工具柄规格及升阶费用见 `data/yuanxian/workshop_golem/rules.json`。三款四阶共用生产逻辑。造型入口为 [model.cjs](../../tools/workshop_golem/model.cjs)，[motion.cjs](../../tools/workshop_golem/motion.cjs) 按各款骨骼计算动作，运行 [generate.py](../../tools/workshop_golem/generate.py) 导出模型、图集和动作曲线。

乾坤阵：[搭建和扩建](../../guidebook/getting_started/alchemy_array.md#用终端搭建乾坤阵)。搭建终端按相连的阵段生成蓝图，服务端登记阵段及核心归属。

多方块自动化与经济定位：[讨论前提、聚灵阵与工坊分工、对外订单和待逐项设计清单](../features/automation-economy-brief.md)。药铺收购见[初期收购方案](https://assets.ishiki333hhh.win/previews/early-herb-procurement/index.html)和[州城多订单评审](https://assets.ishiki333hhh.win/previews/early-herb-procurement/orders.html)。评审网页[源文件](../features/previews/provincial-procurement-review.html)含补位、期限及价格试算。[药铺柜台交互样机](https://assets.ishiki333hhh.win/previews/early-herb-procurement/pharmacy-counter.html)展示买入、卖出和交单，[源文件](../features/previews/pharmacy-counter.html)。

武器与穿戴装备定价提案：[独立试算网页](https://assets.ishiki333hhh.win/previews/forged-equipment-pricing/index.html)与[网页源文件](../features/previews/forged-equipment-pricing.html)，列出现有成品的原料参考成本、按品质及耐久的报价，以及[铁匠铺订单](https://assets.ishiki333hhh.win/previews/forged-equipment-pricing/index.html#orders)的种类、批量、期限和货款。

武器与工具本体特性提案：[按物品查看具体规则](https://assets.ishiki333hhh.win/previews/weapon-tool-traits/index.html)，覆盖源仙的战斗兵器、法器、镐斧铲锄和专用器物。[提案源文件](../features/previews/weapon-tool-traits.html)逐件写明效果条件、数值、状态期限及实物结算。

炼器配方改稿：[去掉配方中的灵石](https://assets.ishiki333hhh.win/previews/forged-equipment-pricing/index.html#recipes)，可对比白青灵金、日魄乌金的新旧炉方和成品价格。

工坊实装（0.222.0）：[操作入口](../../README.md#工坊流水线02220)；[工单、库存和设备](../../src/main/java/com/example/yuanxian/industry)、[工序和消耗](../../src/main/resources/data/yuanxian/forging/industry.json)、[材阶与采掘等级](../../src/main/resources/data/yuanxian/forging/material_grades.json)、[工坊报价](../../src/main/resources/data/yuanxian/forging/industry_trade.json)。制造资源由 `tools/gen_forging_assets.py` 输出，州城装备订单基价依新炉方折算。下方两份文稿保留讨论时的数值和例子，江湖榜换货和旧坊任务未确认，不在本版内容中。

[工坊产线与装备材阶](https://assets.ishiki333hhh.win/previews/ingot-production-20261223/)是设计稿，列出六种新设备与现有工位的配方分工，可[对照精简前后八张订单的工期](https://assets.ishiki333hhh.win/previews/ingot-production-20261223/#compare)。[五境十五套装备数值](https://assets.ishiki333hhh.win/previews/ingot-production-20261223/#gear)以玄铁剑 6 攻、太虚无相剑 27 攻为两端，可查看 166 件装备的基础属性、特性及升档数值。[网页源文件](../features/previews/ingot-production-20261223.html)含五境定阶件、联产、五行供能和排程推演。

[工业改造方案：洞天八器](https://assets.ishiki333hhh.win/previews/industry-rework-20270102/)是提案，游戏未改。玩家去各州收一次天象装进阵眼，回自己的洞天立起对应的设备（地火鼎、寒风轮、叠潮漏、引雷塔、养剑木、悬瀑璧、鸣晶钟、聚阳仪），坯子依次过几台，先后决定兵器的本事；工坊只在洞天，不加载远处区块。物流：坯子带路条，由纸鹤从乾坤阵一台一台送，没到时辰就在候架排队，成品送到玩家手上；散料照旧走传输管。页面有六段三维演示、自选设备顺序、按设备数量算日产的小工具和八台设备一览。[网页源文件](../features/previews/industry-rework-20270102/)里 `devices.js` 是设备、纸鹤和候架的造型，`kit.js` 是造型工具和材质，`rules.js` 是时辰和产量数值，`build.py` 打包现有贴图和模型。

[炼器委托与工坊包建](https://assets.ishiki333hhh.win/previews/workshop-commission-20261223/)讨论不自搭产线的玩法，比较按件代工、任务换货、以产抵款、留城托管和上门安装。[网页源文件](../features/previews/workshop-commission-20261223.html)含六机稿的十五种锭、八张工单和独立费用试算，均为提案。

[州城药铺与炼器交易](../features/herb-and-forge-commerce-preparation.md)记录 0.190.0 的订单、限购、报价和器物特性入口，也保留此前的配方备忘。

[城镇与宗门供货声誉及高级物资功法解锁设计](../features/supply-reputation-unlocks.md)记录 0.191.0 的八城统一商行信誉 0–20 档（`5 境界 × 4 品质` 交错排列，上境天阶高于下境黄阶）、八城四阶特供货架、天衡殿按 `tierOf(r, g)` 准入与定向寻书，以及分宗 4 档/总舵 8 档/主宗 12 档月度分批采购、细化琳琅阁和外宗客卿传法。

[灵石用途拓展与高阶炉鼎注灵方案](../features/spirit-stone-expansion-plan.md)记录 2026-12-05 玩家侧灵石消耗方向，以及金丹起丹炉阵/玄枢鼎灵石供能拓展模块的三层搭配、纯 1:1 平加定价规则与装备注灵数值表（设计提案，尚未实现）。

[全功法通用成长与长期使用方案](../features/technique-universal-growth-plan.md)记录 2026-12-07 面向全目录 381 门功法的五阶段修习、主动招式圆满时解锁的四类派生、主动招式与身法的随境升炼、三栏心法的传承衔接，以及 H 菜单「修习」页的规则与代码入口。

[兵器招式圆满派生方案](../features/weapon-technique-mastery-variants.md)列出剑、枪、拳套在四种招式样式下的派生参数、61 门兵器招式的归属，以及遗迹功法和配套法器的结算规则。

[生命恢复机制](../features/health-recovery-rework-plan.md)记录 0.196.2 取消辟谷期脱战自动缓回后，打坐调息、睡床过夜、客栈疗养和丹药的规则与实现入口。

小阶段破境丹药与服丹突破：[五种境界丹药、十处进阶、丹炉与炉阵档位](../features/stage-breakthrough-pills-plan.md)。

空间法阵：[阵台成型与灵石补给](../../guidebook/getting_started/space_array.md)。阵台位置规则来自 `data/yuanxian/space_array/pattern.json`，公共灵石接口自身暂存灵石，阵枢只取成型结构中唯一归属的接口库存。

## Technical contracts and maintenance

See [contracts/README.md](../contracts/README.md) for the eight topic documents
and retained capability anchors. [OpenSpec cleanup](../maintenance/openspec-cleanup.md)
records the consolidation and historical source. New KB notes belong in the table
above and link the relevant contract. Update only affected documentation.

高级武技与三修战法：[原六招与三门锁定剑诀、身法逐段化解、技能绑定与验证范围](../features/advanced-weapon-arts.md)。

[修行战斗锁敌、出手方向与追踪](../features/combat-target-lock.md)记录玩家控制、所有招式的目标配置与服务器命中规则。

0.242.0 的战斗走位见[修士决策与追空](39_humanoid_npcs.md#修士的战斗走位)和[妖兽变招与特殊战场](38_hostile_beasts.md#妖兽变招与特殊战场)。[原方案](../features/previews/enemy-mobility-plan-20261226.html)和[在线设计页](https://assets.ishiki333hhh.win/previews/enemy-mobility-plan-20261226/)保留六组交手演示、48 种普通敌人和 10 名独立首领的设计依据及 115 个原招槽的时点。演示沿用设计时的模拟画面。

[闪身、护身与韧性](42_movement_dodge.md)随 0.217.0 实装。[玩家指南](../../guidebook/getting_started/movement.md)列出六门闪身、十三门护身的用法与黄阶秘籍配方。[原设计页](../features/previews/movement-combat-20261222.html)和[在线推演](https://assets.ishiki333hhh.win/previews/movement-combat-20261222/)保留 0.216.0 的试算；实际惊鸿步补闪后会清除普通闪身冷却。

查看境界：[炼气后潜行批量观察、头顶显示与修为精度](../features/observation.md)。

[12 月 19 日玩法调整](../features/playtest-adjustments-2026-12-19.md)记录州城景观树、观察精度、琳琅阁现货、街巷踏步、修补主材和回风剑阵的改动与实机复核方法。

凝元果树与完整木材家族：[三境野树与守兽、取芽、育苗、嫁接、采果及木材件](../features/ningyuan-tree.md)，灵土入口见 KB51。

淬体：[药浴、四处十五层、加成接入点与浴桶资源归属](../features/body-tempering.md)。

五行法修基础：[五系独立招式、成长、秘籍与技能栏](../features/elemental-arts.md)。

境界绝技：[炼气与筑基十八招](../../guidebook/getting_started/early_realm_arts.md)，[金丹十六招](../../guidebook/getting_started/golden_core_arts.md)，[元婴与化神三十二招](../../guidebook/getting_started/ascendant_arts.md)。

野外敌人与战利品：[六种普通敌人、野外邪修、战备丹药、互斥炼器专长与实际验收边界](../features/wilderness-roster.md)。

四组遗迹传承：[游剑妖、照影妖、吞火蟾、守碑石灵与秘籍、器物、原生遗迹](../features/legacy-encounters.md)。

御剑、符箓与渡劫：[四档飞剑、祭炼与耗灵飞行](../features/flying-sword-demo.md)、[制符资质、拓符阵、归府符、回城符与闪回符](../features/talismans.md)、[正式金丹雷劫](../features/tribulation.md)。飞剑入口亦见 KB27，资质见 KB50，金丹突破见 KB30。

委托秘境：[六张地图的空间、作者输入与预览](../features/quest-realms-maps.md)、[五关战斗与一关纯解谜的完整玩法设计](../features/quest-realms-gameplay.md)、[保留的书院复玩方案与纯战斗候选](../features/quest-realms-candidates.md)、[山寨清剿与兽巢讨伐的完整关卡模型](../features/combat-quest-models.md)。两张纯战斗图从0.131.0起接入[江湖榜远征、地区境界、光照与有限刷怪](../features/combat-quest-runtime.md)，其余六图尚未接入。[0.131.0原生检查记录](../testing/2026-11-14-combat-quest-runtime.md)记录固定源与失败修复。既有主世界战斗遗迹见KB53。

地域行尸与骸弓：[18 款、攻击时点、地域出生与资源归属](../features/regional-undead.md)。

修士与怪物选敌：[新亡灵主动寻找修士、原版村民目标适配与自然选敌验证](../features/cultivator-hostility.md)。

矿场与矿口：[城郊矿场、东荒天然洞厅分档选址与入矿符补领、各州天然矿口](../features/starter-mine.md)。

灰瓦庭院庄园：[独立参考蓝图、原版方块预览与 SCHEM/NBT 导出](../../tools/player_estates/README.md)；[中州西坡正式生成、门口管家、购房和产权禁入](../features/estate-purchase.md)。

中州庄园选址：[民居撤并、生活巷绕行与候选比较](../../tools/player_estates/README.md#中州选址草案)；西坡中段已选定，原平底方案不满足既有整地限制。

西坡中段已选定：[31 栋民居范围与分台地建筑样稿](../../tools/player_estates/README.md#已选定的西坡中段与分台地样稿)；实际方块预览与试放蓝图独立交付，未接入正式中州或玩家存档。

修炼属性加值与正式突破品质：[基础数表、防御公式、存档、H 内视入口与验证边界](../features/additive-cultivation-stats.md)。

金刚灵体与凤凰灵体：[身体属性加值、金刚分类适应、凤凰火种和余烬、离线与重启](../features/spirit-bodies.md)。

长生道胎：[寿元上限、按境界的年度累加、半点结算和保存](../features/everlasting-embryo.md)。

东荒生态群落：[巢穴、巡猎与巡逻、群体冲突和按月恢复](../features/east-wilderness.md)。

八州古迹：[每州两套塔院、古陵和山寨的选址、古陵换室与守灯配对、分房战斗、同行、原版箱战利品与个人奖励](../features/provincial-dungeons.md)。江湖榜战斗秘境的分轮布局与恢复见[每轮布局](../features/combat-quest-runtime.md#每轮布局)。

野外行旅与观光：[二十九种小结构、树屋与破庙铺位、冰封旧渡和熔沟铁索桥的选址、个人奖励箱和功法残卷](../features/wilderness-landmarks.md)。

怪物掉落：[默认随模组更新、显式外置覆盖、管理员热重载、场景条件与查询导出](../features/monster-drops.md)。[源仙工作台](../../tools/drop_workbench/README.md)可编辑统一掉落表、查阅功法效果与学习条件、[分段回看招式](https://assets.ishiki333hhh.win/drop-workbench/#previews)，也可查询[天命词条](https://assets.ishiki333hhh.win/drop-workbench/#fates)的点数和效果，在[装备图鉴](https://assets.ishiki333hhh.win/drop-workbench/#equipment)里查看模型和各档品质的属性。

源仙名称与指令：[正式显示名、统一名称输入、完整与快捷命令入口及权限](../features/yuanxian-name.md)。

妖兽材料与回收：[三类材料、境界与稀有度、统一掉落配置及铁匠持续收购](../features/beast-materials.md)。

[州城与街市的改造方向、进度和待办](../design/provincial-renovation/2026-12-08/README.md)记录七城的正式布局、街市交易、工作台改稿及八州地标玩法的确认情况。[城门与城主府的营造方块](../design/provincial-renovation/2026-12-08/building-materials.md)记录共用材料、州别用料和配方。

[八州官道与蜀道式山路规划](../features/previews/capital-road-planning-20261220.html)以灵岳南门为例，比较沿崖绕行和预留工程通道，说明怎样用多层栈道、阶楼和桥廊保证必经道路连通。设计目标是普通寻路无结果时仍可建档，尚未实装。[独立查看](https://assets.ishiki333hhh.win/previews/capital-road-planning-20261220/index.html)

千机阁屋顶与城镇地面：[现行建筑和屋面修复](../features/qianji-halls.md)、[七城完整围院与已生成的结构切片](../features/qianji-walled-wards.md)、[早期入城与地面分区草案](../features/qianji-city-layout-study.md)、[七城玩家宅田区域规划](../features/player-land-plan.md)。

玩家住宅模板：[三套月洞风格住宅与恢复的原版水院](../features/player-house-templates.md)，包含同源三维、宅田占地及独立SCHEM/NBT下载，尚未加入游戏选房菜单。

住宅大门：[3×4格净开口的木格双开门设计](../features/player-house-door-study.md)，含开合演示、原版门对照和主屋局部试装，尚未接入游戏。

玩家住宅的[木格双开大门与模板替换](../features/player-house-doors.md)：整件5×5×3、3×4净开口、状态模型与碰撞、服务器联动开合。

月洞水院的[宅居改版草案](../features/moon-courtyard-home.md)：保留原水岸、桥亭、回廊和高低台基，在原空间内增补卧房、厨房与储物；三维可同机位隐藏新增内容对照原版。

NPC住宅的[六套三维设计](../../tools/house_choices/README.md)：主代理与独立上下文 Astra max 各规划三套；六套均已在正式城镇中使用。

[洞天住宅和七城街坊](../features/housing-integration.md)：归府符、共用虚空浮岛、石坪选房与回程、施工存档、城内留地和定居登记。

[七州旧屋的外观和室内改造](../design/seven-city-houses-20261228.md)：0.247.0 在原址重做 180 处旧屋和亭楼、29 处住户院宅与七座千机阁围院的屋面、墙身和陈设。[逐栋看新旧两版](https://assets.ishiki333hhh.win/previews/seven-city-houses-20261228/)或[放回街区看](https://assets.ishiki333hhh.win/previews/seven-city-houses-20261228/town.html#donghuang/inn/after/near)。

[洞天住宅与州城留地设计稿](../design/residences-20261227.md)：[六套住宅和浮岛](https://assets.ishiki333hhh.win/previews/residences-20261227/)、[七座州城与原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/city)。在整城里切换新旧街坊、标出留地；[留地近景](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#beiyuan/ground)可切换七城查看铺面，街坊剖切可逐格查看建材。

[泉驿城的望泉枣](../design/residences-20261227.md#泉驿城的望泉枣)：[沙地试种预览](https://assets.ishiki333hhh.win/previews/sand-tree-20261228/#bark/rust)可切换三种树皮。游戏采用枣红皮，在沙子或红沙上生长，靠近露天水面的一侧挂果。

州城兽潮：[试演、守军、战损与繁荣说明](../features/beast-tide.md)。

八州奇观：[清单与通天之阶设计](../features/world-wonders.md)，网页三维预览和施工数据由 `tools/wonders` 生成，通天之阶 0.235.0 接入中州野外。

0.258.0 [修行节奏调整](../features/progression-pacing-rework.md)：五境修为、破境丹自炼与限购、丹炉和果树、资质来源、潜行碎丹引劫及移除冲关键后的操作。

原版方块贴图：[树、工作方块和野外地面的画图脚本、成品与配套树形](../../tools/texture_pack/README.md)。0.263.0 起内置树木、地表和工作方块三个独立资源包，树形生成见 KB55。
