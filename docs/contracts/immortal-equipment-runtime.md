# 护甲外观的运行时接口

玩法与穿戴方式见[五境套装护甲](../features/immortal-equipment.md)，造型制作见[护甲外观](../../tools/worn_armor/README.md)。
玄铁和五境十五套使用同一种网格格式和同一套客户端渲染。

## 身份与资源

- 每套固定注册 `<编号>_helmet`、`_chestplate`、`_leggings`、`_boots`，五境另有 `_ingot`。已注册的编号不能删除或改名。
- 五境目录：`data/yuanxian/immortal_equipment/catalogue.json`；玄铁目录：`data/yuanxian/equipment/catalogue.json`。
- 穿戴网格：`assets/yuanxian/immortal_equipment/<编号>.json`。
- 贴图：`assets/yuanxian/textures/immortal_equipment/<编号>.png`，有发光层时另有 `<编号>_light.png`；飘散物共用 `effects.png`。
- 立体物品：`models/immortal_equipment/<物品>.obj`，用于手持、地面和展示框。物品栏用 `textures/item/<物品>.png`。

## 网格第 2 版

| 字段 | 含义 |
|---|---|
| `version`、`set_id`、`level` | 固定为 2、编号、境界（玄铁为 0） |
| `texture`、`light_texture` | 底图和发光层贴图 |
| `sprites` | `effects.png` 横排的图样数 |
| `moves` | 部件运动：`sway` 摆动、`bob` 漂浮、`spin` 转动、`grow` 伸缩，带转轴、支点、周期、相位和步态幅度 |
| `lights` | 明灭：周期、相位、最暗、最亮、尖锐程度 |
| `emits` | 飘散物：槽位、定位骨骼、图样、数量、起点范围、速度、寿命等 |
| `surfaces` | 按槽位、骨骼、身形、材质、运动和明灭分组的面 |

每个面是 23 个数：法线 3 个，随后四个角各为 `x, y, z, u, v`。坐标是骨骼局部的模型像素，除以 16 得到方块长度。
`profile` 为 `both`、`standard` 或 `slim`，后两种只出现在手臂上。
`material` 为 `cloth`、`glow`（始终全亮）或 `glass`（半透明）。带 `light` 的面盖在同位置的底面上。

`ImmortalMeshData.parse` 遇到越界数值、非法骨骼、空部件、退化面或缺少部位时直接拒绝。
资源重载在全部解析成功后一次替换缓存。

## 骨骼

头、躯干、双臂、双腿沿用人形模型的部件。四块裙片由 `ImmortalSkirt` 计算：挂在腰线上，
前片跟最靠前的大腿，左右前片各跟自己的腿，后片跟最靠后的大腿；两腿同时抬起时后片向后铺开。
裙片不继承上身前倾，静止时与作者模型的摆放一致。离线的 `tools/equipment/suite_preview.py` 用同一算法，改一处要同时改另一处。

飘散物的骨骼只是定位点，可以和槽位不同，例如斗笠檐下的雨跟身体走。

## 绘制

顺序为不透明面、发光层、半透明面、半透明面的发光层、附魔光效、飘散物。
发光层使用统一法线，人物转身时亮度不变。
动效只由时间和当前姿势算出，不生成世界粒子，也不保存历史。

- 玩家和盔甲架：完整显示，动效受 `yuanxian-immortal-client.toml` 的开关、距离和数量限制。
- 第一人称：袖臂随战斗手臂弯折，有明灭和运动，没有飘散物。
- 修士 NPC：显示同样的模型，不带动效。
- 打坐：四肢按皮肤那边的弯曲方式变形。

原版盔甲纹饰的贴图坐标与这些模型不符，十六套都从 `trimmable_armor` 移除。
