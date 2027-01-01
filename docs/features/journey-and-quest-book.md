# 修行进度与任务书

源仙用原版进度记录玩家修到了哪一步。装有 FTB Quests 的整合包可以通过任务书读取这些进度，源仙也可以独立运行。

## 分工

- 进度 `data/yuanxian/advancement/journey/`：36 条，玩家按 L 就能看到。
- 任务书 `modpack/config/ftbquests/quests/`：做什么、按什么顺序做。一共 11 章，在书里分成主线、功法与工坊、图鉴、杂项四组。
- 主线五章，106 个任务，每章是一个大境界和它要去的地方：

  | 章 | 任务 | 去哪里 | 造出什么 | 结尾 |
  | --- | --- | --- | --- | --- |
  | 东荒 · 炼气 | 26 | 大矿洞、赭溪兽道、灵石高山 | 炼器鼎、锻轧机、筛磨机、萃炼釜、浸镀槽、赤霞护道镐 | 筑基，领飞剑器谱 |
  | 灵岳北原 · 筑基 | 22 | 悬根云谷、层瀑石海、风脊冻原、下界 | 玄铁飞剑、刻阵台、凝火鼎、乌曜夜阙镐 | 金丹，领水肺药水 |
  | 东海西漠 · 金丹 | 24 | 礁冠海床、三汊潮滩、盐镜荒盆、赤砾风槽、末地 | 凝晶塔、紫霄雷宸镐、镇星鼎 | 元婴，领抗火药水 |
  | 南疆魔域 · 元婴 | 18 | 板根雨林、浮毯苇沼、灰脊熔沟、紫晶沉沟 | 九曜光栅、九曜涵光锭 | 化神 |
  | 中州 · 化神 | 16 | 曲水石洲、云松台原、通天之阶、末地城 | 三种化神锭 | 晏登真、烛九阴 |

  每章分几条线同时走：中间一条是打坐和破境，旁边是跑图采料、造机器、打首领。各地的料汇到一台机器或一把镐上，那把镐能挖下一章的矿。图标外框分类别：圆是修行，菱形是去处，六角是打架，齿轮是造机器，圆角方是备材料。金字是关键任务，灰字选做。
- 「功法从哪来」是一棵树，42 个节点，左半边是各流派的入门功法，右半边是后面的书从哪来，点节点看做法。「生产与物流」共 27 个节点，按炼气起步、筑基展开、金丹成型三段展开物流仓储、工坊流水线、多方块炼器鼎、多方块丹炉阵、拓符阵、机关傀儡、聚灵凝晶与采掘站。
- 「功法图鉴」按最低研读境界分组，上方是炼气，左下是筑基，右下依次是金丹、元婴、化神。圆形表示黄阶，菱形表示玄阶，勾号表示本人已学会。每门功法只写一句简介。悬停图标或功法名可看演示和研读条件，按住 Shift 可查详细数值。点开条目后，演示会在原来的任务和奖励栏播放。图鉴随时可读，不消耗秘籍，也不发奖励。
- 「套装图鉴」按境界从左到右（炼气至化神）、每境按材阶 Ⅰ 至 Ⅲ 档与战斗定位从上到下排列五境十五套装备。圆形表示四件被动触发，六边形表示四件主动技能（穿齐后在 H「技能」页绑键）。每条节点列出四件防具和同套的剑、枪、拳套（不消耗物品），集齐四件防具就算完成，三件兵器是选做任务项。正文说明定位、四件合计属性、两件与四件效果、主锭与定阶件、同境覆锻及同套兵器工具，并附「炼器、修补与炼灵」指南入口。
- 「首领与探索图鉴」分上下两区，共 29 个节点：上半区收录 8 位地图邀战首领（六边形，按首胜物品点亮）与 6 组野外及古迹首领（菱形，按实体击杀或探访点亮）；下半区收录八州古迹（塔院、古陵、山寨）、大陆奇观与特色地貌（通天之阶、石莲山、折山岭、三汊潮滩与赤砾风槽）、主世界原生遗迹、江湖榜远征、东荒大矿洞与矿口以及 29 种野外行旅地标（圆角方形），正文中可点击关联首领或结构互相跳转并打开对应指南页。
- 「杂项」里的「小贴士」共 16 条，分为[洞天](housing-integration.md)、物品、战斗和出门四组。点击图标或标题就能看正文。「地标」列出八座州城的用处。全章没有任务项和奖励，无须勾选。
- 隐藏进度 `data/yuanxian/advancement/technique/`：12 条，只供「功法从哪来」点亮节点，没有名字和图标，按 L 看不到。
- 指南 `guidebook/`：每件事具体怎么做。没装 FTB 的玩家看[从凡人到化神](../../guidebook/getting_started/route.md)，路线相同。
- 行迹：工位提示、目标标记、远征和秘境。三项入门任务的奖励只在这里发。任务书主线发的是火把、归府符、回灵丹、药水这类路上用得着的小东西，不发套装、秘籍和破境丹。

