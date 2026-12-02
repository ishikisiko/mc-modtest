---
title: 传输管与物流接口
navigation:
  title: 传输管与物流接口
  parent: index.md
  icon: yuanxian:transport_pipe
  position: 111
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
