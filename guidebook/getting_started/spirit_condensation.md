---
navigation:
  title: 聚灵阵凝晶扩展
  parent: topics/cultivation.md
  position: 60
  icon: yuanxian:bronze_condenser
item_ids:
  - yuanxian:bronze_condenser
  - yuanxian:jade_condenser
  - yuanxian:golden_condenser
  - yuanxian:condensation_core
  - yuanxian:jade_condensation_core
  - yuanxian:condenser_intake
  - yuanxian:jade_crystal_seat
  - yuanxian:golden_crystal_intake
  - yuanxian:crystal_channel
  - yuanxian:crystal_press_base
  - yuanxian:crystal_outlet
---

# 聚灵阵凝晶扩展

先搭好对应品级的[聚灵阵](./cultivation_loop.md#聚灵阵提速)，再在外围装一套凝晶模块。阵心和凝晶匣各有开关，可以同时运行。阵心消耗投入的灵石来加快修炼，凝晶匣在结构完整且区块加载时按统一的固定灵气浓度积攒进度。几座阵各自生产，选址可以按占地和出货路线安排。

## 整套构件和灵石成本

表中成本只计凝晶扩展。原聚灵阵另按本身的配方搭建。凝晶芯用四枚中品灵石合成，五颗凝晶芯合成一颗青玉凝晶芯，五颗青玉凝晶芯用来制作上品的紫金合晶匣。所有配方都在工作台完成。

| 原阵 | 扩展构件 | 中品灵石成本 |
|---|---|---|
| 四方聚灵阵 | 引灵座、青铜凝石匣、出石口各一 | 4 枚 |
| 中品聚灵阵 | 青玉凝晶座两个，引灵座、汇晶匣、出石口各一 | 20 枚 |
| 上品聚灵阵 | 导灵座两个、导晶槽八块，合晶台座、紫金合晶匣、出石口各一 | 100 枚 |

## 沿阵外搭建

**青铜凝晶**

<GameScene zoom="1.4" interactive={true}>
  <ImportStructure src="./assemblies/production_low.nbt" />
</GameScene>

**青玉凝晶**

<GameScene zoom="1.2" interactive={true}>
  <ImportStructure src="./assemblies/production_medium.nbt" />
</GameScene>

**上品凝晶**

<GameScene zoom="1.05" interactive={true}>
  <ImportStructure src="./assemblies/production_high.nbt" />
</GameScene>

右键凝晶匣能查看当前分层蓝图，悬停看各构件坐标和朝向。阵心所在格是原点，东为 X 正向，南为 Z 正向。第 1 层在阵心上一格。下面给出朝北的一例，整套可以绕阵心转向。每座阵只装一套，外围构件下铺实心地基。

- **下品**把引灵座放在北侧阵枢外的一格 `(0,1,-4)`，上面叠青铜凝石匣。出石口放在匣外的一格 `(0,2,-5)`，匣和出口朝北。
- **中品**在北侧莲台外沿的 `Z=-5` 并排放两个青玉凝晶座和一个引灵座。引灵座在中央，汇晶匣叠在它上面。出石口放在 `(0,2,-6)`，匣和出口朝北。
- **上品**用相邻两座阵门的外侧接入，导晶槽绕过角灯。北门接入的导灵座在 `(2,1,-5)`，四段槽依次放在 `(3,1,-5)`、`(3,1,-6)`、`(4,1,-6)`、`(5,1,-6)`。东门接入的导灵座在 `(5,1,-2)`，另一侧四段槽放在 `(5,1,-3)`、`(6,1,-3)`、`(6,1,-4)`、`(6,1,-5)`。合晶台座放在 `(6,1,-6)`，朝北的紫金合晶匣叠在上方，朝东的出石口放在 `(7,2,-6)`。

出石口底面可接漏斗，正面可接物品管道。手动取货可直接打开凝晶匣的库存。

## 选择产物

- 下品匣每分钟凝出一枚下品灵石，可以接箱后给[青铜丹炉阵](./alchemy_array.md)供料。
- 中品汇晶匣可切换专产下品或中品。满速每小时产生相当于 240 枚下品灵石的进度，专产中品时约 25 分钟一枚。
- 上品合晶匣可锁定任一品级，也可以先补下品和中品备货，再用余量凝上品。满速每小时产生相当于 1,000 枚下品灵石的进度，专产上品时约 10 小时一枚。持续取走备货槽里的灵石会推迟上品成晶。

满仓、手动暂停、拆件和区块卸载时停止生产，保留匣内已攒进度和产物。切换品级时也保留进度，按所选品级的[灵石兑换倍率](./spirit_stones.md)结算。拆除凝晶匣可以取回已产出的灵石。

## 晶芯与扩展件配方

<Recipe id="yuanxian:condensation_core" />
<Recipe id="yuanxian:jade_condensation_core" />
<Recipe id="yuanxian:condenser_intake" />
<Recipe id="yuanxian:bronze_condenser" />
<Recipe id="yuanxian:jade_crystal_seat" />
<Recipe id="yuanxian:jade_condenser" />
<Recipe id="yuanxian:golden_crystal_intake" />
<Recipe id="yuanxian:crystal_channel" />
<Recipe id="yuanxian:crystal_press_base" />
<Recipe id="yuanxian:golden_condenser" />
<Recipe id="yuanxian:crystal_outlet" />