## 两种进度条件

整合包可以用它们写自己的进度，注册在 [JourneyTriggers](../../src/main/java/com/example/yuanxian/journey/JourneyTriggers.java)。

`yuanxian:cultivation` 在境界、已学功法或天命改变后检查。下面几项都可省略，写了几项就要同时满足几项：

| 字段 | 含义 |
| --- | --- |
| `reached` | `{"realm": ..., "stage": ...}`，至少到过这一阶段。按到过的最高处算，死亡掉境不影响 |
| `technique` | 学会指定功法 |
| `category` | 学会该类任意一门：`core`、`active`、`movement`、`body` |
| `fates_confirmed` | 天命是否已确认 |

`yuanxian:milestone` 的 `event` 取下面几种：

| 取值 | 什么时候触发 |
| --- | --- |
| `first_pickaxe`、`first_pill`、`first_talisman` | 行迹的入门任务，要亲手做成并从工位取出 |
| `sect_joined` | 拜入宗门 |
| `town_order` | 向州城的药铺或铁匠铺交成一单 |
| `manual_bought` | 在琳琅阁货架买下秘籍 |
| `manual_searched` | 领到品类寻访选定的书 |
| `manual_ordered` | 领到指名、天品、暗市遗迹或化神绝技订购的书 |
| `manual_auctioned` | 领走拍到的秘籍 |
| `manual_borrowed` | 在宗门经架借到秘籍 |
| `manual_taught` | 办成客卿传法 |
| `manual_assembled` | 用三张残卷合成秘籍 |
| `manual_looted` | 击杀的邪修掉了秘籍 |

`manual_` 开头的九种从 0.231.0 起记录，之前买过、借过的不补。

老角色登录时会补发已经达到的进度，补发不弹提示。灵石、丹炉和各种破境丹按背包判断，也可以由更高的境界直接算作完成，用掉东西的玩家不会卡住。

筑基丹是筑基的前置，炼的、买的都算。地道服用一颗，天道捏碎中品及以上的一颗。到筑基初期后可由境界条件补上已经用掉的丹药进度。后面的破境丹写法相同：凝婴丹只有下品结婴才用，走另外两条路的玩家到元婴初期时自动补上。

境界能靠买丹、渡劫走捷径，所以境界任务的前置里不能有采料和造机器。每章开头第一个任务要交材料，挂在它后面的任务写成「前置任一」：交了材料，或者上一章的大境界已经过了，都能往下走。`tools/tests/test_quest_journey.py` 会逐个检查 16 个境界任务。

## 改任务书

主线五章改[任务表](../../tools/drop_workbench/journey.txt)，格式写在文件开头，任务的名字、位置、前置、任务项、奖励和正文都在里面。改完运行 `python3 -m tools.drop_workbench.quest_journey`，加 `--check` 检查成品是否一致。[生成器](../../tools/drop_workbench/quest_journey.py)会核对物品、生物、群系、结构、进度、指南页和前置编号，有一样不存在就停下。它写入五章的文件、`chapter_groups.snbt` 和中文文件里对应编号段的条目。任务编号定了就不改，玩家的进度按编号存。第一章的文件仍叫 `mortal_to_foundation.snbt`，编号从 41 起，覆盖安装时旧主线不会留在实例里。

「功法从哪来」「生产与物流」「小贴士」三章直接编辑 `modpack/config/ftbquests/quests/`：文字在 `lang/zh_cn.snbt`，任务位置和前置在 `chapters/` 下各章的文件。也可以在游戏里用 `/ftbquests editing_mode` 修改这三章，再把改动拷回来。

「小贴士」节点的 `tags` 包含 `yuanxian_tip`。任务和奖励留空。客户端用这个标记省去自动勾选和空任务栏，工作台也不显示完成按钮。

「功法从哪来」的功法节点保留原来的兵器和材料图标，用 `tags` 中的 `yuanxian_technique/<功法路径>` 指定演示。一个节点可按阅读顺序列出多个标签，玩家按左右方向键切换。整合包的任务书配置需随分包单独更新。未安装 FTB 时，背包、交易和修炼面板仍使用相同的功法预览。

「功法图鉴」由[图鉴生成器](../../tools/drop_workbench/quest_techniques.py)读取[功法目录](../../tools/drop_workbench/techniques.py)、功法注册数据和[共用简介](../../src/main/resources/assets/yuanxian/technique_briefs.json)。调整功法资源或排版后，运行 `python3 -m tools.drop_workbench.quest_techniques`，再加 `--check` 可检查成品是否一致。生成器写入 `chapters/technique_atlas.snbt` 和中文文件中编号以 `595804` 开头的条目。按 `requirements.minimum_realm` 分组，只收录 `grade` 为 1 或 2 的功法。秘籍图标通过 `components."yuanxian:technique"` 指向具体功法。节点设为选做，任务项留空。客户端只在绘制 `yuanxian_technique_atlas` 节点时读取玩家的已学列表，不改团队进度。

