# 东荒谷口南关试放

[城门与普通城墙三维对照](https://assets.ishiki333hhh.win/previews/donghuang-south-wall-texture/index.html#wall)以 `0.203.4-fix2` 的东荒城切片为底。切换版本时保留机位及门扇开合状态。上一轮[城门三版对照](https://assets.ishiki333hhh.win/previews/donghuang-south-gate-stonework/index.html)另行保留。

| 版本 | 试放内容 |
|---|---|
| 正式版 | 从发行包读回的城门、城墙和门后街道。 |
| 只换石砖 | 原样保留门体轮廓。把门台上的暖石和灰色镶边换成原版石砖，单独看换材的效果。 |
| 低翼墙和木廊 | 延续石砖，降低翼墙，撤掉立面铁饰和旗布。石券上改为带云杉栅栏的单层木廊，檐口用原版板岩瓦台阶与半砖。 |
| 木廊＋城墙新纹理 | 复用木廊版的几何和阴影，只替换相邻普通城墙的墙身、墙帽和垛口贴图。暖灰条石每格两层错缝；墙帽和垛口略浅，沿用同样的砌法。 |

各版保留同一门址、石券开口、道路、收门槽、绞盘和关名。城外机位下的前景从切片出口用同一高度和铺面延展，作取景示意。比较墙面时，选「看普通城墙」，在「低翼墙和木廊」与「木廊＋城墙新纹理」之间切换。角台、城内建筑和道路仍使用原贴图。仅供外观评审，未接入世界生成。

## 重建和检查

```sh
python3 tools/province_capitals/south_gate_review/build.py \
    yuanxian-0.203.4-fix2.jar minecraft_1.21.1_client.jar /tmp/south-gate-review
PLAYWRIGHT_MODULE=/path/to/playwright-core CHROME_BIN=/path/to/chromium \
    node tools/province_capitals/south_gate_review/capture.cjs /tmp/south-gate-review
```

导出读取正式清单和取景范围内的 NBT，并核对摘要、门洞净空和保护格。普通城墙按实际墙线及墙身承托的墙帽、垛口筛选；木廊版与城墙纹理版共用相同的 `.faces.gz` 和非整块模型文件。网页截图复用同一观察位置，额外核对换版时的相机、门扇状态和窄屏布局。网页开合用于看门扇位置和外形；没有在 Minecraft 里验收。
