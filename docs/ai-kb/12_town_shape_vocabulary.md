# Town Shape Vocabulary

Implemented in 0.13.0 by change `town-shape-vocabulary`.

The runtime `/yuanxian town [seed]` planner selects a base wall family from
`square`, `circle` (天圆), `oval`, `dshape` (半月), `octagon`, and `trapezoid`.
It independently selects `none`, `barbican`, or `bastion` as a modifier. All
selection and geometry parameters use `town_hash`; Python and Java therefore
reproduce the same integer cell sets without a shared RNG stream.

```text
 square       circle       D-shape      octagon      trapezoid
 ┌────┐        ╭──╮         ╭──╮         /──\          /───\
 │    │       (    )       (    )       /    \        /     \
 └─┄──┘        ╰┄┄╯        └─┄──┘       \    /       └──┄───┘
   gate          gate        gate         \──/           gate
```

Circle and ellipse predicates use integer arithmetic. The ellipse uses
`rz²·dx² + rx²·dz² ≤ (rx·rz)²`; no floating-point tolerance is involved.
Every family supplies a straight south run for the gate.

0.204.0 起，`TownGenerator` 先砌墙身、铺路和放置街面陈设，最后搭南门和两道跨街牌坊，避免铺路时把屋顶当作街面。南门沿当次种子确定的主街中心落位，门柱和出檐都在街宽内。六种外轮廓和三种修饰共用这套门楼。椭圆的北端如果在内城前收窄，规划器按南门直墙段的宽度补齐连接用地，再取边界砌墙。种子 2、7、21 覆盖这一情况。

城墙取用地最外一列。规划器在内城前后预留墙厚，在两侧坊门外另留通道，避免把坊墙叠在外墙上。街区范围保持不变，民居和商铺在选取地基时避开城墙位置。

南门附近较浅的地块只选放得下的房屋。临街模板镜像时，施工原点按模板的实际宽深移到地基另一端，避免房屋翻到墙外或街上。南横街的摊位和炉台分列主街两侧。模板改尺寸后，`validate_runtime_town_plan.py` 逐项核对 NBT、Python 和几何测试数据，`TownGeometryParityTest` 再核对 Java 取用的尺寸。

The internal grid remains orthogonal but is seed-derived: the spine center is
jittered by ±4 cells, three cross-lanes by bounded offsets, and each paired
outer district receives an independent width offset of ±3 cells. Validators
require the spine centerline to cross the south gate and reach the civic core.

```text
 wall curve       clipped outer tissue       fixed civic core
   ╭──────╮          ╭······╮                  ┌────────┐
  / market\        / parcels \────spine───────│ shrine │
 │  ──┼──  │      │ follow   │                │ plaza  │
  \ fringe/        \ curve  /                 └────────┘
   ╰──────╯          ╰──────╯
```

For non-square shapes, outer district cells are the intersection of their AABB
and the perimeter interior. Parcel fitting uses that authoritative cell set and
shifts inward past curve fragments that cannot hold a minimum footprint.
`civic_core` remains its full AABB because precinct framing derives from
`core.bounds`.

Five fixed probe seeds are checked pairwise with perimeter Jaccard distance and
a silhouette descriptor. Calibration lives in
`reports/town_distinctness_calibration.json`; Python/Java geometry parity lives
in `src/test/resources/town_geometry_parity.json`.

See also: [Town Shape Irregularity](11_town_shape_irregularity.md),
[town-plan](../contracts/towns.md#town-plan), and
[town-districts](../contracts/towns.md#town-districts).
