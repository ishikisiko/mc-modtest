# 2026 年 12 月 19 日玩法调整计划

以下四项待实施。现行规则见[炼器工具](../ai-kb/54_forging.md)、[观察技能](observation.md)、[商行信誉与购书](supply-reputation-unlocks.md)和[州城施工](../ai-kb/55_seeded_worldplan.md)。

## 1. 让炼器斧能整棵砍伐州城里的景观树

州城施工直接把树木写入区块，不会给树干添加玩家放置记录。检查 0.208.0-fix1 的东荒切片时，发现 87 棵景观橡树的树叶都设为永久保留，其中 34 棵还长在陶瓦或沙砾上。[整树采伐](../../src/main/java/com/example/yuanxian/forging/WorkshopChainHarvest.java)要求树冠有自然树叶，树根下也要有泥土、草方块等符合条件的方块。

从各州城的景观树生成环节修正种植土、树叶状态和叶片到原木的距离。保留原有树形，避免树冠在树干完好时自行衰减。建筑木料、绿篱和玩家放置的原木仍按原规则处理。

验收时，分别检查普通砍伐和炼灵「补种」：砍断第一根原木后，斧头应继续砍完同一棵树，树叶随后自然衰减；用带「补种」的斧头潜行右键，完整伐完后应在原根位补种对应树苗。相邻房屋的梁柱不得被连带砍掉。

## 2. 按双方境界高低调整「观察」的精度

观察有修为的目标时，先比较双方的大境界。只有双方处于同一大境界，才按小境界差判断精度。

| 双方的境界关系 | 显示结果 | 示例 |
|---|---|---|
| 对方高出至少一个大境界 | 只提示「对方势力深不可测」，不透露大境界或具体阶段 | 炼气九层看筑基初期，即使只差一个小境界也看不透 |
| 同一大境界内，对方高出至少 3 个小境界 | 沿用现有的固定三层区间 | 炼气一层看炼气五层，显示「炼气四层至炼气六层」 |
| 同一大境界内，对方高出 1 或 2 个小境界 | 显示准确修为 | 炼气一层看炼气三层，显示「炼气三层」 |
| 修为相同，或对方比观察者低任意层级 | 显示准确修为，向下跨大境界也适用 | 筑基初期看炼气九层，显示「炼气九层」；化神后期看炼气一层，显示「炼气一层」 |

沿用[现有配置](../../src/main/resources/data/yuanxian/cultivation/observation.json)中的 16 格距离、20 刻冷却和每组三层的区间划分。仍需用准星指向无遮挡的单个目标，不消耗灵力。没有修为的目标仍显示「未感知到修为」。

实施时将配置中的 `exact_stage_distance` 从 1 调到 2，[服务端](../../src/main/java/com/example/yuanxian/cultivation/observation/ObservationRules.java)只在同一大境界内观察更高修为的目标时使用这个上限。同步更新[观察结果](../../src/main/java/com/example/yuanxian/cultivation/observation/ObservationRuntime.java)和技能说明。验收时用同一名炼气一层玩家分别观察炼气三层、四层和五层，检查从准确修为到固定区间的变化，再让炼气九层和筑基初期的玩家互相观察。

## 3. 取消州城琳琅阁炼气黄阶、玄阶现货的商行信誉要求

新玩家在八州天衡殿的琳琅阁打开「秘籍」页，商行信誉为 0 档时就能按原价购买当日上架的炼气黄阶、玄阶公开秘籍，无需先给药铺或铁匠铺交单。买到后仍按原条件研读。《基础吐纳诀》继续开放，炼气地阶、天阶和筑基及以上功法保留原信誉门槛。

0.208.1 的[天衡殿配置](../../src/main/resources/data/yuanxian/world_sim/tianheng_trade.json)将炼气普通货架的品阶上限定为黄阶。实施时要让符合普通销售条件的炼气玄阶秘籍进入每日轮换，保留原有上架数量和专属功法限制。

