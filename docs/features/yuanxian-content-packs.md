# 源仙的整合包安装和自定义

适用版本：从 0.210.0 起，Minecraft 1.21.1、NeoForge。游戏只加载一个源仙模组。单机玩家和联机客户端用同一份客户端安装包。

## 安装和更新

- 独立使用时，将完整的 `yuanxian-0.210.0.jar` 放入 `mods/`。完整 JAR 自带默认内容，仍可以用下文的目录调整玩法和外观。
- 整合包版将客户端或专服 ZIP 解压到实例根目录。它包含精简核心和配套内容。解压后检查 `mods/` 中只有一个源仙 JAR。完整 JAR 与核心同名，不能同时安装。
- 两种方式都需要 Player Animation Library 1.1.4 和 GuideME 21.1.17；安装包不代发前置。JEI 可选。联机时保持客户端与服务器的源仙版本一致。
- 更新前退出游戏或停止服务器。替换发生变化的核心或 ZIP，并使用这一轮的 `bundle.json`。保留作者自己的 `tuning/` 和 `appearance/`。换版本时移走旧的源仙 JAR。若日志指出文件不匹配，从同一套安装包恢复对应文件和清单。

```text
mods/
  yuanxian-0.210.0.jar                   精简核心
config/yuanxian/
  content/
    bundle.json                          版本、安装端、字节数和 SHA-256
    world.zip                            双端：世界预设、州城、官道、宗门、秘境
    rules.zip                            双端：配方、修炼、制作、交易、剧情
    blocks.zip                           客户端：方块状态、建筑模型和贴图
    art.zip                              客户端：装备、人物、界面和字体
    combat.zip                           客户端：动作、招式姿态和特效
    guide.zip                            客户端：GuideME 页面和插图
  tuning/data/                           可选，服主或单机玩家维护
  appearance/assets/                     可选，客户端维护
```

专服仅需精简核心、清单、`world.zip` 和 `rules.zip`，以及前置。清单仍列全七项，专服不会读取四个客户端 ZIP。内层 ZIP 保持原样；它们由源仙按逻辑路径读取，不用放到 `resourcepacks/` 或某个世界的 `datapacks/`。外层客户端和专服 ZIP 是实例安装文件。制作 CurseForge 或 Modrinth 整合包时，按平台的模组依赖方式提供核心和前置，按上述相对路径放置配置；平台上传清单另行生成。

## 修改一个普通配方

从 `rules.zip` 或完整 JAR 取出 `data/yuanxian/recipe/alchemy_array_casing.json`，保留整个 JSON，只把 `result.count` 从 8 改成 4，保存到：

```text
config/yuanxian/tuning/data/yuanxian/recipe/alchemy_array_casing.json
```

启动游戏，或在服务器执行 `/reload` 后，青铜炉壁每次合成产出 4 件。删除该文件后重载可恢复原配方。标签仍可按原版数据包规则追加成员。两个覆盖目录都可直接使用，也可以自带 `pack.mcmeta`。同一路径有多个资源包时，由游戏的资源包优先级决定最终文件。

## 修改丹方、价格和工位

下表中的路径都相对于 `config/yuanxian/tuning/data/yuanxian/`。复制要改的整张表，保留其余字段。只需提供改过的文件，不用解开或重新封装配套包。

| 文件 | 可调整的例子 | 游戏如何使用 |
| --- | --- | --- |
| `alchemy/rules.json` | 回灵丹 `huiling` 的 `duration_ticks`、`output_count`、燃料、合法药材及品质数值 | 普通丹炉、丹炉阵、NPC 的基础丹方与 JEI 共用同一份规则。回灵丹、养元丹、回春丹三份基础丹方还须符合 NPC 药材和耗时限制。天命「乡野药识」从生效丹方中抽取额外药材。 |
| `forging/rules.json`、`forging/workshop.json` | 用料、修理费用、词条数值、工序时间与燃料 | 炼器鼎与玄枢炼器鼎共用生效用料。保留器谱、产物、境界、炼灵主材、可用词条、器坯类别和配方顺序。成形点数与阶段阈值固定。 |
| `kitchen/rules.json` | 备料产量、烹饪时间、灵料引与灵火费用、增益比例 | 物品、效果、工位类型及注册时写入食物的营养、饱和、进食时间和返碗方式保持固定。 |
| `world_sim/production_orders.json` | 订单基价、品质倍率、交付条件、药铺零售倍率 `pillRetailRate` | 属于订单目录的丹药按订单价格和零售倍率计算商店售价。只改另一张商铺表里的同名报价不会改变这类丹药的售价。 |
| `world_sim/supply_unlocks.json`、`world_sim/tianheng_trade.json` | 供货价格与限额、天衡殿各档材料价和拍卖时间 | 供货校验使用同一轮候选订单价；各州对应的境界档位固定。 |
| `world_sim/commerce_rules.json`、`world_sim/herbal_profession_rules.json` | 普通商品价格、草药经营与 NPC 职业条件 | 商铺、药材与 NPC 丹方一起检查。任务进度、库存及已签订单仍由存档管理。 |

这九份文件合计最多 1 MiB。服务端先解析全部候选，检查引用和注册定义，整轮数据包重载成功后再启用，并在登录与重载时同步给客户端。失败时检查日志中指出的字段，修复后再执行 `/reload`；上一次生效的制作和交易规则会保留。已有工位仍按各自的批次校验处理在制物品，调整配方前宜先完成该工序。

功法、天命、境界等使用游戏的数据注册表。改动已有定义后需退出并重新进入世界；保留阶段、前置引用和必需 ID。新增效果的执行逻辑、物品注册、网络、碰撞以及世界结构与地形摘要仍由核心或固定配套内容负责。

## 替换客户端外观和指南

例如修改入门页，把完整 Markdown 放在 `config/yuanxian/appearance/assets/yuanxian/guides/yuanxian/cultivation/getting_started/initiation.md`。普通贴图、模型和语言文件也沿用包内路径。用 F3+T 重载客户端资源。启动时创建的固定几何或特效参数需要重启客户端。服务端不向玩家分发这些美术文件。

部分模型和结构经过共享压缩。整合包作者可在源码目录用以下命令列出模型、还原一个文件。默认输出根为 `build/overrides/`，指定 `--out` 时填写实例根或整合包的覆盖目录。工具不会覆盖已经编辑过的同名文件。

```sh
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/blocks.zip assets/yuanxian/models/block/ --list
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/blocks.zip assets/yuanxian/models/block/alchemy_array_casing.json
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/rules.zip data/yuanxian/recipe/alchemy_array_casing.json
```

开发者构建与核对方式见[增量构建与云端作业](../ai-kb/73_incremental_build.md)。拆分前的数据与归属依据见 [0.209.0 调查](yuanxian-content-split-20261220.md)。
