---
title: 空间法阵阵台
navigation:
  title: 空间法阵阵台
  parent: topics/crafting.md
  icon: yuanxian:space_array_core
  position: 120
item_ids:
  - yuanxian:space_array_core
  - yuanxian:space_array_pillar_base
  - yuanxian:space_array_stone
  - yuanxian:space_array_cargo_interface
  - yuanxian:space_array_pillar
  - yuanxian:space_array_focus
---

# 空间法阵阵台

图中用一处货物接口和一处灵石接口代替阵纹基石。

<GameScene zoom="2.6" interactive={true}>
  <ImportStructure src="./assemblies/space.nbt" />
</GameScene>

阵台占地 3 × 3 格，共四层，需要放置 24 块构件。以空间阵枢所在的中央格为 Y=0。

| 高度 | 放法 |
|---|---|
| Y=-2 | 铺满九块阵纹基石，每格都可换成接口。 |
| Y=-1 | 中央和四角各放一块阵柱基石。四个边中格放阵纹基石，也可换成接口。 |
| Y=0 | 阵枢放在中央基石上。四根定向阵柱分别放在四角的基石上。 |
| Y=1 | 定向晶装在阵枢正上方。 |

阵纹基石可换成货物接口或灵石接口。总计有十三个可换格，接口朝向和数量可按管线选择。空手右键阵枢或定向晶会打开阵台界面。面板会按两层底座的实际摆位显示接口，右上方可以打开货仓。

货物接口的开口外侧可以接 <ItemLink id="yuanxian:logistics_interface" />。选中阵台界面中的货物口，可设为双向、仅输入或仅输出。管网一侧的物流接口选择存放可送货，选择抽取可取货，双方方向相符时才会搬运。

每个货物口可单独装一个管道过滤插件。将手持物品点进规则格即可登记对应物品，右键规则格可以清除它。白名单只放行列出的物品，黑名单会拦下列出的物品。过滤规则同时用于这个货物口允许的输入和输出。取下插件后立即放行所有物品，已设置的规则保存在接口上。

<ItemLink id="yuanxian:spirit_stone_interface" />自身只接收灵石。握着灵石右键可以放入，空手潜行右键可以取回。自动补给时，开口外面接设为存放的物流接口。阵台成型后，阵枢会把归属自己的灵石接口中的灵石收进供能槽。也可以拿灵石直接右键阵枢或定向晶。

<Recipe id="yuanxian:spirit_stone_interface" />

空间阵枢在普通炼器鼎的「炉方 → 构件」制作，消耗阵纹基石、红石粉和中品灵石各一份。成型的高阶炼器鼎也能使用这条炉方。
