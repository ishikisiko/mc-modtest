---
navigation:
  title: 天然矿眼与采掘站
  parent: index.md
  position: 51
  icon: yuanxian:mine_station
item_ids:
  - yuanxian:mine_station
  - yuanxian:mine_intake
  - yuanxian:mine_column
  - yuanxian:mine_head
  - yuanxian:mine_outlet
  - yuanxian:mine_beam
---

# 天然矿眼与采掘站

在主世界新生成区块的地下洞窟里寻找带金属纹的天然矿眼。浅层铁矿眼产粗铁，深处玄铁矿眼产粗玄铁。右键矿眼可查看搭建提示。每处矿眼可成型一座采掘站。

## 搭建门架

<GameScene zoom="2.8" interactive={true}>
  <ImportStructure src="./assemblies/production_mine.nbt" />
</GameScene>

需要一座矿站控制器、四根采掘立柱、三块采掘横梁、一块引脉座、一台采掘头和一个出矿口。机架宽 3 格、深 2 格、高 3 格，出货箱再向巷道占一格。先把引脉座放在矿眼正上方，再把控制器放在巷道侧左前方。右键控制器可逐层查看蓝图，悬停格子显示名称、坐标和朝向。

| 层 | 靠洞内的一排，从左到右 | 靠巷道的一排，从左到右 |
|---|---|---|
| 第 1 层 | 立柱、引脉座、立柱 | 控制器、通道、漏斗位 |
| 第 2 层 | 立柱、采掘头、立柱 | 留空、留空、出矿口 |
| 第 3 层 | 横梁、横梁、横梁 | 留空 |

从巷道面向门架搭建时，控制器、出矿口、采掘头和三块横梁的正面都朝巷道。可以整体转向。控制器和立柱下方要铺实心地基，右前方的漏斗对准巷道里的箱子，再让出一条步行通道。

## 放入矿镐并开工

在控制器的「矿镐」槽放入能采对应原矿的镐。每份粗矿实际入仓时消耗一点镐耐久和一份矿眼储量。天然矿块可以照常手挖。矿眼上限为 32 份，每分钟回补一份，检查面板能看到当前储量。

- **常速采掘**每分钟入仓一份。达到「备货」设定，矿站暂停，让矿眼回补。
- **赶工采掘**每 12 秒入仓一份。储量降到设定的「预留」值时，矿站自动切回常速。
- 开工后外出时，矿站可按服务器有玩家在线的游玩时间积货。回到原区块后，矿站核验结构，再把完成的矿结算进本机矿仓。镐用尽或矿仓达到备货量时停工。漏斗和管道在区块加载时取货。

拆掉机架构件会暂停生产。补齐后继续使用控制器内的矿仓和镐，矿眼储量跟着地点保存。粗玄铁可放进熔炉或高炉加工，参见[锻造、玄铁甲与炼灵](./forging.md)。

## 构件配方

<Recipe id="yuanxian:mine_station" />
<Recipe id="yuanxian:mine_column" />
<Recipe id="yuanxian:mine_beam" />
<Recipe id="yuanxian:mine_intake" />
<Recipe id="yuanxian:mine_head" />
<Recipe id="yuanxian:mine_outlet" />
