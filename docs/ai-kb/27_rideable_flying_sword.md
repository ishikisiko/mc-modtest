# 御剑飞行

四档飞剑依次是玄铁 `rideable_flying_sword`、青霄 `azure_cloud_flying_sword`、星河 `xinghe_flying_sword`、太虚 `taixu_flying_sword`，都由 `SwordTier` 枚举。玄铁飞剑通过普通鼎或手工炼器成器，后一档在多方块炼器鼎用前一档改造，品质、附魔和祭炼随物品组件带走。完整入口、诊断字段、生命周期及配置见[御剑飞行](../features/flying-sword-demo.md)。

## 实现归属

| 范围 | 唯一入口 |
|---|---|
| 各档资格、速度、耗灵、升档用料、祭炼格数与每格增幅 | `data/yuanxian/flying_sword/rules.json`；`entity/flight/FlyingSwordRules` 合并档次、祭炼和接灵篆，每次起飞冻结一份 `Flight` |
| 唤剑判定：境界、落脚处、半空、水面、灵力、空间 | `entity/flight/FlyingSwordLaunch`，右键唤剑与太虚接人共用 |
| 升档、祭炼、洗炼 | `forging/SwordForge`；前两项走 `IngotForgeMenu`，洗炼走地火玄鼎的 `LandmarkRecipes` |
| 祭炼层数与格数 | 物品组件 `SWORD_REFINEMENT`、`entity/flight/SwordRefinement` |
| 物品 | `RideableFlyingSwordItem` 只持有档次；渡劫判定调用 `TribulationManager.isActive(ServerPlayer)` |
| 纯飞行算术、身份与回执 | `entity/flight/FlyingSwordFlight`、`FlyingSwordAuthority`、`FlyingSwordEscrow` |
| 服务器移动与实体同步 | `RideableFlyingSwordEntity`；六阶段、服务器位置、碰撞、档次、无保存载具 |
| 真实物品暂存、登录恢复、只读诊断 | `entity/flight/FlyingSwordInventory`、`FlyingSwordEvents` |
| 输入与召回意图 | `FlyingSwordInputFlags`、`FlyingSwordInputPayload`、`FlyingSwordRecallPayload`；协议兼容版本在 `ModPayloads` |
| 自然回灵暂停 | `SpiritualPowerRuntime` 的骑乘检测；不改丹药回灵 |
| 表现 | `FlyingSwordClientInput`、`RideableFlyingSwordRenderer`；不用 PAL 覆盖持剑动作 |
| 四把剑的 OBJ 模型、手持与飞行姿态、图标 | `tools/gen_flying_swords.py` |
| 祭炼特产标签与妖丹标签 | `tools/gen_body_refining.py`，与[淬体](../features/body-tempering.md)共用 |
| 玄铁飞剑制作和器谱 | `forging/rules.json`、`forging/workshop.json`、`world_sim/commerce_rules.json`。锻造阶段及器谱图案从飞剑模型派生，由 `gen_forging_assets.py` 生成 |

## 保持的边界

客户端只传七位按键与空召回请求，不传坐标、速度、所有者或目标实体。服务器由当前 vehicle 推导身份，双层复查 owner/passenger/维度/存活；未新鲜输入中立。普通 `Entity.move` 保留墙面、剑底和玩家头部碰撞，不恢复原版客户端载具坐标权威。未知区块/世界边界前转缓降。岩浆让任何飞剑缓降，水只让玄铁缓降，青霄起贴水不沉。

来源物品飞行时进入玩家持久 escrow；载具不保存，物品完整组件保留。落地、死亡、退出及跨维度通过同一回执一次归还，旧实体不能清理新绑定。高空召回先缓降，不能直接删除摔落；星河、太虚的骑手若能御空，召回时直接转入御空；断线/重启后仅恢复无水平操控的应急下降。没有永久免摔属性，离剑后原版坠落规则恢复。

飞行与自然回灵互斥，丹药保持原恢复服务；低灵先提示并禁催剑，耗尽后只允许短时低速修正，随后零水平下降。创造模式方便模型检查，仍执行 owner/环境/渡劫边界。

## 检查层级

离线资源、Python 定向测试与 Java 语法树检查只能证明各自范围。Java JUnit 源码由父代理在统一 Colab 执行；渡劫接口合并前不独立编译。本模块不启动本地 Gradle、服务器或客户端。站姿、声音、FPS、多人权威和存档/断线行为均需真实输入实机证据，保持 `not_verified`。

相关技术约束：[战斗与实体](../contracts/combat-entities.md#rideable-flying-sword)、[资源](../contracts/assets.md)、[灵力](45_spiritual_power_sword_qi.md)。
