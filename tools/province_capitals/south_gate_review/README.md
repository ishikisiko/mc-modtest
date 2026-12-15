# 东荒谷口南关试放

[城门、普通城墙与西端角台三维对照](https://assets.ishiki333hhh.win/previews/donghuang-south-west-corner/index.html#corner)以 `0.203.4-fix2` 的东荒城切片为底，切片向西包进谷口崖壁。切换版本时保留机位及门扇开合状态。[城门三版对照](https://assets.ishiki333hhh.win/previews/donghuang-south-gate-stonework/index.html)、[城墙前轮对照](https://assets.ishiki333hhh.win/previews/donghuang-south-wall-coping/index.html#wall)和[城墙薄压顶对照](https://assets.ishiki333hhh.win/previews/donghuang-south-wall-masonry/index.html#wall)保留在各自页面。

| 版本 | 试放内容 |
|---|---|
| 正式版 | 从发行包读回的城门、城墙和门后街道。 |
| 只换石砖 | 原样保留门体轮廓。把门台上的暖石和灰色镶边换成原版石砖，单独看换材的效果。 |
| 低翼墙和木廊 | 延续石砖，降低翼墙，撤掉立面铁饰和旗布。石券上改为带云杉栅栏的单层木廊，檐口用原版板岩瓦台阶与半砖。 |
| 城墙上一稿 | 平整的压顶石和逐格描边的整石垛口，留作对照。 |
| 城墙原版石砖 | 两侧普通城墙统一试铺原版石砖，颜色和纹理照原样。 |
| 城墙薄压顶 | 墙身保留原版石砖的粗细像素和灰缝，色调调回东荒暖灰。墙帽侧面只在顶缘留窄收边，下接宽条石；垛口的缝错开方块边界。墙头顶面用原版石面作底。 |
| 西端角台 | 在木廊和薄压顶墙面之上重砌角台以西的城墙。墙心取 3×3 范围内最高地面加 5 格，平地不低于门东普通墙的 y17，崖脚一段因此回到普通墙高，登崖段贴着崖面上升。河口改为低水洞，铁栏只铺到水面以上一格，洞上照常砌墙。角台用与城门相同的原版石砖，7×7 台身，台顶挑出一圈倒置台阶，9×9 台面带垛口，中间建一座四柱角亭：云杉柱、栏杆，板岩瓦攒尖顶，屋面做法同门楼木廊，朝城内一面留栏杆缺口。 |

各版保留同一门址、石券开口、道路、收门槽、绞盘和关名。城外机位下的前景从切片出口用同一高度和铺面延展，作取景示意。`perimeter_cliff` 标为城缘岩层的列沿用最后一排的整列地层，崖面不在切边处断成草土；游戏里这一段改由世界生成向城外过渡，前景只是直线延展。三种墙面共用木廊版的墙体形状，侧面和顶面各有机位。除西端角台版外，角台、城内建筑和道路仍使用原贴图。西端角台版提供城外、近看、俯看和城内四个机位，其中城外机位另截一张薄压顶版作对照。仅供外观评审，未接入世界生成。

## 重建和检查

```sh
python3 tools/province_capitals/south_gate_review/build.py \
    yuanxian-0.203.4-fix2.jar minecraft_1.21.1_client.jar /tmp/south-gate-review
PLAYWRIGHT_MODULE=/path/to/playwright-core CHROME_BIN=/path/to/chromium \
    node tools/province_capitals/south_gate_review/capture.cjs /tmp/south-gate-review
```

导出读取正式清单和取景范围内的 NBT，并核对摘要、门洞净空和保护格。普通城墙按实际墙线及墙身承托的墙帽、垛口筛选；木廊版与城墙纹理版共用相同的 `.faces.gz` 和非整块模型文件。网页截图复用同一观察位置，额外核对换版时的相机、门扇状态和窄屏布局。西端角台版只拆正式墙料、墙帽、垛口、旧角台和水洞铁栏；高于水面的铁栏格换成空气，其余换回静水。改动后再次核对门洞、门槽和绞盘。台顶与墙头之间差两格，还没有做登台的踏步。网页开合用于看门扇位置和外形；没有在 Minecraft 里验收。
