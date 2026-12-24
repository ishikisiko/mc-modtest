# 修行进度与任务书

源仙用原版进度记录玩家修到了哪一步，任务书和整合包读这些进度。源仙的代码和依赖里没有 FTB。

## 分工

- 进度 `data/yuanxian/advancement/journey/`：21 条，玩家按 L 就能看到。
- 任务书 `modpack/config/ftbquests/quests/`：做什么、按什么顺序做。目前只有第一章「凡人到筑基」，17 个任务，其中 5 个选做。
- 指南 `guidebook/`：每件事具体怎么做。没装 FTB 的玩家看[从凡人到筑基](../../guidebook/getting_started/route.md)，路线相同。
- 行迹：工位提示、目标标记、远征和秘境。三项入门任务的奖励只在这里发，任务书不设奖励。

## 两种进度条件

整合包可以用它们写自己的进度，注册在 [JourneyTriggers](../../src/main/java/com/example/yuanxian/journey/JourneyTriggers.java)。

`yuanxian:cultivation` 在境界、已学功法或天命改变后检查。下面几项都可省略，写了几项就要同时满足几项：

| 字段 | 含义 |
| --- | --- |
| `reached` | `{"realm": ..., "stage": ...}`，至少到过这一阶段。按到过的最高处算，死亡掉境不影响 |
| `technique` | 学会指定功法 |
| `category` | 学会该类任意一门：`core`、`active`、`movement`、`body` |
| `fates_confirmed` | 天命是否已确认 |

`yuanxian:milestone` 的 `event` 取 `first_pickaxe`、`first_pill`、`first_talisman`、`sect_joined`。前三个对应行迹的入门任务，要亲手做成并从工位取出。

老角色登录时会补发已经达到的进度，补发不弹提示。灵石、丹炉、开脉丹和筑基丹按背包判断，也可以由更高的境界直接算作完成，用掉东西的玩家不会卡住。

筑基丹是筑基的前置，炼的、买的都算。走天道筑基的玩家不用备丹，到筑基初期时「筑基丹」进度由境界条件补上，前置不会卡住。

## 改任务书

`modpack/` 里的文件就是源文件，没有生成脚本。文字在 `lang/zh_cn.snbt`，任务位置和前置在 `chapters/mortal_to_foundation.snbt`。也可以在游戏里用 `/ftbquests editing_mode` 改，再把实例的 `config/ftbquests/quests/` 拷回来。

- 任务全部用 `advancement` 类型，指向上面的进度。原版进度已经会弹提示，任务和任务项都设了 `disable_toast`，避免弹两次。
- 按键用 `keybind` 文本组件，玩家改键后跟着变。带按键的行是 JSON 文本，不认 `&` 颜色码。
- 每个任务末尾有一本小书，点击执行 `guidemec yuanxian:cultivation open 页面`，直接翻到对应的指南页，不需要 FTB XMod Compat。指南页改名或移动时，同步改任务里的页名和路径。
- 没装 XMod Compat 时，点任务里的物品不会打开 JEI，所以材料和工位写在正文里。

改完可以先在工作台的[任务书](https://assets.ishiki333hhh.win/drop-workbench/#quests)页看排版和跳转，生成方法见[工作台说明](../../tools/drop_workbench/README.md#生成网站与图片)。

装到实例：关掉游戏，运行 `python3 devbridge/devhost/devhostctl.py install-overrides modpack`（需要 DevHost 0.3.1，见[推送说明](../../devbridge/README.md#推送源仙客户端分包)），或手动把 `modpack/config/` 覆盖到实例的 `config/`。游戏开着时覆盖后执行 `/ftbquests reload quests`。FTB Quests 和 FTB Library 的许可是保留所有权利，不能放进我们的下载包，由玩家或整合包平台自行安装。
