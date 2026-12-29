# 源仙工作台

[怪物掉落](https://assets.ishiki333hhh.win/drop-workbench/)、[功法目录](https://assets.ishiki333hhh.win/drop-workbench/#techniques)、[招式预览](https://assets.ishiki333hhh.win/drop-workbench/#previews)、[天命词条](https://assets.ishiki333hhh.win/drop-workbench/#fates)、[装备图鉴](https://assets.ishiki333hhh.win/drop-workbench/#equipment)、城镇预览和[任务书](https://assets.ishiki333hhh.win/drop-workbench/#quests)共用工作台。浏览无需解锁，修改掉落前输入私密访问密码。

工作台选择当前 Minecraft 1.21.1 与源仙资源中的物品，编辑后自动写回正式源码仓库的 `src/main/resources/data/yuanxian/drops/monster_drops.json`。下一次编译将这份表打入模组；正在运行的游戏继续使用已加载的规则，游戏中的外置覆盖及热重载见[怪物掉落说明](../../docs/features/monster-drops.md)。

[城镇预览](https://assets.ishiki333hhh.win/drop-workbench/#towns)展示东荒、灵岳、北原、东海、西漠、南疆和魔域的正式州城。选择地标、街市、陆门、[城墙](https://assets.ishiki333hhh.win/drop-workbench/#towns?region=ximo&site=wall)或城主府后，切换城镇可以继续看同类地点。九处陆门都可试开合、打开近景，水门保留通航视角。东荒和灵岳还能对照城门改稿。复制工作台网址或打开整城大图会保留城镇、地点和版本，例如[东海的镇海巨盘](https://assets.ishiki333hhh.win/drop-workbench/#towns?region=donghai&site=landmark)。[生成与发布方式](../province_capitals/gate_study/README.md) · [城镇改造进度](../../docs/design/provincial-renovation/2026-12-08/README.md)

[任务书](https://assets.ishiki333hhh.win/drop-workbench/#quests)按 `modpack/config/ftbquests` 画出任务图和任务正文，「指南」页签显示 `guidebook/` 的中文页面。任务里的书可以打开对应指南，指南顶部能回到原任务。工作台网址记住当前任务或指南页，例如[筑基丹](https://assets.ishiki333hhh.win/drop-workbench/#quests?view=q/53)。「标为完成」只用来查看连线变化，不保存。

## 页面功能

- [天命词条](https://assets.ishiki333hhh.win/drop-workbench/#fates)可以按品阶、类别和抽取对象筛选，支持搜索名称、效果和 ID。选中词条可查具体数值、主动技能和分境界加成，例如[太初剑骨](https://assets.ishiki333hhh.win/drop-workbench/#fates?id=yuanxian%3Aprimordial_sword_bone)。复制网址会保留筛选条件和所选词条。
- [装备图鉴](https://assets.ishiki333hhh.win/drop-workbench/#equipment)可以按境界、套装、部位查装备，切换四档品质，旋转查看单件或整套防具。图鉴读取器谱、材阶、装备目录和注册属性，展示基础值，不计玩家修为、柄材、手工、附魔和炼灵加成。复制网址可以保留选中的装备、品质和筛选条件。
- 「功法」分为心法、武技、[五行](https://assets.ishiki333hhh.win/drop-workbench/#techniques?category=elemental)、身法和遗迹绝技。心法可按方向、栏位查找，武技按剑、枪、拳掌和通用查找。五行可按金、木、水、火、土和招式类型筛选，例如[五系遁法](https://assets.ishiki333hhh.win/drop-workbench/#techniques?category=elemental&kind=escape)。搜索、境界、品阶、系别和所选招式都能随网址分享。
- 五行目录按法术流派的元素偏向分类。带五行属性的武技、心法、身法和遗迹绝技保留在各自的分类里。常用技的左键普攻和主动施放分开显示。同一门功法只计一次。
- [招式预览](https://assets.ishiki333hhh.win/drop-workbench/#previews)可以按系切换招式。点右侧分段暂停回看，拖动画面旋转视角，双击复位。预览和功法详情可互相跳转，链接保留招式和施放方式，例如[水刃术左键连招](https://assets.ishiki333hhh.win/drop-workbench/#previews?id=yuanxian%3Ashuiren_shu)和[主动施放](https://assets.ishiki333hhh.win/drop-workbench/#previews?id=yuanxian%3Ashuiren_shu&mode=cast)。境界绝技使用演武场的动作和特效时间轴；其余法术和普攻按战斗配置演示，目标站位与飞行距离为示例。
- 功法目录由当前游戏注册资源、战斗配置、资质和修习规则生成。五境绝技与游戏共用 `tools/realm_arts_preview/arts/` 的分段和倍率数据。切回「怪物掉落」时可继续使用原编辑页面。
- 「特性」标出招式与心法对状态的用途。点标签可跨类别查看同标签的功法，点传承篇章可直接打开其详情。游戏功法页读取同一份特性定义。
- 生物列表显示模型缩略图；选中后可切换斜前方、正面、斜后方并放大。全部生物图鉴支持按名称或 ID 搜索，提供三视图 ZIP 下载。
- 图片由当前真实模型和贴图离线生成，显示一种代表性外观。它们用于辨认生物；实际装备、动作、外观变种由游戏状态决定。
- 物品库按材料、丹药与药水、武器、防具、法器与符箓、秘籍与图样、工具等用途排序；装饰物和方块排在后面。分类、原版／源仙来源、中文名／ID 搜索可以组合。
- 原有掉落面板显示实际原生表的物品、每次抽取数量、无抢夺获得概率、抽取次数、条件及抢夺增量，支持查看原始 JSON。权重抽取、数量为零、着火熔炼、子表和唱片标签会保留各自语义。绵羊使用未剪毛白羊的代表表并说明颜色与剪毛差异。
- 邪修的原生掉落详情还读取服务器使用的天骄概率、两档灵石和秘籍规则，包括致死一击的流派偏向。可通过统一表的继承、追加、替换和禁用模式决定是否保留这批掉落。
- 丹药、装备和工具可在添加时选择品质或原版稀有度，卡片内可继续修改；源仙品质写入现有品质组件，原版稀有度控制名称颜色。具体档位由物品实际机制决定，默认选项保留原值。游戏端支持从0.134.2开始。
- 基础规则支持继承、追加、替换、禁用；场景覆盖从上向下匹配，额外追加规则独立配置条件。切换模式时，面板说明原有物品是否保留。
- 「场景」与「追加」共用场景筛选，野外兽群聚落按正式群落成员筛选，秘境试炼按已接入关卡和出场生物筛选。筛选后新增规则会预填来源场景及适用的生物。在游戏规则里，秘境关卡共用 `quest_realm`，修改共用规则会影响它匹配的所有关卡。
- 生物、场景、追加及默认规则页均显示当前查看生物的原生战利品、基础规则、场景覆盖和额外追加。可用场景分类缩小范围，便于查看覆盖模式、匹配条件、物品数量与概率。地区、境界、击杀者等未知游戏状态继续作为匹配条件显示。每条规则可直接打开它的编辑区。
- 启用抢夺数量增量后，「总数上限」留空时按基础数量加增量结算。对要限制数量的条目可以填写总数上限。留空的配置从游戏版本 0.136.1 起生效。
- 编辑自动保存，支持历史版本恢复、完整 JSON 下载、本地未保存草稿及并发版本冲突提示。

装备、携带物、特殊死亡回调和经验由实体状态另行处理。页面的原生表来自源码及原版资源，额外数据包对游戏战利品表的改动不会自动反映到网页。

## 生成网站与图片

`catalogue` 从已启用的 `innate_fate` 注册条目、语言资源和配套规则生成 `fates.json`。玩家点数显示服务器配置的默认值，NPC 点数取自 `fates/npc_rules.json`。[设计表](../../docs/innate-fates-design.json)只提供类别、品阶名和配色。

招式预览和功法目录共读 `techniques.json`。`preview_groups` 按分类和流派列出可播放的功法 ID，具体演示取自同一条功法的 `preview`。后续为已有流派补招时，只给已支持播放的功法导出演示数据。重新生成工作台即可更新目录、数量和前后切换顺序。没有可播放招式的流派不显示。

需要 Python 3、NumPy、Pillow、markdown-it-py、JDK 21，以及精确版本的本地 Minecraft/NeoForm 依赖缓存。只运行模型层烘焙和离线渲染，不运行 Gradle，不创建世界或启动游戏。

```bash
python3 -m tools.drop_workbench.catalogue --out reports/drop-workbench/site
python3 -m tools.drop_workbench.portraits
python3 -m tools.drop_workbench.quests
python3 -m tools.drop_workbench.equipment --client ~/.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar
python3 -m tools.drop_workbench.catalogue --out reports/drop-workbench/site
python3 -m unittest tools.tests.test_drop_workbench -v
node --check web/drop-workbench/app.js
node --check web/drop-workbench/techniques.js
node --check web/drop-workbench/fates.js
node --check web/drop-workbench/equipment.js
```

首次目录生成提供生物清单；`portraits` 读取模组的提交资源，并通过 `BakeVanillaModels.java` 读取原版模型层。原版依赖严格采用 1.21.1 启动器清单中的版本。最后一次目录生成打包图片及 ZIP。更新模型、贴图或模型烘焙代码后，重新运行这几步生成命令。`portraits` 只重画模型或贴图有变化的生物，改了渲染代码时加 `--force` 全部重画。

`quests` 读取源码里的任务书、指南、配方、模型和贴图，约 40 秒。指南链接没有落点、出现网页不认识的标签或物品没有中文名时会直接报错。只改任务或指南文字时，运行 `quests` 和最后一次 `catalogue` 即可。每一章一个页签，地址里第一章的任务是 `#q/41`，后面的章节带章的编号，例如 `#q/2-05`、`#q/8-11`。

作者文件为 `web/drop-workbench/` 和本工具目录；生成网页、图像、烘焙几何、日志均位于忽略的 `reports/drop-workbench/`，不进入模组 JAR。`entity_models.json` 明确对应原版实体的实际模型层、贴图及渲染器来源；模组模型从现有 beast/npc 资源读取。`labels.json` 仅补充两项缺失的中文物品名。

## 自动更新

`main` 上的物品、功法、天命、生物、任务书、指南或工作台代码有改动后，工作台会在几分钟内自动更新，不需要手动生成。`yuanxian-workbench-update.timer` 每两分钟比对一次输入，没有变化就直接结束。

更新程序 `publish.py` 把 `main` 的当前提交导出到临时目录，依次运行上面的生成命令，约一分钟。工作区里没提交的改动不会进入网页。生成结果和线上一致时不发布；有变化时换上新网页，编辑接口继续运行，已打开的页面可以接着保存掉落。`serve.py`、`server.py` 或 `rules.py` 有改动时会重启一次接口。它与城镇预览共用一把锁，推送后依次生成。

生成失败时保留原网页，页头显示哪个版本没有更新成功，同一份内容一小时后再试，修正后的提交会立即重试。原因见 `journalctl --user -u yuanxian-workbench-update.service`。自动更新只保留自己最近发布的 5 份，手工安装的版本不清理。

- 新增需要读取的源码目录时，加进 `publish.py` 的 `INPUTS`。
- 生物图以线上的图为底，只重画模型或贴图有变化的生物。改了渲染代码，或新增使用原版模型层的生物时，在本地运行 `portraits`（前者加 `--force`），再按下一节手工安装一次。
- 手工安装的网页会保留到 `main` 的输入下次变化。

首次部署时，把原版客户端和中文名从 NeoForm 缓存另存一份，再装上定时器：

```bash
python3 - <<'PY'
import json, shutil
from pathlib import Path
cache = Path.home() / '.gradle/caches/neoformruntime'
saved = Path.home() / '.local/share/myvillage-drop-workbench/minecraft'
index = 'assets/indexes/17.json'
name = json.loads((cache / index).read_text())['objects']['minecraft/lang/zh_cn.json']['hash']
for path in ('artifacts/minecraft_1.21.1_client.jar', index, f'assets/objects/{name[:2]}/{name}'):
    (saved / path).parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(cache / path, saved / path)
PY
cp tools/drop_workbench/yuanxian-workbench-update.{service,timer} ~/.config/systemd/user/
systemctl --user daemon-reload
systemctl --user enable --now yuanxian-workbench-update.timer
```

## 部署与持久运行

内容更新由上一节的定时器完成。以下步骤用于首次安装，或需要手工发布时。

部署机已有 `cloudflared`、静态 HTTPS 域名及用户 systemd。密码通过私密文件提供，不写入命令参数值、源码或网站。安装前先生成完整网站。`--repo` 指向用于正式编译的长期主工作区，服务从该目录读取和保存掉落表。

```bash
python3 -m tools.drop_workbench.install \
  --repo /home/ubuntu/code/mc/mc-modtest \
  --site reports/drop-workbench/site \
  --password-file /home/ubuntu/.local/state/myvillage-drop-workbench/access-password
systemctl --user status myvillage-drop-workbench.service
```

安装器只更新自己拥有的发布链接和服务；服务代码、密码和启动参数没变时不重启。当前服务使用回环端口 8791，独立 Cloudflare Quick Tunnel 提供 API；服务将当前 API 地址写入网站的 `connection.json`。隧道退出会自动重连，重启后网页会重新读取接口地址。固定网站入口沿用既有 HTTPS 静态资源域名；现有 8765 静态服务及其原隧道配置保持原状。Quick Tunnel 为开发用途，接口连通性依赖该隧道服务。

服务程序位于 `~/.local/share/myvillage-drop-workbench/app/`，网站发布在同目录的 `releases/`。私密密码、保存前备份和隧道日志位于 `~/.local/state/myvillage-drop-workbench/`。历史备份全部保留，网页显示最近40份。

保存接口限定一个固定源码文件，校验真实物品／实体 ID、数量、概率、境界阶段和完整字段。它使用访问令牌、来源限制、文件锁、SHA-256 版本比较、保存前备份和原子替换。版本过期时返回409并保留网页草稿。外部工具同时修改源码时，应先刷新并处理页面提示。

当前工作台修改的是源码文件，因此真实编辑会出现在正式仓库的 Git diff 中。工作台不自动提交、推送或构建 JAR；按项目正常版本流程纳入后续模组更新。

品质适用族由 `variants.py` 读取实际注册输入，原生检查将全部网页物品的能力逐项与真实服务端注册表比较。用于独立测试页面时，可给目录生成器传入同域 HTTPS 的 `--asset-base`；样式与脚本带内容摘要，刷新时读取对应版本。

规则语义的固定样例位于 `src/test/resources/drops/rules_fixture.json`。Java和网页存储单元测试保留原来的精确断言，通过该样例验证，避免把用户可编辑的掉落方式和概率固定成编译要求。真实包内表仍由网页写回校验和原生服务器启动检查；原生 `item_variants` 场景读取根目录的 `drop-workbench-catalogue.json` 作为本次生成目录的检查副本，构建采集器负责准备它。

妖兽材料由正式目录提供120种固定身份，其中妖丹分五行共80种，普通、不凡、罕见、传说保持各自名称和价格。选择具体材料可配置固定掉落；材料工厂可按目标境界生成，并编辑四档稀有度权重及已有的抢夺概率增量。妖丹另有「掉出妖兽体内那一颗」，数量固定为 1，可编辑普通妖丹的概率和稀有度每高一级增加的概率。参数语义与作者入口见[妖兽材料说明](../../docs/features/beast-materials.md)。

## 在网页按生物和境界编辑

在「怪物掉落 → 生物」选一只生物，再在「按境界配置」里选大境界。解锁编辑后，可在当前境界追加物品、设置完整掉落或关闭物品掉落。选择「沿用」会清除该境界的单独配置。其他境界以及其他生物的规则各自保存。境界配置需要 0.149.2 起的模组版本加载。

「追加」页的「人形怪物灵石」可以修改共同的基础数量和适用生物。灵石卡片的「按境界计算灵石数量」开关从 0.149.3 起生效。选中生物的大境界后，掉落规则总览会显示换算后的数量。

## 按境界批量生成掉落

[普通妖兽的妖丹样例](examples/beast-cores-by-realm.json)把掉落模板展开成统一表已有的「追加」规则。填写共用掉落和适用的生物，就能按每种生物、每个大境界预览结果。

- `realms` 列出要生成的大境界，每条生成规则会覆盖当境的全部阶段。物种可以另填 `realms`，从共用范围中选择适用境界。
- `template` 以掉落项名称区分条目。`min`、`max`、`chance` 可用固定值，也可填写 `base` 和 `per_realm`。最低的共用境界使用基值，每高一个大境界加一次增量。
- `entities` 中可在 `drops` 里按名称覆盖共用条目，新增本物种的专属条目，或用 `by_realm` 针对一境调整。`null` 会取消对应条目。各物种同一境界的掉落完全相同时，会合成一条规则。
- `replace_additions` 列出要从候选表移除的现有规则 ID。样例替换普通兽类原有的共用妖丹规则，首领妖丹仍由自己的追加规则结算。

用工作台目录校验生成结果。`preview` 输出候选 JSON、可打开的 HTML 和统一表版本，`apply` 使用该版本写入已查看的候选表。保存后的条目可以在工作台的「追加」页继续编辑。

```bash
python3 -m tools.drop_workbench.realm_drops \
  --catalogue reports/drop-workbench/site/catalogue.json \
  preview tools/drop_workbench/examples/beast-cores-by-realm.json \
  --out reports/drop-workbench/beast-cores-candidate.json \
  --html reports/drop-workbench/beast-cores-preview.html

python3 -m tools.drop_workbench.realm_drops \
  --catalogue reports/drop-workbench/site/catalogue.json \
  apply reports/drop-workbench/beast-cores-candidate.json --revision '预览输出的版本'
```
