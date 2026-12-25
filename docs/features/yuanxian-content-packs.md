# 源仙的整合包安装和自定义

适用版本：从 0.210.0 起，Minecraft 1.21.1、NeoForge。游戏只加载一个源仙模组。单机玩家和联机客户端用同一份客户端安装包。

## 安装和更新

| 0.210.0 下载 | 体积 | 放置方式 |
| --- | ---: | --- |
| [客户端分包版](https://assets.ishiki333hhh.win/previews/yuanxian-content-0.210.0/yuanxian-0.210.0-client.zip) | 100.14 MiB | 单机和联机客户端解压到实例根目录 |
| [专用服务器分包版](https://assets.ishiki333hhh.win/previews/yuanxian-content-0.210.0/yuanxian-0.210.0-server.zip) | 31.39 MiB | 解压到服务器根目录 |
| [独立完整 JAR](https://assets.ishiki333hhh.win/previews/yuanxian-content-0.210.0/yuanxian-0.210.0.jar) | 102.30 MiB | 单机、客户端、专服都可用，放入 `mods/` |

[下载校验值](https://assets.ishiki333hhh.win/previews/yuanxian-content-0.210.0/SHA256SUMS.txt)。上表每一行都包含运行所需的源仙内容，按用途选择一行即可。体积不含前置模组。

- 解压后检查 `mods/` 中只有一个源仙 JAR。完整 JAR 与精简核心同名，不能同时安装。两种方式都支持下文的玩法和外观调整。
- 两种方式都需要 Player Animation Library 1.1.4 和 GuideME 21.1.17；安装包不代发前置。JEI 可选。联机时保持客户端与服务器的源仙版本一致。
- 更新前退出游戏或停止服务器。替换发生变化的核心或 ZIP，并使用这一轮的 `bundle.json`。保留作者自己的 `tuning/` 和 `appearance/`。换版本时移走旧的源仙 JAR。若日志指出文件不匹配，从同一套安装包恢复对应文件和清单。
- 已配置 DevHost 0.3.0 时，运行 `python3 -m tools.yxbuild.push` 即可[增量安装](../../devbridge/README.md#推送源仙客户端分包)。工具会准备客户端分包，核对电脑上的文件，只传变化部分和清单。也可直接指定客户端 ZIP 或 `build/bundle/`。单独推送魔改文件用 `install-overrides`。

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

专服仅需精简核心、清单、`world.zip` 和 `rules.zip`，以及前置。清单仍列全七项，专服不会读取四个客户端 ZIP。内层 ZIP 保持原样；它们由源仙按逻辑路径读取，不用放到 `resourcepacks/` 或某个世界的 `datapacks/`。

本版精简核心为 12.42 MiB，世界包 18.37 MiB，玩法包 0.60 MiB。客户端另装建筑模型与贴图 25.27 MiB、通用美术 27.55 MiB、战斗表现 15.59 MiB、指南 0.33 MiB。这些文件已经计入上表的安装 ZIP。单独发布改过的分包时可以减少传输量；若始终替换整个安装 ZIP，客户端每次仍需下载约 100 MiB。

## 用于平台整合包

`yxDist` 生成的是实例安装文件，直接解压即可试用。向平台提交整合包时，需要另做平台清单，关联匹配的精简核心和前置模组。完整 JAR 与精简核心的文件名相同，选择核心时核对 `bundle.json` 中 `parts.core.sha256`。

- **CurseForge**：导出 ZIP 的根目录包含 `manifest.json` 和 `overrides/`。将客户端安装包的 `config/yuanxian/` 放入 `overrides/config/yuanxian/`，在清单中引用已上架的模组文件。未上架的模组需按平台的第三方模组规则处理。[CurseForge 导出说明](https://support.curseforge.com/support/solutions/articles/9000198500-exporting-a-modpack-for-curseforge-project-submission)
- **Modrinth**：`.mrpack` 根目录用 `modrinth.index.json`。把 `bundle.json`、`world.zip` 和 `rules.zip` 放入 `overrides/config/yuanxian/content/`；其余四个 ZIP 放入 `client-overrides/config/yuanxian/content/`。通用玩法调整随 `overrides/` 分发，外观调整随 `client-overrides/` 分发。若单机与专服规则不同，可在 `server-overrides/` 中按同一路径提供专服版本。[Modrinth 包格式](https://support.modrinth.com/en/articles/8802351-modrinth-modpack-format-mrpack)

## 修改一个普通配方

从 `rules.zip` 或完整 JAR 取出 `data/yuanxian/recipe/alchemy_array_casing.json`，保留整个 JSON，只把 `result.count` 从 8 改成 4，保存到：

```text
config/yuanxian/tuning/data/yuanxian/recipe/alchemy_array_casing.json
```

启动游戏，或在服务器执行 `/reload` 后，青铜炉壁每次合成产出 4 件。删除该文件后重载可恢复原配方。标签仍可按原版数据包规则追加成员。两个覆盖目录都可直接使用，也可以自带 `pack.mcmeta`。同一路径有多个资源包时，由游戏的资源包优先级决定最终文件。

### 试用一套调整

[下载 0.210.0 的六份示例文件](https://assets.ishiki333hhh.win/previews/yuanxian-content-0.210.0/yuanxian-0.210.0-tuning-example.zip)，解压到单机或专服实例根目录。已有同名文件时，先对照下表把需要的字段合并进去。联机玩家不需要另装示例，服务器会同步这些调整。

| 调整项 | 原值 | 示例值 |
| --- | ---: | ---: |
| 青铜炉壁每次合成产量 | 8 件 | 4 件 |
| 回灵丹每炉耗时 | 400 刻 | 320 刻 |
| 回灵丹每炉尝试炼制的数量 | 2 颗 | 3 颗 |
| 青锋剑用料中的钻石 | 2 颗 | 3 颗 |
| 精磨耗时 | 30 刻 | 41 刻 |
| 牛肉面烹饪耗时 | 180 刻 | 162 刻 |
| 丹药零售倍率 | 110% | 130% |

应用示例后，药铺出售一颗下品回灵丹的报价从 14 枚下品灵石变为 16 枚。回灵丹仍逐颗判定成败。要撤销示例，移走本次加的文件或还原合并的字段，再执行 `/reload`。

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

0.237.0 起，细分建筑构件由[总目录](runtime-resource-packing.md)生成。需要单独替换一个造型时，把模型放在 `config/yuanxian/appearance/assets/yuanxian/models/block/<组名>/shape_<编号>.json`，编号取当前方块状态的 `shape`。同组的其他编号继续使用内置模型。下方的提取命令用于包里实际保存的普通资源。

部分模型和结构经过共享压缩。整合包作者可在源码目录用以下命令列出模型、还原一个文件。默认输出根为 `build/overrides/`，指定 `--out` 时填写实例根或整合包的覆盖目录。工具不会覆盖已经编辑过的同名文件。

```sh
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/blocks.zip assets/yuanxian/models/block/ --list
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/blocks.zip assets/yuanxian/models/block/alchemy_array_casing.json
python3 -m tools.yxbuild.override build/bundle/config/yuanxian/content/rules.zip data/yuanxian/recipe/alchemy_array_casing.json
```

## 0.210.0 验证记录

构建使用提交 `29ab0a7c5`，Minecraft 1.21.1、NeoForge 21.1.233。独立还原完整 JAR、精简核心和六个 ZIP，剔除分包标记与编码容器后，100,499 条逻辑路径逐一核对，文件内容全部一致。两种安装方式的语言文件也与源码一致。

构建优化期间，`cffe55d86` 实际运行并通过了 35 个测试类共 197 项检查，另有独立的安装目录读取测试。`2aea802af` 和 `9c8597acc` 分别关闭构建与压缩缓存，从空目录生成两端安装 ZIP。`6df78df67` 验证了换提交时核心 JAR 的复用和重建。`fd505e586` 再次构建的完整 JAR、客户端 ZIP 和专服 ZIP，SHA-256 分别与实机版本相同。下面的游戏记录来自 `29ab0a7c5`，另有标注的对照除外。

- 专服只安装核心、清单、世界包和玩法包以及前置即可加载。移走世界包、在不改变长度的情况下损坏玩法包、修改清单版本，三种情况均在创建存档前终止启动。检查时以启动日志为准，加载器捕获异常后进程退出码可能仍是 0。
- 用分包版新建小型修仙大陆，进入世界后直接退出，再启动客户端打开同一存档。两次都完成全部维度保存，进程正常结束。重进后仍读到示例丹方、交易价格以及本地替换的指南页。
- 在分包专服和完整 JAR 专服分别加载示例，将回灵丹改为每炉尝试 4 颗、用时 360 刻，再把零售倍率改为 140%。重载后，普通丹炉、NPC 丹方和药铺报价分别读到 360 刻、4 颗和 17 枚下品灵石。不存在的药材和未注册的灵料引都会中止重载，上一轮规则仍然有效。移走示例、重新添加后均可重载。
- 两个独立客户端分别使用完整 JAR 和分包版，连接同一分包专服。两边的指南各自生效，其中一方在本地改动玩法文件，进服后仍采用服务端的丹方、报价和配方。两人在线重载、其中一人重进、错误重载后，两边的 JEI 和服务器读数均一致。第二个客户端首次连接时曾超时，在游戏内重新直连后完成上述检查。
- 在同一份修仙大陆测试存档上，用候选提交 `71b7415fc` 对照客户端资源重载。完整 JAR 和分包版在 `-Xmx5400m` 下都能进服，但重载全部客户端资源时耗尽 Java 堆；两者在 `-Xmx8g` 下都完成重载并正常退出。该结果来自 Colab 软件渲染环境，不能据此推算其他整合包的最低内存需求。

客户端仍报告九个 `jindan_jinwu_gauntlet` 工位模型缺失。核对 0.209.0 完整 JAR、0.210.0 完整 JAR 和本版建筑包，三处都缺少相同的九个路径。普通世界的两种专服安装也均有矿眼方块实体加载警告。此次未改动这些模型和方块。

开发者构建与核对方式见[增量构建与云端作业](../ai-kb/73_incremental_build.md)。拆分前的数据与归属依据见 [0.209.0 调查](yuanxian-content-split-20261220.md)。
