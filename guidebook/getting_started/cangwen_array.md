---
navigation:
  title: 仙纹图书馆 · 藏纹阵枢
  parent: topics/crafting.md
  position: 80
  icon: yuanxian:library_port
item_ids:
  - yuanxian:library_port
  - yuanxian:library_base
  - yuanxian:library_frame
  - yuanxian:library_outer
  - yuanxian:library_equator
  - yuanxian:library_oblique
  - yuanxian:library_core
  - yuanxian:library_crown
  - yuanxian:library_joint
  - yuanxian:loadout_slip
---

# 仙纹图书馆 · 藏纹阵枢

藏纹阵枢是仙纹图书馆用来调配装备附魔的装置。这座立式阵器占地 **11 × 11 格**，高 **13 格**，可以放在洞府内。藏纹匣和各类阵节可以在工作台制作。摆齐后，三道阵环开始运转。

## 从正面定位

<GameScene zoom="0.87" interactive={true}>
  <ImportStructure src="./assemblies/library.nbt" />
</GameScene>

每张摆放图左边是本层的俯视坐标，下边是阵器正面。横坐标从左到右为 −5 至 5，纵坐标从后到前为 −5 至 5。右边从固定角度显示本层所在的位置，亮色方块是本层要放的部件，灰色方块是已经摆好的下层。第一层贴地。**藏纹匣位于第 2 层前沿中央**，横坐标为 0，纵坐标为 5，匣口朝向站在阵器正面的玩家。

1. 铺第 1 至 3 层石座，在正面留下藏纹匣的位置。从第 2 层起，按图向上搭左右承轴。
2. 按图从第 3 层起逐步合拢竖阵环，从第 4 层起立中轴。第 6 层开始摆斜阵环，玉芯在第 7 至 9 层围绕中轴展开。
3. 在第 8 层接通横阵环和共用轴节点，再继续向上合拢斜阵环和竖阵环。第 12、13 层安装上轴冠。

## 图中部件

蓝图共标出 **345 个摆放位置**。表中数量按部件位置统计，空格留空。

| 图中数字 | 部件 | 格数 |
| --- | --- | ---: |
| 1 | 玄青石座 | 213 |
| 2 | 承轴 | 20 |
| 3 | 竖阵环 | 31 |
| 4 | 横阵环 | 28 |
| 5 | 斜阵环 | 26 |
| 6 | 玉芯与中轴 | 20 |
| 7 | 上轴冠 | 2 |
| 8 | 共用轴节点 | 4 |
| 9 | 藏纹匣 | 1 |

## 从底到顶逐层摆放

### 底座与藏纹匣

![第 1 层，铺底层石座](./cangwen_array/placement_01.png)

![第 2 层，摆放藏纹匣和承轴起点](./cangwen_array/placement_02.png)

![第 3 层，收拢石座并接上竖阵环](./cangwen_array/placement_03.png)

### 三道阵环与玉芯

![第 4 层，向上立承轴、竖阵环与中轴](./cangwen_array/placement_04.png)

![第 5 层，继续搭承轴和竖阵环](./cangwen_array/placement_05.png)

![第 6 层，开始搭斜阵环](./cangwen_array/placement_06.png)

![第 7 层，围绕中轴放置玉芯](./cangwen_array/placement_07.png)

![第 8 层，接通横阵环和共用轴节点](./cangwen_array/placement_08.png)

![第 9 层，补上玉芯上层和斜阵环](./cangwen_array/placement_09.png)

![第 10 层，补齐斜阵环并收拢竖阵环](./cangwen_array/placement_10.png)

### 阵顶与轴冠

![第 11 层，接近竖阵环顶部](./cangwen_array/placement_11.png)

![第 12 层，合拢竖阵环并安装下方轴冠](./cangwen_array/placement_12.png)

![第 13 层，正中放置上轴冠](./cangwen_array/placement_13.png)

## 收录和印书

单独摆一只藏纹匣，就可以收录已有附魔书。把附魔书放进「器物」槽，点「收录书」。I 级折算为 1 点，每高一级点数翻倍，篆纹阵刻出的高等级附魔也按此计算。两本效率 II 可以存下 4 点，只有实际收录过效率 III 的匣才允许用这 4 点印回效率 III。印完最后一本后，已收录的最高等级仍会保留。

印书时在「空书」槽放普通书，选择词条和等级，点「印成书」，再从出书槽取走。带诅咒的附魔书会原样留在器物槽里。拆下藏纹匣时，库存与已收录等级随匣保留。

## 调配装备和保存配法

成阵后，放入装备和朱砂灵墨，逐条调整目标等级。等级调到空白即可把对应词条收回匣内。想把时运 II 换成精准采集 I，可以先把时运调空，再把精准采集设为 I，一次确认。只要已收录精准采集 I 且库存足够，这次会取用 1 点精准采集，并返还 2 点时运。

确认前可以查看本次收回和取用的点数。确认换装消耗两份朱砂灵墨，原有损伤、品质和炼灵专长随装备保留。想保留当前配法，把配装玉简放进「玉简」槽，选择配法一或配法二，再点「存玉简」。下次点「读玉简」会填入目标等级，核对后再确认换装。

## 工作台配方

### 藏纹匣和配装玉简

<Recipe id="yuanxian:library_port" />

<Recipe id="yuanxian:loadout_slip" />

### 石座和承轴

<Recipe id="yuanxian:library_base" />

<Recipe id="yuanxian:library_frame" />

### 三道阵环

<Recipe id="yuanxian:library_outer" />

<Recipe id="yuanxian:library_equator" />

<Recipe id="yuanxian:library_oblique" />

### 玉芯、轴冠和共轴节点

<Recipe id="yuanxian:library_core" />

<Recipe id="yuanxian:library_crown" />

<Recipe id="yuanxian:library_joint" />

[查看扩展附魔台和篆纹阵](./seal_array.md)