「套装图鉴」由[套装图鉴生成器](../../tools/drop_workbench/quest_sets.py)读取 `data/yuanxian/immortal_equipment/catalogue.json`、`data/yuanxian/forging/material_grades.json`、`ingots.json`、`industry.json`、`innate_gear.json`、`weapon_upgrades.json` 与中文物品名。调整套装数值、配方或排版后，运行 `python3 -m tools.drop_workbench.quest_sets`，加 `--check` 检查成品是否一致。生成器写入 `chapters/set_atlas.snbt` 和中文文件中编号以 `595805` 开头的条目。

「首领与探索图鉴」由[首领与探索图鉴生成器](../../tools/drop_workbench/quest_exploration.py)读取 `blueprints/wilderness/dungeons/boss_grounds.json`、`encounters.json`、`tomb_layouts.json`、`blueprints/beasts/nascent_bosses.json`、`blueprints/wilderness/landmarks/forms.json`、`data/yuanxian/beast/` 下的首领配置、`data/yuanxian/ruins/` 下的遗迹配置与中文语言文件。调整首领机制、首胜物品或探索结构后，运行 `python3 -m tools.drop_workbench.quest_exploration`，加 `--check` 检查成品是否一致。生成器写入 `chapters/exploration_atlas.snbt` 和中文文件中编号以 `595806` 开头的条目。四个生成器都在 `lang/zh_cn.snbt` 中原位替换各自编号段，互不打乱顺序。

- 任务可用 `advancement`（指向上面的进度）、`item`（检测背包持有指定物品和数量，不收走）、`kill`（击败生物）、`biome`、`structure`、`dimension`（走进群系、结构、维度）或 `checkmark`（只供阅读，由玩家自己点掉）。隐藏进度没有名字，任务项的标题写在 `task.<ID>.title`。`criterion` 填条件名时只看那一条，留空看整条进度。不放任务项的节点，FTB 不一定会算完成。原版进度已经会弹提示，对应的任务和任务项都设了 `disable_toast`，避免弹两次。
- 按键用 `keybind` 文本组件，玩家改键后跟着变。带按键的行是 JSON 文本，不认 `&` 颜色码。
- 任务末尾的小书会执行 `guidemec yuanxian:cultivation open 页面`，直接翻到对应的指南页，不需要 FTB XMod Compat。指南页改名或移动时，同步改任务里的页名和路径。
- 多方块和设备任务的立体示意图由 `python3 -m tools.drop_workbench.quest_figures` 从指南 `.nbt` 和方块组合离线生成到 `src/main/resources/assets/yuanxian/textures/gui/quest/`，供 FTB 客户端直接引用；工作台网页读取同一条目并渲染高清 `.webp`。
- 正文里点文字打开另一个任务：JSON 文本加 `"clickEvent":{"action":"change_page","value":"<任务 ID>"}`。
- 任务项加 `optional_task: true` 就是选做，不影响任务完成，悬停时显示「可选子任务」。
- 树状图的写法见 `chapters/technique_sources.snbt`。图标下的名字是章节图片：`image: "#01000000"` 加 `text_on_image: true`，文字在 `image.<ID>.title`，点了打开对应任务。底图不能写 `transparent` 或 `#00` 开头的全透明颜色，客户端读不了，整本任务书都会打不开。弯线用 `dep_control_pts`，四个数是两个控制点，按图标左上角算，所以比图标中心多出 `0.42857 × size`。挪动节点时，名字和弯线要一起改。
- 上一级的完成条件要包含下一级的，学会任意一门、走过任意一条路都算，否则下一级做完了也点不亮。
- 没装 XMod Compat 时，点任务里的物品不会打开 JEI，所以材料和工位写在正文里。

改完可以先在工作台的[任务书](https://assets.ishiki333hhh.win/drop-workbench/#quests)页看排版和跳转，生成方法见[工作台说明](../../tools/drop_workbench/README.md#生成网站与图片)。

装到实例：关掉游戏，运行 `python3 devbridge/devhost/devhostctl.py install-overrides modpack`（需要 DevHost 0.3.1，见[推送说明](../../devbridge/README.md#推送源仙客户端分包)），或手动把 `modpack/config/` 覆盖到实例的 `config/`。游戏开着时覆盖后执行 `/ftbquests reload quests`。FTB Quests 和 FTB Library 的许可是保留所有权利，不能放进我们的下载包，由玩家或整合包平台自行安装。
