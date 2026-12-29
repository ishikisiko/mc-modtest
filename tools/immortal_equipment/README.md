# 五境护甲导出

```bash
python3 -m tools.immortal_equipment build
python3 -m tools.immortal_equipment check
```

读取三处输入，写出十五套护甲和十五种锭的全部游戏资源：

- `equipment/immortal/sets.json`：编号、中文名、境界和锭名。
- `equipment/immortal/balance.json`：属性与套装数值，只原样写进目录。
- `equipment/immortal/ingots/<编号>_ingot.png`：32×32 锭图，原样复制。

外观来自 [`tools/worn_armor`](../worn_armor/README.md)。那里的任何改动都要重跑 `build`，
`provenance.json` 记录了各输入的 SHA-256，来源和产物对不上时校验会报出文件名。

产物包括穿戴网格、贴图、自发光贴图、飘散物贴图、立体物品、物品栏图标、槽位标签、中文名、
`data/yuanxian/immortal_equipment/catalogue.json` 和 `atlas_sources.json`。
语言和标签只合并本批编号，保留其他内容。方块图集由 `tools/forging/models.py` 汇总写出。

`tools/validate_immortal_equipment.py` 不依赖导出器，直接检查成品：网格结构、骨骼归属、法线与正面方向、
每个面是否取到像素、两种身形、图标、立体物品、目录与作者输入是否一致。玄铁也在检查范围内。

游戏内的光照、动作、帧率和多人表现需要实机观察，离线检查不能代替。
