---
title: 传输管与物流接口
navigation:
  title: 传输管与物流接口
  parent: topics/crafting.md
  icon: yuanxian:transport_pipe
  position: 110
item_ids:
  - yuanxian:logistics_capacity
  - yuanxian:logistics_filter
  - yuanxian:logistics_interface
  - yuanxian:spirit_stone_interface
  - yuanxian:transport_pipe
  - yuanxian:golem_socket
---

# 传输管与物流接口

先把一个<ItemLink id="yuanxian:logistics_interface" />贴在出货箱上，再把另一个贴在收货箱上。接口的宽面贴箱子，中间用<ItemLink id="yuanxian:transport_pipe" />连起来。相邻的管网沿方块的六个面自动接通，拐弯、分支和上下接线都用同一种管。

- 对着容器潜行右键放置接口。新接口处于「存放」。空手右键打开配置，把出货箱旁的接口设为「抽取」。铜色标记的箭头朝管网，玉色标记的箭头朝设备。
- 抽取接口只从贴住的设备面取货。存放接口只往贴住的设备面送料。连接高炉时，从顶部进矿、侧面进燃料、底部取成品。丹炉、砖灶和矿站沿用设备自己的进出料面。
- 安装<ItemLink id="yuanxian:logistics_filter" />后才能过滤。拿起背包里的物品，左键点规则槽即可记录它，右键可清除规则。「标签」可按物品标签添加规则。白名单只放行匹配项，黑名单拦截匹配项。取下插件后恢复放行，规则留在接口中。
- 工作台中间放素符纸，四角各放一颗同品级灵石。下品、中品、上品灵石分别合成一阶、二阶、三阶速度插件。安装后默认每 4 刻抽取一轮，每轮最多搬运 32、64、256 件，可以从多个槽位取货。运输槽也可装<ItemLink id="yuanxian:logistics_capacity" />。界面会显示装入后的抽取间隔和数量。
- 收货端满时会等待。断开管路或相关区块卸载后，物品会等到连通恢复再继续运输。空手潜行右键可以取出接口里暂存的余料，拆掉接口时余料随方块一起掉落。

<Recipe id="yuanxian:transport_pipe" />

<Recipe id="yuanxian:logistics_interface" />

<Recipe id="yuanxian:logistics_filter" />

<Recipe id="yuanxian:logistics_speed" />

<Recipe id="yuanxian:logistics_speed_2" />

<Recipe id="yuanxian:logistics_speed_3" />

<Recipe id="yuanxian:logistics_capacity" />


## 管线连接的生产设备

- 在[丹炉阵](./alchemy_array.md)或[炼器鼎](./forging.md)给通用功能舱选好进料、出料或供灵，再把物流接口对准舱门的外面。拓符阵的走线见[制符章](./talismans.md)。
- [空间法阵](./space_array.md)用供灵接口取石，货口按路由和过滤规则跨维运输。[乾坤阵](./alchemy_array.md#用终端搭建乾坤阵)提供可扩建库存，也是高阶傀儡的供料和派单入口。
- [采掘站](./mine_station.md)按天然矿眼和矿镐供矿，[凝晶匣](./spirit_condensation.md)随成型聚灵阵持续凝石。布置好出口后可把矿材送到炼器鼎，把灵石送到各工位。

## 机关傀儡

<Recipe id="yuanxian:dormant_golem" />
<Recipe id="yuanxian:golem_wand" />
<Recipe id="yuanxian:golem_socket" />

在平整地面使用未启灵的机关傀儡。用傀儡魔杖右键选中它，再右键一座成型炉阵的傀儡交互接口和工位附近的箱子或木桶。

新放出的傀儡是吞火狻猊。手持傀儡魔杖，潜行右键自己的傀儡，可依次换成青铜灵童、青花瓷鸮，再换回吞火狻猊。三款用途相同，都能升到四阶。换装会保留阶级、绑定和工单。普通右键选中空闲的傀儡时，它会转向你作揖。

站在炉阵正面面向炉心，取炉心左侧下一格，也就是左手边的底座。青铜丹炉阵可以把这里的炉壁换成接口，玄枢鼎可以把这里的阵基换成同一接口。接口的玉扣朝外，扣前一格留出平整地面和两格高度供傀儡站立。丹炉阵和玄枢鼎的更高档位沿用此位置。

空手右键傀儡打开工单。初阶可执行一张指定炉数的工单。二阶可排队和按库存目标生产，排在前面的工单缺料时，傀儡会尝试后面准备齐全的工单。三阶可以为同套护甲一起下单。目标库存对整炉结算，丹药或材料锭可能比目标多出本炉余量。

三阶及以上可以用魔杖绑定已成型的乾坤阵核心。空手右键阵枢打开储存。四阶傀儡绑定后，手持已选中它的魔杖潜行右键阵枢可以远程派单。成器工单可选一条对应的炉方来补炼所缺材料锭。

### 成器和换柄

傀儡在玄枢鼎按器谱消耗起坯主材，制成一件下品成品。玩家须掌握器谱所要求的知识，并搭好对应档位的鼎。给镐、斧、锹和锄选装高级柄时，材料费在傀儡升级时一次支付。把旧工具放进绑定储存并选择「工具换柄」，傀儡改装成品并保留原品质、工艺、附魔和磨损比例。

悬停「升级傀儡」可查看下一阶的费用。成型炉阵在加工时发光。储存满时成品留在阵枢，腾出空间后傀儡会送回。主人可以撤回未完成炉次的实际投入，也可用魔杖潜行右键接口收回炉次物品。
