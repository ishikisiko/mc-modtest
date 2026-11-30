# 丹炉阵的三个阶段

青铜丹炉阵用于连续炼制。玩家以同一炉心逐层扩建，得到回焰丹炉和凝露丹炉。独立的单方块丹炉继续按原有流程手动炼制。

## 结构与炉方

| 炉体 | 本次新增 | 新增连续炉方 |
|---|---|---|
| 3×3 青铜丹炉阵 | 21 块青铜炉壁，炉心、进药口、灵石口、出丹口和排气盖各一 | 一级常用丹、筑基丹、补基丹及战备丹 |
| 5×5 回焰丹炉 | 12 块青铜炉壁、2 只回焰药胆、2 根回焰弯管 | 二级常用丹、凝金丹 |
| 7×7 凝露丹炉 | 18 块青铜炉壁、4 根凝露柱、2 只分丹盘 | 三级常用丹、凝婴丹、续婴丹、化神丹 |

炉心的「蓝图」按目标炉体和高度分层。金边标出本阶段新增方块，悬停显示世界坐标与接口朝向。中层中心留空。扩建圈不占三处原接口的漏斗格，也留出分丹盘的下方取丹格。炉心朝向带动整个阵体水平旋转。从炉前看，局部正 X 在左侧。

`data/yuanxian/alchemy/array.json` 格式 2 维护各圈坐标与自动化丹方门槛。基础结构完整后，炉心选取依次成型的最大一圈。相邻的完整结构不能共用组件。扩建圈和完整基础炉阵发生重叠时，后者保有基础组件。两圈扩建件分别在完整玄枢炼器鼎与凝火炼器鼎铸造，成本和境界条件由 `forging/ingots.json` 管理。操作与材料表见[游戏内指南](../../guidebook/getting_started/alchemy_array.md)。

## 搭建终端

玩家手持终端对准控制器右键，可以选目标档位、检查背包与实际摆位并搭建，也可用在玄枢炼器鼎阵枢。终端沿用两种炉阵的判定和朝向，计划只计入现场缺少的构件。服务器在放置前核对调用者、区块、占位和成本，放置成功后从快捷栏和主背包扣料。被放置事件拒绝的一批会回退。

## 轮炼与分丹

启动者在有效近距菜单明确授权，并须学会参与轮炼的丹方、具备开炉资质。回焰及以上炉体的两组药槽可分别补料。炉前左侧药胆甲与原进药口共用一组药槽，右侧药胆乙有独立药槽。乙设为零时，只连续炼甲；乙参与时依次炼完甲、乙设定的批数，轮到缺料的一组就暂停等待。炉心按完成批次推进顺序，整炉失败也计入一批。

每批沿用[共用随机品质规则](crafting-normal-quality.md)，以启动者资质与天赋修正冻结结果。控制器同时持有库存、轮次和活动批次。活动组的投入与共用灵石留在其槽位，结算时一次扣除并写入产物。结构缺件、区块卸载或成品槽满时暂停，修复后按原结果续炼。停止只阻止续批；拆炉心只掉落实存物品。

凝露阶段按四档品质配置各自的取丹口。启用分流后，总口处理仍指向总口的品级，左右分丹盘只处理各自指定品级。炉心四个成品槽供三个出口读取，形成降档时总口恢复提供全部成品。接口对象固定控制器身份和具体槽位，每次调用检查当前结构与归属；模拟操作不改变库存。原进药、灵石和药胆从外侧插入，出丹口与分丹盘从其外侧或下方抽取。

## 炉体与验证

每一档由炉心绘制完整外形。回焰炉改用双层铜质炉身和两侧药胆，凝露炉改用青瓷炉腹、莲盖和四角凝露柱。散件与炉体由 `tools/gen_alchemy_array_assets.py` 生成；初级炉体源为 `tools/alchemy_array/formed_model.py`，两套扩建炉体源为 `tools/alchemy_array/expanded_model.py`。服务器同步成型档次，客户端隐藏对应圈的散件网格。拆除外圈后，剩余完整圈绘制对应炉体。实体碰撞与拆卸仍由实际搭建方块决定。

结构验证覆盖四向蓝图、缺件、相邻阵体、漏斗通路与区块边界。运行时检查覆盖已学丹方、当前炉体、轮炼与品质分流、冻结批次、端口缓存和库存守恒。玩家外观、手感、音效及帧率需从实机观察。

## 外部实现研究

核对的是官方仓库 `1.21` 分支固定快照，均面向 Minecraft 1.21.1，
不是将新版接口直接套到本仓库 NeoForge 21.1.233。

- **GregTech Modern**：提交 `36a6b38c580e54445e055e3ca05eecf675f2cb96`。
  [结构切片及谓词](https://github.com/GregTechCEu/GregTech-Modern/blob/36a6b38c580e54445e055e3ca05eecf675f2cb96/src/main/java/com/gregtechceu/gtceu/api/multiblock/pattern/MultiblockPatternBuilder.java#L65-L94)
  与[蓝图展示](https://github.com/GregTechCEu/GregTech-Modern/blob/36a6b38c580e54445e055e3ca05eecf675f2cb96/src/main/java/com/gregtechceu/gtceu/api/mui/MultiblockSchemaInfo.java#L65-L114)
  说明结构定义可以同时服务检测和说明。部件有加入／移除生命周期，世界方块状态变更会使相关结构复查。
  本实现采用同源蓝图，但不引入其大型机器框架或默认可共享部件规则。
- **Oritech**：提交 `225b182d0f8d2f9eb56a61220569dc32c4461f8e`。
  [核心代理](https://github.com/Rearth/Oritech/blob/225b182d0f8d2f9eb56a61220569dc32c4461f8e/common/src/main/java/rearth/oritech/block/entity/MachineCoreEntity.java#L72-L169)
  展示部件转发控制器库存的方式；
  [动画状态](https://github.com/Rearth/Oritech/blob/225b182d0f8d2f9eb56a61220569dc32c4461f8e/common/src/main/java/rearth/oritech/block/base/entity/MachineBlockEntity.java#L305-L335)
  区分组装、待机和工作。首版借鉴分工，保持全部散件可见，不复制其模型、动画或 GeckoLib 依赖。
- **NeoForge**：[1.21.1 能力失效约束](https://docs.neoforged.net/docs/1.21.1/inventories/capabilities/#block-capability-invalidation)
  要求能力变化时主动通知缓存。原版漏斗通过 ItemHandler 能力访问新端口；
  `simulate` 必须无副作用，已发出的 handler 也必须复查当前结构，不能仅依赖缓存通知。

这些是设计依据，并不替代本项目对拆炉、卸载、缓存、重复模拟和结算守恒的实际检查。

固定源、失败与实际观察范围见[交付验证记录](../testing/2026-10-21-alchemy-array.md)。
