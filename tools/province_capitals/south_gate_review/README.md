# 东荒谷口南关试放

[三维对照](https://assets.ishiki333hhh.win/previews/donghuang-south-gate-stonework/index.html)以 `0.203.4-fix2` 的东荒城切片为底，只评估谷口南关。切换版本时保留机位及门扇开合状态。

| 版本 | 试放内容 |
|---|---|
| 正式版 | 从发行包读回的城门、城墙和门后街道。 |
| 只换石砖 | 原样保留门体轮廓。把门台上的暖石和灰色镶边换成原版石砖，单独看换材的效果。 |
| 低翼墙和木廊 | 延续石砖，降低翼墙，撤掉立面铁饰和旗布。石券上改为带云杉栅栏的单层木廊，檐口用原版板岩瓦台阶与半砖。 |

三个版本保留同一门址、石券开口、道路、收门槽、绞盘和关名。城外机位下的前景从切片出口用同一高度和铺面延展，作取景示意。两侧原有城墙在门台试放范围外保持原样，可以观察灰砖和暖色城墙的衔接。仅供外观评审，未接入世界生成。

## 重建和检查

```sh
python3 tools/province_capitals/south_gate_review/build.py \
    yuanxian-0.203.4-fix2.jar minecraft_1.21.1_client.jar /tmp/south-gate-review
PLAYWRIGHT_MODULE=/path/to/playwright-core CHROME_BIN=/path/to/chromium \
    node tools/province_capitals/south_gate_review/capture.cjs /tmp/south-gate-review
```

导出读取正式清单和取景范围内的 NBT，并核对摘要、门洞净空和保护格。网页截图复用同一观察位置，额外核对换版时的相机、门扇状态和窄屏布局。网页开合用于看门扇位置和外形；没有在 Minecraft 里验收。
