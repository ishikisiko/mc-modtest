# 护甲外观

十六套护甲（玄铁和五境十五套）的穿戴模型、物品栏图标和动效都在这里制作。图形由 Python 逐面绘制，不导入外部模型。

| 文件 | 内容 |
|---|---|
| `kit.py`、`wear.py` | 画布、色阶、盒子，以及布料、下摆、绣纹、裙片、靴子、冠盔等现成部件 |
| `low.py`、`mid.py`、`jinwu.py`、`taiyin.py`、`yuanying.py`、`huashen.py` | 各套的造型 |
| `sets.py` | 登记表：编号对应哪个造型函数 |
| `icons.py`、`icons_chest.py` | 64 张 16×16 图标，每套单独画 |
| `fx.py` | 亮纹流动、部件明灭、部件运动、飘散的像素小图 |
| `bake.py` | 编成游戏资源，格式见[运行时接口](../../docs/contracts/immortal-equipment-runtime.md) |

改完后运行：

```bash
python3 -m tools.immortal_equipment build     # 五境十五套
python3 -m tools.equipment build              # 玄铁
python3 -m tools.gen_forging_assets           # 器谱图案、炼灵取景、方块图集
python3 tools/validate_immortal_equipment.py
.venv-preview/bin/python -m tools.equipment.suite_preview --out reports/worn-armor --pose walk
```

`suite_preview` 读取导出后的网格画十六套总览，`--pose` 可选 `equipment/poses.json` 里的姿势。它不画动效。

## 做造型时的约定

- 坐标是骨骼局部的模型像素：Y 向下，Z 负向为正面，X 正向是穿戴者的左侧。贴图密度为每像素 2 格。
- 主体用贴身的完整盒子，保持方块人比例。叠甲、鳞片、飘带只在局部加层次，不能整套由碎片拼成。
- 裙片挂 `skirt_front`、`skirt_front_l`、`skirt_front_r`、`skirt_back`，由游戏按大腿角度摆动。左右侧片留在 `body`。
- 造型函数接受 `slim`，细臂只能改变手臂上的部件。
- 每件都要在单穿和混穿时完整，同一套里胸甲盖住护腿的腰部。
- 图标颜色取自同一套模型的色阶，轮廓要在 16 像素下认得出部位。
- 炼气到金丹只有很淡的微光，元婴和化神才有明显动效。