[货架报价](../../src/main/java/com/example/yuanxian/sim/runtime/economy/SupplyCounters.java)和[服务端购买](../../src/main/java/com/example/yuanxian/sim/runtime/economy/TianhengMarkets.java)要使用相同的现货门槛。当前普通货架与[拍卖厅](../../src/main/java/com/example/yuanxian/sim/runtime/economy/TianhengAuctions.java)共用部分品阶和信誉判断，调整仅限普通现货。拍卖选品与出价资格、寻书订购、宗门传法和商行特供沿用原规则。

验收时，用商行 0 档的玩家分别购买当日上架的炼气黄阶和玄阶秘籍，核对标价、扣款和实际收到的书册。再确认筑基黄阶现货仍需 4 档，炼气玄阶拍品仍需 2 档。

## 4. 整理州城街道和广场的台阶，补齐同色半砖与楼梯

实机反馈：微弯主街和斜向广场边缘的高差线呈锯齿状，横竖楼梯交错，自动拼出的内外角会把半高的背面横在路中。部分台地的非通行侧也围满楼梯，路边露出泥土。东荒暖灰街石中夹着偏冷的青石板楼梯，踏步与街面颜色不连贯。

已选方案 C，按道路形状、坡度和通行方向安排踏步：

1. 主路整幅同步变层。微弯和多路交汇处优先铺平，把高差移到直段。门前改用矩形平台和正交接坡。街面高出草地或泥地时，在外露侧向下补齐连续石基。
2. 斜向、微弯、多向岔口和坡度不陡于 1:2 的缓坡优先用底半砖过渡。高侧格若有两个或更多正交方向低一格，禁止放楼梯。此处若是通行口就用底半砖，若是广场或高台的非通行侧就用完整台基石砌挡墙。
3. 只有整排各格都仅有一个低邻方向、方向一致且直线连续至少 3 格时，才可铺直梯。梯排左右各留 1 格完整方石封边，隔开不同朝向的楼梯，防止自动拼角。
4. 1:1 连续陡坡必须用包边直梯，转弯处先安排水平休息平台。接巷默认宽 3 格，最窄梯排连同封边需要 5 格；空间不足时应调整坡口或延长接坡，不能在连续陡坡上直接叠铺底半砖。

**单级直坡的做法待核对。** 标准版允许满足上述直梯条件的正交单级直段铺包边楼梯；收紧版把单级缓坡统一铺成底半砖，仅连续多级陡坡用包边直梯。

施工入口：[streets.py](../../tools/province_capitals/renovation/streets.py) 的 `street_strip` 逐格按最近中心点取高，`finish_streets` 取 `lower[0]` 定向；[access.py](../../tools/province_capitals/renovation/access.py) 的 `landing_grade` 按曼哈顿距离形成菱形高差线；[streetscape.py](../../tools/province_capitals/renovation/streetscape.py) 的 `stairways` 在弯道切换主轴。这些入口和接巷末级应共用上述规则。东荒府门前阶与粮道的[共用平台](../../tools/province_capitals/renovation/frontage.py)保留水平交叉。

材质按[各州路面表](../../blueprints/province_capitals/blueprint_plan/road_surfaces.json)的主街、路沿选取，替换[街道配置](../../blueprints/province_capitals/renovation/streets.json)和施工代码里统一指定的灰色石阶。东荒主街踏步沿用 `yuanxian:manor_town_warm_setts` 的纹理。现有[道路构件配置](../../config/roads/prototype.json)只有三种半砖、两种楼梯；补齐同色构件的注册与[生成资源](../../tools/gen_road_ports.py)时，同步处理 [RoadRules](../../src/main/java/com/example/yuanxian/worldplan/roads/RoadRules.java) 对数量和材料集合的限制。

验收时更新[通行检查](../../tools/province_capitals/renovation/checks.py)：接巷上行允许合规底半砖，连续陡坡仍须检查直梯朝向、封边和转角平台。按最终踏面高度和净空逐段检查街道、广场出入口及接巷，确保全程双向步行无需跳跃。实机复看多岔口、斜边和台地侧面，确认没有拼角挡路、露土或异色踏步。
